"""Soltar o guardar una lista anula las exclusiones («carpeta quitada de la biblioteca»), salvo en dispositivos externos."""
from pathlib import Path
from unittest import mock

import pytest

from sonoteca.core import dropped, library_folders
from sonoteca.core.db import connect

SRC = Path(__file__).resolve().parent.parent / "src" / "sonoteca"


def _read(*parts):
    return SRC.joinpath(*parts).read_text(encoding="utf-8")


def _excluded_library(tmp_path):
    conn = connect(tmp_path / "t.db")
    folder = (tmp_path / "quitada").resolve()
    (folder / "sub").mkdir(parents=True)
    (tmp_path / "buena").mkdir()
    files = {"in_folder": folder / "a.mp3", "in_sub": folder / "sub" / "b.mp3", "loose": tmp_path / "buena" / "c.mp3",
             "fine": tmp_path / "buena" / "d.mp3"}
    for file in files.values():
        file.write_bytes(b"x")
    with conn:
        conn.execute("INSERT INTO excluded_paths (path, kind) VALUES (?, 'folder')", (str(folder),))
        conn.execute("INSERT INTO excluded_paths (path, kind) VALUES (?, 'file')", (str(files["loose"].resolve()),))
    return conn, folder, files


def test_reinclude_removes_the_exclusions_that_cover_what_was_dropped(tmp_path):
    conn, folder, files = _excluded_library(tmp_path)
    removed = dropped.reinclude(conn, [files["in_sub"], files["loose"], files["fine"]])
    assert removed == sorted([str(folder), str(files["loose"].resolve())])
    assert dropped.excluded_count(conn, files.values()) == 0
    assert dropped.reinclude(conn, files.values()) == []                         # ya no queda nada que quitar


def test_reinclude_covers_a_dropped_folder_and_ignores_what_is_not_excluded(tmp_path):
    conn, folder, files = _excluded_library(tmp_path)
    assert dropped.reinclude(conn, [files["fine"]]) == []
    assert len(library_folders.list_excluded(conn)) == 2                         # nada se tocó
    assert dropped.reinclude(conn, [folder / "sub"]) == [str(folder)]            # una subcarpeta de la excluida
    assert [e["path"] for e in library_folders.list_excluded(conn)] == [str(files["loose"].resolve())]


def test_reinclude_never_touches_external_devices(tmp_path):
    conn, folder, files = _excluded_library(tmp_path)
    with mock.patch("sonoteca.core.dropped.is_external", return_value=True):
        assert dropped.reinclude(conn, files.values()) == []
    assert len(library_folders.list_excluded(conn)) == 2


def test_files_from_a_removed_folder_come_back_and_survive_a_new_search(tmp_path):
    from conftest import FFMPEG, make_mp3
    if FFMPEG is None:
        pytest.skip("ffmpeg no disponible")
    from sonoteca.core import scanner

    root = tmp_path / "music"
    make_mp3(root / "Vieja" / "a.mp3", title="A", artist="X", album="Disco", track="1/2")
    make_mp3(root / "Vieja" / "b.mp3", title="B", artist="X", album="Disco", track="2/2")
    conn = connect(tmp_path / "t.db")
    scanner.scan(conn, root)
    library_folders.exclude_folder(conn, str((root / "Vieja").resolve()))
    chosen = [root / "Vieja" / "a.mp3"]
    assert scanner.add_files(conn, chosen).added == 0 and dropped.library_ids(conn, chosen) == [0]   # antes: se saltaba en silencio
    assert dropped.reinclude(conn, chosen) == [str((root / "Vieja").resolve())]
    assert scanner.add_files(conn, chosen).added == 1 and dropped.library_ids(conn, chosen)[0] > 0
    scanner.scan(conn, root)                                                     # «Buscar música» de nuevo
    assert dropped.library_ids(conn, chosen)[0] > 0                              # no se pierde…
    assert dropped.library_ids(conn, [root / "Vieja" / "b.mp3"])[0] > 0          # …y el resto de la carpeta vuelve con la búsqueda


def test_the_drop_flow_reincludes_before_adding_and_both_dialogs_say_so():
    controller, main, dialog = _read("ui", "scan_controller.py"), _read("ui", "qml", "Main.qml"), _read("ui", "qml", "DropDialog.qml")
    assert '"reincluded": []' in controller
    drop = controller[controller.index("def addDropped("):]
    assert drop.index("dropped.reinclude(conn") < drop.index("scanner.scan(conn, folder")
    assert drop.index("dropped.reinclude(conn") < drop.index("scanner.add_files(conn, loose")
    assert "info.reincluded" in main and "result.reincluded" in dialog and "Se volvi\\u00f3 a incluir" in dialog
