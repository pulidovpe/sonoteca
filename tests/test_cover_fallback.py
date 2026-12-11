"""Portadas: tamaños con respaldo, fanart.tv opcional, «no existe» frente a «no se pudo cargar» y pausas del lote."""
from __future__ import annotations

import os
import sqlite3
from pathlib import Path
from types import SimpleNamespace

import pytest

from sonoteca.core.db import connect
from sonoteca.online import cover_sources, coverart, fanart, harvest
from sonoteca.online import settings as online_settings
from sonoteca.online.http import OfflineError, OnlineError

JPEG = b"\xff\xd8\xff\xe0" + b"0" * 64
PNG = b"\x89PNG\r\n\x1a\n" + b"1" * 40
SRC = Path(__file__).resolve().parent.parent / "src" / "sonoteca"


def _read(*parts):
    return SRC.joinpath(*parts).read_text(encoding="utf-8")


class FakeClient:
    """Cliente simulado: `routes` es una lista de (trozo de URL, respuesta): bytes, None (404) o una excepción."""

    def __init__(self, routes, fanart_key="", fanart_client_key=""):
        self.routes = routes
        self.settings = SimpleNamespace(offline=False, fanart_key=fanart_key, fanart_client_key=fanart_client_key)
        self.calls = []
        self.params = []

    def _answer(self, url, params):
        self.calls.append(url)
        self.params.append(params)
        for part, answer in self.routes:
            if part in url:
                if isinstance(answer, Exception):
                    raise answer
                return answer
        return None

    def get_bytes(self, url, params=None, max_bytes=0):
        answer = self._answer(url, params)
        return None if answer is None else (answer, "image/jpeg")

    def get_json(self, url, params=None, ttl=0, cache=True):
        return self._answer(url, params)

    def count(self, text):
        return sum(text in c for c in self.calls)


BUSY = OnlineError("Cover Art Archive está saturado (HTTP 503); inténtalo más tarde")
FANART_JSON = {"name": "X", "albums": {"rg-1": {"albumcover": [
    {"id": "1", "url": "https://assets.fanart.tv/poco.jpg", "likes": "1"},
    {"id": "2", "url": "https://assets.fanart.tv/mucho.jpg", "likes": "7"}]}}}


# ---------------------------------------------------------------- tamaños de Cover Art Archive
def test_fetch_best_tries_the_smaller_size_when_the_big_one_fails():
    client = FakeClient([("front-1200", BUSY), ("front-500", JPEG)])
    assert coverart.fetch_best(client, "rg-1") == JPEG
    assert client.count("front-1200") == 1 and client.count("front-500") == 1


@pytest.mark.parametrize("big, small, outcome", [
    (BUSY, BUSY, "error"),          # fallaron los dos: se repite el error (no es «sin portada»)
    (BUSY, None, "none"),           # 500 dice 404: el grupo no tiene portada, aunque 1200 fallara
    (None, BUSY, "error"),          # 1200 no existe pero 500 no se pudo comprobar: no se sabe
    (None, None, "none"),
    (JPEG, BUSY, "big"),
])
def test_fetch_best_distinguishes_missing_from_failed(big, small, outcome):
    client = FakeClient([("front-1200", big), ("front-500", small)])
    if outcome == "error":
        with pytest.raises(OnlineError, match="saturado"):
            coverart.fetch_best(client, "rg-1")
    else:
        assert coverart.fetch_best(client, "rg-1") == (JPEG if outcome == "big" else None)


# ---------------------------------------------------------------- fanart.tv
def test_fanart_is_only_enabled_with_a_key():
    assert fanart.enabled(SimpleNamespace(fanart_key="")) is False
    assert fanart.enabled(SimpleNamespace(fanart_key="   ")) is False
    assert fanart.enabled(SimpleNamespace(fanart_key="K")) is True
    assert fanart.enabled(None) is False and fanart.enabled(SimpleNamespace()) is False


def test_fanart_urls_come_sorted_by_votes_and_send_the_keys():
    client = FakeClient([("webservice.fanart.tv", FANART_JSON)], fanart_key="K", fanart_client_key="P")
    assert fanart.cover_urls(client, "rg-1") == ["https://assets.fanart.tv/mucho.jpg", "https://assets.fanart.tv/poco.jpg"]
    assert client.calls[0].endswith("/v3/music/albums/rg-1") and client.params[0] == {"api_key": "K", "client_key": "P"}
    only_project = FakeClient([("webservice.fanart.tv", FANART_JSON)], fanart_key="K")
    fanart.cover_urls(only_project, "rg-1")
    assert only_project.params[0] == {"api_key": "K"}                        # sin clave personal no se manda vacía


