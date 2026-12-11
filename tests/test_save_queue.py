"""Parte D4: guardar como lista una cola con pistas temporales («Solo reproducir»)."""
import os

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")

from pathlib import Path
from types import SimpleNamespace
from unittest import mock

import pytest

from sonoteca.core import dropped
from sonoteca.core.db import connect

SRC = Path(__file__).resolve().parent.parent / "src" / "sonoteca"


def _read(*parts):
    return SRC.joinpath(*parts).read_text(encoding="utf-8")


# ---------------------------------------------------------------- ids de la biblioteca por ruta (sin Qt)
def _library_with(tmp_path, names):
    conn = connect(tmp_path / "t.db")
    with conn:
        conn.execute("INSERT INTO artists (name, sort_name) VALUES ('X','X')")
        conn.execute("INSERT INTO albums (title, album_artist_id) VALUES ('Disco', 1)")
        for n, name in enumerate(names, 1):
            file = tmp_path / name
            file.write_bytes(b"x")
            conn.execute("INSERT INTO files (path,size,mtime_ns,format,kind) VALUES (?,?,?,?,?)",
                         (str(file.resolve()), 1, 1, "mp3", "audio"))
            conn.execute("INSERT INTO tracks (file_id,album_id,artist_id,title,duration) VALUES (?,?,?,?,?)",
                         (n, 1, 1, name, 1.0))
    return conn


def test_library_ids_keep_the_requested_order_and_use_zero_for_unknown_files(tmp_path):
    conn = _library_with(tmp_path, ["a.mp3", "b.mp3"])
    stranger = tmp_path / "otra.mp3"
    stranger.write_bytes(b"x")
    ids = dropped.library_ids(conn, [tmp_path / "b.mp3", stranger, str(tmp_path / "a.mp3")])
    assert ids == [2, 0, 1]
    assert dropped.library_ids(conn, []) == []


# ---------------------------------------------------------------- entradas de la cola (Qt + ffmpeg)
@pytest.fixture
def env(tmp_path):
    pytest.importorskip("PySide6.QtCore")
    from conftest import FFMPEG, make_mp3
    if FFMPEG is None:
        pytest.skip("ffmpeg no disponible")
    from fakes import FakeBackend

    from sonoteca.core import library
    from sonoteca.core.scanner import scan
    from sonoteca.ui.player_controller import PlayerController

    root = tmp_path / "music"
    make_mp3(root / "A/1.mp3", title="De la biblioteca", artist="X", album="Disco", track="1/1")
    outside = tmp_path / "fuera"
    make_mp3(outside / "1.mp3", title="Suelta 1", artist="Y", album="Otro")
    db = tmp_path / "t.db"
    conn = connect(db)
    scan(conn, root)
    library_id = library.list_tracks(conn)[0]["id"]
    conn.close()
    return SimpleNamespace(ctrl=PlayerController(FakeBackend(), db), outside=outside, library_id=library_id)


def test_queue_entries_tell_which_tracks_are_temporary_and_where_they_are(env):
    ctrl = env.ctrl
    ctrl.playDropped([str(env.outside)])
    ctrl.addToQueue([env.library_id])
    first, second = ctrl.queueEntries()
    assert first["temp"] is True and first["id"] < 0 and first["path"] == str(env.outside / "1.mp3")
    assert first["external"] is False
    assert second == {"id": env.library_id, "temp": False, "path": "", "external": False}


def test_queue_entries_flag_files_on_an_external_device(env):
    ctrl = env.ctrl
    ctrl.playDropped([str(env.outside)])
    with mock.patch("sonoteca.core.dropped.is_external", return_value=True):
        assert [e["external"] for e in ctrl.queueEntries()] == [True]


# ---------------------------------------------------------------- QML (comprobación del texto)
def test_saving_the_queue_adds_temporary_tracks_first_and_refuses_external_ones():
    main = _read("ui", "qml", "Main.qml")
    save = main[main.index("function saveQueueAsPlaylist("):main.index("function finishSavingQueue(")]
    assert "player.queueEntries()" in save and "e.external" in save and "dispositivo externo" in save
    assert save.index("e.external") < save.index("namePrompt.ask(") < save.index("scanner.addDropped(")
    assert "target: scanner" in main and "enabled: win.savingQueue" in main
    assert "function onDropFinished(result)" in main and "scanner.idsForPaths(" in main


def test_the_scan_controller_exposes_ids_for_paths():
    controller = _read("ui", "scan_controller.py")
    assert "def idsForPaths(" in controller and "dropped.library_ids(" in controller
