"""Nombre completo al pasar el ratón (cuadrícula), portada de lista al azar y recreable, y letra en segundo plano al reproducir."""
from __future__ import annotations

import contextlib
import os
from datetime import datetime, timedelta
from pathlib import Path
from types import SimpleNamespace

import pytest
from sync_support import add_track

from sonoteca.core import lyrics as lyrics_store
from sonoteca.core import playlists as pl
from sonoteca.core.db import connect
from sonoteca.core.prefs import Prefs
from sonoteca.online import settings as online_settings
from sonoteca.online.http import OnlineError

QML = Path(__file__).resolve().parent.parent / "src" / "sonoteca" / "ui"


def _read(*parts):
    return QML.joinpath(*parts).read_text(encoding="utf-8")


@contextlib.contextmanager
def _env(data_dir, **extra):
    names = ("SONOTECA_DATA_DIR", "SONOTECA_OFFLINE", "SONOTECA_CONTACT", "SONOTECA_CACHE_DIR")
    saved = {k: os.environ.get(k) for k in names}
    for key in names:
        os.environ.pop(key, None)
    os.environ["SONOTECA_DATA_DIR"] = str(data_dir)
    os.environ.update(extra)
    try:
        yield
    finally:
        for key, value in saved.items():
            if value is None:
                os.environ.pop(key, None)
            else:
                os.environ[key] = value


# ---------------------------------------------------------------- 1) nombre completo al pasar el ratón
def test_album_and_artist_cards_show_the_full_name_on_hover_without_blocking_clicks():
    card = _read("qml", "AlbumCard.qml")
    for fragment in ("id: textColumn", "id: titleText", "id: subtitleText", "id: nameHover", "nameHover.containsMouse",
                     "text: root.title + (root.subtitle !== \"\" ? \"\\n\" + root.subtitle : \"\")"):
        assert fragment in card, fragment
    # el MouseArea de solo-hover va DESPUÉS (encima) del que recibe los clics y no acepta botones
    assert card.index("acceptedButtons: Qt.NoButton") > card.index("acceptedButtons: Qt.LeftButton | Qt.RightButton")


def test_playlist_cards_show_the_full_name_on_hover_in_the_playlists_page_and_the_home_page():
    page, home = _read("qml", "PlaylistsPage.qml"), _read("qml", "HomePage.qml")
    assert page.count("id: nameHover") == 1 and "id: listName" in page and "text: modelData.name\n" in page
    assert "acceptedButtons: Qt.NoButton" in page and "nameHover.containsMouse && modelData.name !== \"\"" in page
    assert home.count("id: nameHover") == 1 and "id: cardName" in home and "acceptedButtons: Qt.NoButton" in home
    # los conteos de las pruebas de menú de listas siguen valiendo: no se añadió ningún botón derecho ni ⋮
    assert page.count("m.button === Qt.RightButton") == 2 and page.count("Theme.iconMore") == 2


# ---------------------------------------------------------------- 2) portada de lista al azar y recreable
def _library(tmp_path, albums=6):
    conn = connect(tmp_path / "library.db")
    tracks = [add_track(conn, tmp_path / "m", f"t{i}", artist="Banda", album=f"Disco {i}") for i in range(albums)]
    playlist = pl.create(conn, "Lista")
    pl.add_tracks(conn, playlist, tracks)
    album_ids = [r["album_id"] for r in conn.execute("SELECT album_id FROM tracks ORDER BY id")]
    return conn, playlist, album_ids


def test_without_a_seed_the_cover_keeps_the_first_albums_in_order(tmp_path):
    conn, playlist, albums = _library(tmp_path)
    assert pl.cover_album_ids(conn, playlist) == albums[:4]
    assert pl.cover_album_ids(conn, playlist, 2) == albums[:2]