@pytest.mark.parametrize("payload", [None, [], {}, {"albums": []}, {"albums": {"rg-1": []}},
                                     {"albums": {"rg-1": {"cdart": [{"url": "x"}]}}},
                                     {"albums": {"rg-1": {"albumcover": [{"id": "1"}, "texto"]}}}])
def test_fanart_tolerates_missing_or_malformed_answers(payload):
    assert fanart.cover_urls(FakeClient([("fanart.tv", payload)], fanart_key="K"), "rg-1") == []
    assert fanart.fetch_front(FakeClient([("fanart.tv", payload)], fanart_key="K"), "rg-1") is None


def test_fanart_skips_an_invalid_image_and_uses_the_next_one():
    client = FakeClient([("webservice.fanart.tv", FANART_JSON), ("mucho.jpg", b"<html>no es imagen</html>"),
                         ("poco.jpg", PNG)], fanart_key="K")
    assert fanart.fetch_front(client, "rg-1") == PNG


def test_fanart_accepts_a_single_entry_keyed_by_another_id():
    data = {"albums": {"otro-id": {"albumcover": [{"url": "https://assets.fanart.tv/a.jpg", "likes": "0"}]}}}
    assert fanart.cover_urls(FakeClient([("fanart.tv", data)], fanart_key="K"), "rg-1") == ["https://assets.fanart.tv/a.jpg"]


# ---------------------------------------------------------------- orquestación principal + respaldo
CAA_OK = [("front-1200", JPEG)]
CAA_MISSING = [("front-1200", None), ("front-500", None)]
CAA_DOWN = [("front-1200", BUSY), ("front-500", BUSY)]
FANART_OK = [("webservice.fanart.tv", FANART_JSON), ("assets.fanart.tv", PNG)]


def test_the_fallback_is_not_touched_when_the_main_source_works_or_when_there_is_no_key():
    client = FakeClient(CAA_OK + FANART_OK, fanart_key="K")
    assert cover_sources.fetch_cover(client, "rg-1") == JPEG and client.count("fanart.tv") == 0
    off = FakeClient(CAA_MISSING + FANART_OK)                                   # sin clave: nunca se consulta
    assert cover_sources.fetch_cover(off, "rg-1") is None and off.count("fanart.tv") == 0


def test_the_fallback_fills_in_when_the_main_source_has_no_cover_or_is_down():
    assert cover_sources.fetch_cover(FakeClient(CAA_MISSING + FANART_OK, fanart_key="K"), "rg-1") == PNG
    assert cover_sources.fetch_cover(FakeClient(CAA_DOWN + FANART_OK, fanart_key="K"), "rg-1") == PNG
    assert cover_sources.fetch_thumbnail(FakeClient([("front-250", BUSY)] + FANART_OK, fanart_key="K"), "rg-1") == PNG


def test_a_failure_is_reported_as_a_failure_and_not_as_missing():
    with pytest.raises(OnlineError, match="saturado"):
        cover_sources.fetch_cover(FakeClient(CAA_DOWN), "rg-1")                  # sin respaldo
    with pytest.raises(OnlineError, match="saturado"):                          # con respaldo que tampoco la tiene
        cover_sources.fetch_cover(FakeClient(CAA_DOWN + [("webservice.fanart.tv", None)], fanart_key="K"), "rg-1")
    with pytest.raises(OnlineError, match="saturado"):                          # con respaldo roto
        cover_sources.fetch_cover(FakeClient(CAA_DOWN + [("webservice.fanart.tv", OnlineError("clave"))], fanart_key="K"), "rg-1")


def test_a_broken_fallback_never_hides_the_main_verdict_of_no_cover():
    client = FakeClient(CAA_MISSING + [("webservice.fanart.tv", OnlineError("fanart.tv respondió con un error (HTTP 401)"))],
                        fanart_key="MALA")
    assert cover_sources.fetch_cover(client, "rg-1") is None


def test_an_invalid_image_from_the_main_source_is_an_online_error_or_uses_the_fallback():
    html = [("front-1200", b"<html>no es imagen</html>")]
    with pytest.raises(OnlineError, match="no válida"):
        cover_sources.fetch_cover(FakeClient(html), "rg-1")
    assert cover_sources.fetch_cover(FakeClient(html + FANART_OK, fanart_key="K"), "rg-1") == PNG


def test_offline_always_propagates_even_with_a_fallback():
    client = FakeClient([("front-1200", OfflineError("Modo sin conexión activo"))] + FANART_OK, fanart_key="K")
    with pytest.raises(OfflineError):
        cover_sources.fetch_cover(client, "rg-1")


