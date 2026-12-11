"""D4: cuando add_files salta archivos (carpeta quitada de la biblioteca), la interfaz explica el motivo."""
from pathlib import Path

from sonoteca.core import dropped
from sonoteca.core.db import connect

SRC = Path(__file__).resolve().parent.parent / "src" / "sonoteca"


def _read(*parts):
    return SRC.joinpath(*parts).read_text(encoding="utf-8")


def test_excluded_count_follows_the_same_rules_as_add_files(tmp_path):
    (tmp_path / "quitada").mkdir()
    (tmp_path / "buena").mkdir()
    inside, loose_excluded, fine = tmp_path / "quitada" / "a.mp3", tmp_path / "buena" / "b.mp3", tmp_path / "buena" / "c.mp3"
    for file in (inside, loose_excluded, fine):
        file.write_bytes(b"x")
    conn = connect(tmp_path / "t.db")
    assert dropped.excluded_count(conn, [inside, loose_excluded, fine]) == 0
    with conn:
        conn.execute("INSERT INTO excluded_paths (path, kind) VALUES (?, 'folder')", (str((tmp_path / "quitada").resolve()),))
        conn.execute("INSERT INTO excluded_paths (path, kind) VALUES (?, 'file')", (str(loose_excluded.resolve()),))
    assert dropped.excluded_count(conn, [inside, loose_excluded, str(fine)]) == 2
    assert dropped.excluded_count(conn, []) == 0


def test_the_drop_result_and_the_save_flow_report_why_files_were_not_added():
    controller, main = _read("ui", "scan_controller.py"), _read("ui", "qml", "Main.qml")
    assert '"excluded_files": 0' in controller and "dropped.excluded_count(conn, loose)" in controller
    assert "function finishSavingQueue(result)" in main and "win.finishSavingQueue(result)" in main
    assert "info.excluded_files > 0" in main and "quitaste de la biblioteca" in main
