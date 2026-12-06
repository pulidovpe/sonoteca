"""La letra para el móvil: líneas ya armadas, traducciones alineadas y una revisión que avisa de los cambios."""
from __future__ import annotations

import threading

import pytest
from sync_support import add_track
from test_sync_server import Client, _pair

from sonoteca.core import lyrics as core_lyrics
from sonoteca.core.db import connect
from sonoteca.sync.lyrics_payload import lyrics_payload, revision, revisions
from sonoteca.sync.manifest import build_manifest
from sonoteca.sync.server import make_server

LRC = "[ar:Alguien]\n[00:01.00]hola\n[00:02.50]adiós\n[00:04:00]fin"


@pytest.fixture
def lib(tmp_path):
    conn = connect(tmp_path / "lib.db")
    t1 = add_track(conn, tmp_path / "m", "uno")
    t2 = add_track(conn, tmp_path / "m", "dos", album="Otro", track_no=2)
    yield conn, t1, t2
    conn.close()


def test_synced_lyrics_come_as_lines_with_milliseconds(lib):
    conn, t1, _ = lib
    core_lyrics.save_lyrics(conn, t1, plain="hola\nadiós\nfin", synced=LRC, language="es")
    payload = lyrics_payload(conn, t1)
    assert payload["synced"] is True
    assert payload["lines"] == [{"t": 1000, "text": "hola"}, {"t": 2500, "text": "adiós"}, {"t": 4000, "text": "fin"}]
    assert payload["language"] == "es" and payload["synced_lrc"] == LRC       # los campos originales se conservan
    assert payload["translations"] == []


def test_plain_lyrics_have_no_times(lib):
    conn, t1, _ = lib
    core_lyrics.save_lyrics(conn, t1, plain="uno\ndos\n\ntres", synced=None)
    payload = lyrics_payload(conn, t1)
    assert payload["synced"] is False
    assert payload["lines"] == [{"t": -1, "text": "uno"}, {"t": -1, "text": "dos"}, {"t": -1, "text": ""}, {"t": -1, "text": "tres"}]


def test_a_translation_comes_aligned_line_by_line(lib):
    conn, t1, _ = lib
    core_lyrics.save_lyrics(conn, t1, plain=None, synced=LRC, language="en")
    core_lyrics.save_translation(conn, t1, "es", ["hello", "bye", "end"], "DeepL")
    core_lyrics.save_translation(conn, t1, "fr", ["salut", "adieu", "fin"], "Google")
    translations = lyrics_payload(conn, t1)["translations"]
    assert translations == [
        {"lang": "ES", "provider": "DeepL", "lines": ["hello", "bye", "end"]},
        {"lang": "FR", "provider": "Google", "lines": ["salut", "adieu", "fin"]},
    ]


def test_a_misaligned_translation_is_left_out_like_the_desktop_does(lib):
    conn, t1, _ = lib
    core_lyrics.save_lyrics(conn, t1, plain=None, synced=LRC)
    core_lyrics.save_translation(conn, t1, "es", ["solo una línea"], "x")
    core_lyrics.save_translation(conn, t1, "fr", ["a", "b", "c"], "y")
    assert [t["lang"] for t in lyrics_payload(conn, t1)["translations"]] == ["FR"]


def test_no_lyrics_or_instrumental_means_none(lib):
    conn, t1, t2 = lib
    assert lyrics_payload(conn, t1) is None
    core_lyrics.save_lyrics(conn, t2, plain=None, synced=None, instrumental=True)
    assert lyrics_payload(conn, t2) is None
    assert revisions(conn) == {}


def test_the_revision_changes_with_the_text_and_with_any_translation(lib):
    conn, t1, _ = lib
    core_lyrics.save_lyrics(conn, t1, plain="a\nb", synced=None)
    first = lyrics_payload(conn, t1)["rev"]
    assert first == lyrics_payload(conn, t1)["rev"] and len(first) == 16     # estable
    core_lyrics.save_translation(conn, t1, "es", ["A", "B"], "x")
    with_translation = lyrics_payload(conn, t1)["rev"]
    assert with_translation != first
    core_lyrics.save_translation(conn, t1, "es", ["A", "BB"], "x")            # otra traducción del mismo idioma
    assert lyrics_payload(conn, t1)["rev"] != with_translation
    core_lyrics.save_lyrics(conn, t1, plain="a\nc", synced=None)               # otra letra (descarta las traducciones)
    assert lyrics_payload(conn, t1)["rev"] not in (first, with_translation)


def test_the_revision_function_does_not_depend_on_the_order_of_translations():
    a = revision("s", "o", [("ES", "x"), ("FR", "y")])
    assert a == revision("s", "o", [("FR", "y"), ("ES", "x")])
    assert a != revision("s", "o", [("ES", "x")])
    assert revision(None, None, []) == revision("", "", [])


def test_the_manifest_announces_the_same_revision_as_the_lyrics_route(lib):
    conn, t1, t2 = lib
    core_lyrics.save_lyrics(conn, t1, plain=None, synced=LRC)
    core_lyrics.save_translation(conn, t1, "es", ["hello", "bye", "end"], "DeepL")
    by_title = {t["title"]: t for t in build_manifest(conn)["tracks"]}
    assert by_title["uno"]["has_lyrics"] is True and by_title["uno"]["lyrics_rev"] == lyrics_payload(conn, t1)["rev"]
    assert by_title["dos"]["has_lyrics"] is False and by_title["dos"]["lyrics_rev"] is None
    assert "track_id" not in by_title["uno"]                                    # el id interno no sale del escritorio


def test_the_route_serves_the_new_fields(tmp_path):
    db = tmp_path / "lib.db"
    conn = connect(db)
    t1 = add_track(conn, tmp_path / "m", "uno")
    server = make_server(db, host="127.0.0.1", port=0, tls_dir=tmp_path / "tls")
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        client = Client(server, _pair(server))
        uuid = conn.execute("SELECT uuid FROM tracks WHERE id = ?", (t1,)).fetchone()[0]
        assert client.call("GET", f"/v1/tracks/{uuid}/lyrics")[0].status == 404
        core_lyrics.save_lyrics(conn, t1, plain=None, synced=LRC, language="en")
        core_lyrics.save_translation(conn, t1, "es", ["hello", "bye", "end"], "DeepL")
        status, data = client.json("GET", f"/v1/tracks/{uuid}/lyrics")
        assert status == 200 and data["synced"] is True
        assert data["lines"][0] == {"t": 1000, "text": "hola"}
        assert data["translations"][0]["lang"] == "ES" and data["translations"][0]["lines"][2] == "end"
        assert data["rev"] == revisions(conn)[t1]
    finally:
        server.shutdown()
        server.server_close()
        conn.close()