# ---------------------------------------------------------------- ajustes
def _with_env(tmp_path, fn, **extra):
    saved = {k: os.environ.get(k) for k in ("SONOTECA_DATA_DIR", "SONOTECA_OFFLINE", "SONOTECA_CONTACT",
                                             "SONOTECA_FANART_KEY", "SONOTECA_FANART_CLIENT_KEY")}
    for key in saved:
        os.environ.pop(key, None)
    os.environ["SONOTECA_DATA_DIR"] = str(tmp_path)
    os.environ.update(extra)
    try:
        return fn()
    finally:
        for key, value in saved.items():
            if value is None:
                os.environ.pop(key, None)
            else:
                os.environ[key] = value


def test_settings_keep_the_fanart_keys_and_the_environment_can_override_them(tmp_path):
    def roundtrip():
        assert online_settings.load().fanart_key == "" and online_settings.load().fanart_client_key == ""
        online_settings.save(online_settings.Settings(offline=False, contact="a@b.c", fanart_key="K1", fanart_client_key="P1"))
        loaded = online_settings.load()
        assert (loaded.fanart_key, loaded.fanart_client_key, loaded.contact) == ("K1", "P1", "a@b.c")
        return True
    assert _with_env(tmp_path, roundtrip)

    def overridden():
        loaded = online_settings.load()
        assert (loaded.fanart_key, loaded.fanart_client_key) == ("ENV", "ENVP")
        assert online_settings.load(apply_env=False).fanart_key == "K1"
        return True
    assert _with_env(tmp_path, overridden, SONOTECA_FANART_KEY="ENV", SONOTECA_FANART_CLIENT_KEY="ENVP")


# ---------------------------------------------------------------- «sin portada» frente a «no se pudo cargar»
def _candidate():
    return SimpleNamespace(release_group_id="rg-1", title="Disco", artist="Banda", year=1999, kind="Album",
                           confident=True, length_match=False, via="search")


def test_the_dialog_payload_tells_missing_from_failed_thumbnails(tmp_path):
    from sonoteca.ui.online_controller import OnlineController

    def run():
        payload = OnlineController._candidate_payload
        ok = payload(FakeClient([("front-250", JPEG)]), _candidate())
        assert ok["previewState"] == "ok" and Path(ok["previewPath"]).is_file()
        missing_candidate = _candidate()
        missing_candidate.release_group_id = "rg-2"
        missing = payload(FakeClient([("front-250", None)]), missing_candidate)
        assert missing["previewState"] == "none" and missing["previewPath"] == ""
        failed_candidate = _candidate()
        failed_candidate.release_group_id = "rg-3"
        failed = payload(FakeClient([("front-250", BUSY)]), failed_candidate)
        assert failed["previewState"] == "error" and failed["previewPath"] == ""
        assert failed["title"] == "Disco" and failed["id"] == "rg-3"
        return True
    old = os.environ.get("SONOTECA_CACHE_DIR")
    os.environ["SONOTECA_CACHE_DIR"] = str(tmp_path / "cache")
    try:
        assert run()
    finally:
        if old is None:
            os.environ.pop("SONOTECA_CACHE_DIR", None)
        else:
            os.environ["SONOTECA_CACHE_DIR"] = old


# ---------------------------------------------------------------- lote: pausar en vez de rendirse
def _library(tmp_path):
    conn = connect(tmp_path / "h.db")
    conn.row_factory = sqlite3.Row
    return conn


def _run(tmp_path, jobs, behaviour, cancelled=lambda: False):
    """Ejecuta el lote con `_do_album` simulado: behaviour(n) devuelve el resultado o lanza OnlineError."""
    conn = _library(tmp_path)
    calls = []
    sleeps = []
    messages = []

    def fake_album(client, conn_, album_id):
        calls.append(album_id)
        return behaviour(len(calls))

    original = harvest._do_album
    harvest._do_album = fake_album
    try:
        out = harvest.run(conn, SimpleNamespace(), harvest.Plan(albums=list(range(1, jobs + 1))),
                          progress=lambda d, t, label: messages.append(label), cancelled=cancelled, sleep=sleeps.append)
    finally:
        harvest._do_album = original
    return out, calls, sleeps, messages


