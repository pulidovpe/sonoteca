"""Parte D3: «Solo reproducir» (pistas temporales, solo en memoria)."""
import os

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")

import json
from pathlib import Path
from types import SimpleNamespace

import pytest

from sonoteca.core.temp_tracks import TempTracks, is_temp

SRC = Path(__file__).resolve().parent.parent / "src" / "sonoteca"


def _read(*parts):
    return SRC.joinpath(*parts).read_text(encoding="utf-8")


def _fake_reader(path):
    if "roto" in Path(path).name:
        raise ValueError("no se pudo leer")
    return SimpleNamespace(title=Path(path).stem, artist="", album="Disco", year=1999, kind="audio", format="mp3",
                           duration=3.5)


# ---------------------------------------------------------------- registro (sin Qt)
def test_temporary_ids_are_negative_and_never_reused():
    temps = TempTracks(_fake_reader)
    ids, skipped = temps.add(["/m/1.mp3", "/m/2.mp3"])
    assert ids == [-1, -2] and skipped == 0
    assert all(is_temp(i) for i in ids) and not is_temp(1) and not is_temp(0)
    temps.keep_only([])
    assert temps.add(["/m/3.mp3"]) == ([-3], 0)            # el contador no retrocede


def test_rows_have_the_keys_of_a_library_track_and_no_album_or_artist_link():
    temps = TempTracks(_fake_reader)
    (track_id,), _ = temps.add(["/m/1.mp3"])
    row = temps.get(track_id)
    for key in ("id", "path", "title", "artist", "album", "album_id", "artist_id", "year", "kind", "format", "duration"):
        assert key in row, key
    assert row["album_id"] == 0 and row["artist_id"] == 0
    assert row["artist"] == "Artista desconocido" and row["album"] == "Disco" and row["duration"] == 3.5
    assert temps.get(-99) is None and temps.get(5) is None


def test_unreadable_files_are_skipped_and_the_same_file_keeps_its_id():
    temps = TempTracks(_fake_reader)
    ids, skipped = temps.add(["/m/1.mp3", "/m/roto.mp3", "/m/2.mp3", "/m/1.mp3"])
    assert ids == [-1, -2, -1] and skipped == 1 and len(temps) == 2


def test_keep_only_forgets_what_left_the_queue():
    temps = TempTracks(_fake_reader)
    temps.add(["/m/1.mp3", "/m/2.mp3", "/m/3.mp3"])
    temps.keep_only([-2])
    assert len(temps) == 1 and temps.get(-2) is not None and temps.get(-1) is None
    assert temps.add(["/m/1.mp3"]) == ([-4], 0)            # olvidada: si vuelve, es una pista nueva


# ---------------------------------------------------------------- reproductor (Qt + ffmpeg)
@pytest.fixture
def env(tmp_path):
    pytest.importorskip("PySide6.QtCore")
    from conftest import FFMPEG, make_mp3
    if FFMPEG is None:
        pytest.skip("ffmpeg no disponible")
    from fakes import FakeBackend

    from sonoteca.core import library
    from sonoteca.core.db import connect
    from sonoteca.core.scanner import scan
    from sonoteca.ui.player_controller import PlayerController

    root = tmp_path / "music"
    make_mp3(root / "A/1.mp3", title="De la biblioteca", artist="X", album="Disco", track="1/1")
    outside = tmp_path / "fuera"
    make_mp3(outside / "1.mp3", title="Suelta 1", artist="Y", album="Otro")
    make_mp3(outside / "2.mp3", title="Suelta 2", artist="Y", album="Otro")
    db = tmp_path / "t.db"
    conn = connect(db)
    scan(conn, root)
    library_id = library.list_tracks(conn)[0]["id"]
    conn.close()
    backend = FakeBackend()
    state = tmp_path / "session.json"
    ctrl = PlayerController(backend, db, state_path=state)
    return SimpleNamespace(ctrl=ctrl, backend=backend, outside=outside, library_id=library_id, db=db, state=state,
                           PlayerController=PlayerController, FakeBackend=FakeBackend)


def _count(ctrl, table):
    return ctrl._conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]


def test_play_dropped_plays_them_without_adding_anything_to_the_library(env):
    ctrl = env.ctrl
    tracks_before = _count(ctrl, "tracks")
    ctrl.playDropped([str(env.outside)])
    assert ctrl.queueLength == 2 and ctrl.currentId < 0
    assert ctrl.currentTrack["title"] == "Suelta 1" and ctrl.currentTrack["artist"] == "Y"
    assert ctrl.currentTrack["albumId"] == 0 and ctrl.currentTrack["artistId"] == 0
    assert ctrl.currentTrack["hasAlbum"] is False and ctrl.currentTrack["hasArtist"] is False   # sin enlaces
    assert env.backend.loaded == env.outside / "1.mp3"
    assert [r["title"] for r in ctrl.queueItems()] == ["Suelta 1", "Suelta 2"]
    assert _count(ctrl, "tracks") == tracks_before and _count(ctrl, "files") == tracks_before
    assert ctrl.sourceInfo()["kind"] == ""                  # sin lista de origen: el panel dirá «Reproduciendo <canción>»