def test_with_a_seed_the_choice_is_random_but_repeatable(tmp_path):
    conn, playlist, albums = _library(tmp_path)
    results = {seed: tuple(pl.cover_album_ids(conn, playlist, 4, seed=seed)) for seed in range(1, 40)}
    for seed, chosen in results.items():
        assert len(chosen) == 4 and len(set(chosen)) == 4 and set(chosen) <= set(albums)
        assert tuple(pl.cover_album_ids(conn, playlist, 4, seed=seed)) == chosen        # misma semilla, misma portada
    assert len(set(results.values())) > 5                                              # y semillas distintas dan portadas distintas


def test_with_four_albums_or_fewer_the_seed_only_reorders_them(tmp_path):
    conn, playlist, albums = _library(tmp_path, albums=3)
    for seed in range(1, 12):
        assert sorted(pl.cover_album_ids(conn, playlist, 4, seed=seed)) == sorted(albums)
    conn1, playlist1, albums1 = _library(tmp_path / "uno", albums=1)
    assert pl.cover_album_ids(conn1, playlist1, 4, seed=7) == albums1


def test_the_default_seed_is_stable_and_differs_between_lists():
    seeds = [pl.default_cover_seed(i) for i in range(1, 8)]
    assert seeds == [pl.default_cover_seed(i) for i in range(1, 8)] and len(set(seeds)) == 7
    assert all(0 < s < 2 ** 31 for s in seeds)


def test_the_controller_recreates_the_cover_as_many_times_as_wanted(tmp_path):
    from sonoteca.ui.playlist_controller import PlaylistController

    conn, playlist, albums = _library(tmp_path)
    ctrl = PlaylistController(tmp_path / "library.db")
    changes = []
    ctrl.changed.connect(lambda: changes.append(1))
    seen = [tuple(ctrl.coverAlbums(playlist))]
    for _ in range(6):
        before = tuple(ctrl.coverAlbums(playlist))
        assert ctrl.regenerateCover(playlist) is True
        after = tuple(ctrl.coverAlbums(playlist))
        assert after != before and len(set(after)) == 4 and set(after) <= set(albums)
        assert tuple(ctrl.coverAlbums(playlist)) == after                              # estable hasta la próxima vez
        seen.append(after)
    assert len(changes) == 6 and len(set(seen)) > 3


def test_the_new_cover_is_remembered_in_the_preferences_between_sessions(tmp_path):
    from sonoteca.ui.playlist_controller import PlaylistController

    conn, playlist, albums = _library(tmp_path)
    prefs_file = tmp_path / "ui_prefs.json"
    first = PlaylistController(tmp_path / "library.db")
    first.set_prefs(Prefs(prefs_file))
    default_cover = first.coverAlbums(playlist)
    first.regenerateCover(playlist)
    chosen = first.coverAlbums(playlist)
    assert chosen != default_cover
    second = PlaylistController(tmp_path / "library.db")                              # «otra sesión»
    second.set_prefs(Prefs(prefs_file))
    assert second.coverAlbums(playlist) == chosen
    unaware = PlaylistController(tmp_path / "library.db")                              # sin preferencias: portada por defecto
    assert unaware.coverAlbums(playlist) == default_cover == PlaylistController(tmp_path / "library.db").coverAlbums(playlist)


def test_a_list_with_nothing_to_choose_from_says_so(tmp_path):
    from sonoteca.ui.playlist_controller import PlaylistController

    conn, playlist, _ = _library(tmp_path, albums=1)
    empty = pl.create(conn, "Vacía")
    ctrl = PlaylistController(tmp_path / "library.db")
    messages = []
    ctrl.message.connect(messages.append)
    assert ctrl.regenerateCover(playlist) is False and ctrl.regenerateCover(empty) is False
    assert "solo tiene un álbum" in messages[0] and "vacía" in messages[1]