def test_a_streak_of_errors_pauses_and_then_continues_instead_of_aborting(tmp_path):
    def behaviour(n):
        if n <= 5:
            raise OnlineError("sin red")
        return "cover"
    out, calls, sleeps, messages = _run(tmp_path, 10, behaviour)
    assert out["paused"] == 1 and out["errors"] == 5 and out["done"] == 5 and out["covers"] == 5
    assert out["aborted"] is False and out["cancelled"] is False and len(calls) == 10
    assert sum(sleeps) == harvest.PAUSE_SECONDS[0] and any("reintentando en" in m for m in messages)


def test_it_only_gives_up_after_the_last_pause(tmp_path):
    out, calls, sleeps, _ = _run(tmp_path, 25, lambda n: (_ for _ in ()).throw(OnlineError("sin red")))
    assert out["aborted"] is True and out["paused"] == 3 and out["errors"] == 20 and len(calls) == 20
    assert sum(sleeps) == sum(harvest.PAUSE_SECONDS)


def test_cancelling_during_a_pause_stops_the_batch_without_aborting(tmp_path):
    state = {"calls": 0}

    def cancelled():
        state["calls"] += 1
        return state["calls"] > 8          # unos pocos trabajos y ya dentro de la pausa

    out, calls, sleeps, _ = _run(tmp_path, 25, lambda n: (_ for _ in ()).throw(OnlineError("sin red")), cancelled=cancelled)
    assert out["cancelled"] is True and out["aborted"] is False and len(sleeps) < harvest.PAUSE_SECONDS[0]


def test_isolated_errors_do_not_trigger_a_pause(tmp_path):
    out, _, sleeps, _ = _run(tmp_path, 12, lambda n: (_ for _ in ()).throw(OnlineError("x")) if n % 3 == 0 else "cover")
    assert out["errors"] == 4 and out["paused"] == 0 and sleeps == [] and out["covers"] == 8


# ---------------------------------------------------------------- texto de código y QML
def test_everything_is_wired_through_the_cover_sources():
    enrich = _read("online", "enrich.py")
    assert "cover_sources.fetch_thumbnail(" in enrich and "cover_sources.fetch_cover(" in enrich and "coverart." not in enrich
    controller = _read("ui", "online_controller.py")
    assert "cover_sources.fetch_cover(client, release_group_id)" in controller and "coverart." not in controller
    assert '"previewState": state' in controller and "def setFanartKeys(" in controller
    http = _read("online", "http.py")
    assert '"fanart.tv": 0.5' in http and '"fanart.tv": "fanart.tv"' in http


def test_the_dialogs_show_the_failure_offer_a_retry_and_explain_the_optional_fallback():
    lookup = _read("ui", "qml", "AlbumLookup.qml")
    assert 'modelData.previewState === "error" ? "no se pudo\\ncargar" : "sin\\nportada"' in lookup
    assert "function previewErrorCount()" in lookup and "function retry()" in lookup and 'label: "Reintentar"' in lookup
    settings = _read("ui", "qml", "OnlineSettings.qml")
    for fragment in ("fanartField.reset(online.fanartKey, false)", "online.setFanartKeys(fanartField.text.trim(), fanartClientField.text.trim())",
                     "Respaldo de portadas (opcional)", "Revisa las condiciones de fanart.tv"):
        assert fragment in settings, fragment
    assert "root.summary.paused" in _read("ui", "qml", "HarvestDialog.qml")


# ---------------------------------------------------------------- con el HttpClient real (httpx.MockTransport)
def test_real_http_client_falls_back_to_fanart_when_cover_art_archive_is_saturated(tmp_path):
    httpx = pytest.importorskip("httpx")
    from test_online import FakeTime, Net, js, url_has

    from sonoteca.online.http import HttpClient, RateLimiter
    from sonoteca.online.settings import Settings

    def make(key):
        time = FakeTime()
        net = Net({url_has("coverartarchive.org"): httpx.Response(503),
                   url_has("webservice.fanart.tv"): js(FANART_JSON),
                   url_has("assets.fanart.tv/mucho.jpg"): httpx.Response(200, content=JPEG)})
        client = HttpClient(Settings(offline=False, contact="t@example.com", fanart_key=key), transport=httpx.MockTransport(net),
                            cache_dir=tmp_path / ("http" + key), limiter=RateLimiter(clock=time.clock, sleep=time.sleep),
                            sleep=time.sleep, clock=time.clock)
        return client, net

    client, net = make("K")
    assert cover_sources.fetch_cover(client, "rg-1") == JPEG
    assert any("api_key=K" in str(call.url) for call in net.calls)
    client, net = make("")
    with pytest.raises(OnlineError, match="saturado"):
        cover_sources.fetch_cover(client, "rg-1")
    assert net.count("fanart.tv") == 0