def test_play_dropped_replaces_the_current_queue(env):
    ctrl = env.ctrl
    ctrl.playTrackIds([env.library_id], 0)
    ctrl.playDropped([str(env.outside / "2.mp3")])
    assert [r["title"] for r in ctrl.queueItems()] == ["Suelta 2"]


def test_dropped_files_that_cannot_be_read_are_skipped_with_a_message(env, tmp_path):
    ctrl = env.ctrl
    broken = tmp_path / "fuera" / "roto.mp3"
    broken.write_bytes(b"esto no es un mp3")
    messages = []
    ctrl.queueMessage.connect(messages.append)
    ctrl.playDropped([str(env.outside)])
    assert ctrl.queueLength == 2 and len(messages) == 1 and "1" in messages[0]
    only_broken = []
    ctrl.queueMessage.connect(only_broken.append)
    ctrl.playDropped([str(broken)])
    assert ctrl.queueLength == 2 and only_broken                      # no se tocó la lista que sonaba


def test_temporary_tracks_do_not_count_plays(env):
    ctrl, backend = env.ctrl, env.backend
    ctrl.playDropped([str(env.outside / "1.mp3")])
    revision = ctrl.statsRevision
    for ms in (0, 400, 800, 1200, 1600, 2000):
        backend.positionChanged.emit(ms)
    assert ctrl.statsRevision == revision and _count(ctrl, "play_stats") == 0
    assert ctrl.playsOf(ctrl.currentId) == 0


def test_temporary_tracks_can_be_queued_next_and_moved_like_any_other(env):
    ctrl = env.ctrl
    ctrl.playDropped([str(env.outside / "1.mp3")])
    first = ctrl.currentId
    ctrl.addToQueue([env.library_id, -99])                          # -99 no existe: se ignora
    ctrl.playNext([first])
    assert ctrl.queueLength == 3 and -99 not in ctrl.queueTrackIds()
    ctrl.playQueueAt(ctrl.queueLength - 1)
    assert ctrl.currentId == env.library_id and ctrl.currentTrack["hasAlbum"] is True


def test_starting_something_else_forgets_the_temporary_tracks(env):
    ctrl = env.ctrl
    ctrl.playDropped([str(env.outside)])
    assert len(ctrl._temps) == 2
    ctrl.playTrackIds([env.library_id], 0)
    assert len(ctrl._temps) == 0 and ctrl.currentId == env.library_id


def test_temporary_tracks_are_not_saved_in_the_session(env):
    ctrl = env.ctrl
    ctrl.playDropped([str(env.outside)])
    ctrl.addToQueue([env.library_id])
    ctrl.saveState()
    saved = json.loads(env.state.read_text(encoding="utf-8"))
    assert len(saved["queue"]["items"]) == 1 and not saved["queue"]["items"][0].startswith(str(env.outside))
    fresh = env.PlayerController(env.FakeBackend(), env.db, state_path=env.state)
    assert fresh.restoreState() is True and fresh.queueTrackIds() == [env.library_id]


def test_pause_and_resume_work_on_a_temporary_track(env):
    ctrl, backend = env.ctrl, env.backend
    ctrl.playDropped([str(env.outside / "1.mp3")])
    ctrl.toggle()
    assert backend.state == "paused"
    ctrl.toggle()
    assert backend.state == "playing"


# ---------------------------------------------------------------- QML (comprobación del texto)
def test_the_drop_dialog_offers_play_only():
    dialog = _read("ui", "qml", "DropDialog.qml")
    assert "property bool playOnlyAvailable: true" in dialog and "player.playDropped(root.urls)" in dialog
    assert "def playDropped(" in _read("ui", "player_controller.py")


def test_the_menu_and_the_window_protect_temporary_tracks():
    menu, main = _read("ui", "qml", "TrackMenu.qml"), _read("ui", "qml", "Main.qml")
    assert "readonly property bool hasTemp:" in menu
    for fragment in ('text: "Agregar a una lista\\u2026"; enabled: !root.hasTemp',
                     'text: "Ver letra"; enabled: root.ids.length === 1 && !root.hasTemp',
                     'text: "Editar tags\\u2026"; enabled: !root.hasTemp'):
        assert fragment in menu, fragment
    assert "enabled: player.hasTrack && player.currentId > 0" in main            # Ctrl+E
    edit = main[main.index("function editTags("):][:500]
    assert "ids[i] < 0" in edit and edit.index("ids[i] < 0") < edit.index("tagEditor.openFor")
    save = main[main.index("function finishSavingQueue("):][:700]
    assert "id > 0" in save                                                          # solo ids reales de la biblioteca
    remove = main[main.index("function confirmRemoveFromLibrary("):][:900]
    assert "ids[0] < 0" in remove


def test_the_controller_never_resolves_tracks_by_id_directly():
    source = _read("ui", "player_controller.py")
    assert source.count("library.get_track(") == 1                                   # solo dentro de _row
    assert "def _row(" in source and "self._temps.get(" in source