def test_the_menu_the_list_page_and_the_app_offer_to_recreate_the_cover():
    menu, detail, app = _read("qml", "PlaylistMenu.qml"), _read("qml", "PlaylistDetail.qml"), _read("app.py")
    assert 'id: coverItem; text: "Recrear portada"' in menu and "playlists.regenerateCover(root.playlistId)" in menu
    assert 'label: "Recrear portada"' in detail and "playlists.regenerateCover(page.playlistId)" in detail
    assert "playlists.set_prefs(ui_prefs.store)" in app and "def store(self)" in _read("prefs_controller.py")


# ---------------------------------------------------------------- 3) letra en segundo plano al reproducir
class _Client:
    def close(self):
        pass


class _Env:
    """Biblioteca con una pista con artista, otra sin artista y un controlador de letras con LRCLIB simulado."""

    def __init__(self, tmp_path, offline):
        from sonoteca.ui import lyrics_controller as lc
        from sonoteca.ui.lyrics_controller import LyricsController

        online_settings.save(online_settings.Settings(offline=offline))
        self.conn = connect(tmp_path / "library.db")
        self.track = add_track(self.conn, tmp_path / "m", "a", artist="Banda", title="Canción")
        self.anonymous = add_track(self.conn, tmp_path / "m", "b", artist="Artista desconocido", title="Sin artista")
        self.ctrl = LyricsController(tmp_path / "library.db", client_factory=_Client,
                                     key_store=SimpleNamespace(get=lambda: "", set=lambda key: None, delete=lambda: None))
        self.calls, self.ready, self.errors, self.progress = [], [], [], []
        self.ctrl.lyricsReady.connect(lambda track_id, doc: self.ready.append((track_id, doc)))
        self.ctrl.lyricsError.connect(self.errors.append)
        self.ctrl.progress.connect(self.progress.append)
        self.lc = lc
        self.original = lc.flow.fetch_lyrics
        self.behaviour = lambda track_id: {"stored": True, "found": True, "lines": []}
        lc.flow.fetch_lyrics = self._fake

    def _fake(self, client, conn, track_id, lang="", force=False):
        self.calls.append((track_id, force))
        return self.behaviour(track_id)

    def prefetch(self, track_id):
        self.ctrl.schedulePrefetch(track_id)
        self.ctrl._prefetch_now()
        if self.ctrl._thread is not None:
            self.ctrl._thread.join(5)
        _pump()

    def restore(self):
        self.lc.flow.fetch_lyrics = self.original


def _active(timer):
    return timer.isActive() if hasattr(timer, "isActive") else timer.active


def _pump():
    """Las señales emitidas desde el hilo de trabajo llegan en cola: hay que procesar eventos para que se entreguen
    (en la aplicación lo hace el bucle de eventos)."""
    try:
        from PySide6.QtCore import QCoreApplication
    except ImportError:
        return
    app = QCoreApplication.instance()
    if app is not None:
        app.processEvents()


def _with_lyrics(tmp_path, offline, body):
    with _env(tmp_path):
        env = _Env(tmp_path, offline)
        try:
            return body(env)
        finally:
            env.restore()


def test_playing_a_song_downloads_its_lyrics_in_the_background_when_internet_is_on(tmp_path, qapp):
    def body(env):
        env.prefetch(env.track)
        assert env.calls == [(env.track, False)] and [i for i, _ in env.ready] == [env.track]
        assert env.errors == [] and env.progress == [] and env.ctrl.busy is False          # nada en pantalla
        return True
    assert _with_lyrics(tmp_path, False, body)


def test_nothing_is_requested_with_the_offline_mode_on(tmp_path, qapp):
    def body(env):
        env.prefetch(env.track)
        assert env.calls == [] and env.ctrl._thread is None
        return True
    assert _with_lyrics(tmp_path, True, body)


def test_it_does_not_ask_again_for_lyrics_already_stored_or_recently_not_found(tmp_path, qapp):
    def body(env):
        lyrics_store.save_lyrics(env.conn, env.track, plain="hola", synced=None)
        env.prefetch(env.track)
        assert env.calls == []
        lyrics_store.save_not_found(env.conn, env.anonymous)
        env.prefetch(env.anonymous)
        assert env.calls == []                                                             # (además no tiene artista)
        extra = add_track(env.conn, tmp_path / "m", "c", artist="Otra", title="Perdida")
        lyrics_store.save_not_found(env.conn, extra)
        env.prefetch(extra)
        assert env.calls == []                                                             # buscada hace un momento
        old = (datetime.now() - timedelta(days=40)).isoformat(timespec="seconds")
        with env.conn:
            env.conn.execute("UPDATE lyrics SET fetched_at = ? WHERE track_id = ?", (old, extra))
        env.prefetch(extra)
        assert env.calls == [(extra, False)]                                               # pasado el tiempo, se reintenta
        return True
    assert _with_lyrics(tmp_path, False, body)


@pytest.mark.parametrize("which", ["unknown_artist", "temporary", "zero", "missing"])
def test_it_skips_tracks_that_cannot_have_lyrics(tmp_path, which, qapp):
    def body(env):
        track = {"unknown_artist": env.anonymous, "temporary": -3, "zero": 0, "missing": 99999}[which]
        env.prefetch(track)
        assert env.calls == [] and env.errors == []
        return True
    assert _with_lyrics(tmp_path, False, body)


def test_failures_in_the_background_never_reach_the_screen(tmp_path, qapp):
    def body(env):
        def broken(track_id):
            raise OnlineError("LRCLIB está saturado")
        env.behaviour = broken
        env.prefetch(env.track)
        assert env.calls == [(env.track, False)] and env.errors == [] and env.ready == [] and env.ctrl.busy is False
        env.behaviour = lambda track_id: (_ for _ in ()).throw(RuntimeError("inesperado"))
        env.prefetch(env.track)
        assert env.errors == [] and env.ctrl.busy is False
        return True
    assert _with_lyrics(tmp_path, False, body)


def test_a_busy_controller_retries_a_little_later_instead_of_complaining(tmp_path, qapp):
    def body(env):
        env.ctrl._busy = True                                                              # p. ej. traduciendo
        env.ctrl.schedulePrefetch(env.track)
        env.ctrl._prefetch_timer.stop()
        env.ctrl._prefetch_now()
        assert _active(env.ctrl._prefetch_timer) and env.ctrl._prefetch_waits == 1
        assert env.calls == [] and env.errors == [] and env.ctrl._thread is None
        env.ctrl._prefetch_timer.stop()
        env.ctrl._prefetch_waits = 20                                                      # tope de reintentos
        env.ctrl._prefetch_now()
        assert not _active(env.ctrl._prefetch_timer)
        env.ctrl.request(env.track, False)                                                 # lo que pide el usuario SÍ avisa
        assert env.errors and "Ya hay una consulta" in env.errors[0]
        return True
    assert _with_lyrics(tmp_path, False, body)


def test_the_background_download_does_not_block_what_the_user_asks_for_afterwards(tmp_path, qapp):
    def body(env):
        env.prefetch(env.track)
        env.ctrl.request(env.track, True)
        env.ctrl._thread.join(5)
        _pump()
        assert env.calls == [(env.track, False), (env.track, True)] and env.errors == []
        return True
    assert _with_lyrics(tmp_path, False, body)


def test_the_app_starts_the_background_download_only_while_a_song_plays():
    app, controller = _read("app.py"), _read("lyrics_controller.py")
    assert "def prefetch_lyrics()" in app and "if player.playing:" in app and "lyrics.schedulePrefetch(player.currentId)" in app
    assert "player.currentChanged.connect(prefetch_lyrics)" in app and "player.playingChanged.connect(prefetch_lyrics)" in app
    assert "self._spawn(work, quiet=True)" in controller and "PREFETCH_DELAY_MS = 600" in controller
