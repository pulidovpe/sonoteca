"""Migración, partes 3b y 4: confirmar antes de convertir la base, restaurar una copia desde la interfaz y mensajes claros."""
from __future__ import annotations

import os
import sqlite3
from pathlib import Path

import pytest
from sync_support import add_track, downgrade_to_v9

from sonoteca.core import db_restore
from sonoteca.core import migration_notice as mn
from sonoteca.core.db import SCHEMA_VERSION, backup_path, connect

SRC = Path(__file__).resolve().parent.parent / "src" / "sonoteca" / "ui"


def _read(*parts):
    return SRC.joinpath(*parts).read_text(encoding="utf-8")


def _migrated_library(tmp_path):
    path = tmp_path / "library.db"
    conn = connect(path)
    add_track(conn, tmp_path / "m", "antes")
    downgrade_to_v9(conn)
    conn.close()
    connect(path).close()                      # migra y deja library.db.v9.bak
    return path


def _titles(path):
    conn = sqlite3.connect(path)
    try:
        return sorted(r[0] for r in conn.execute("SELECT title FROM tracks"))
    finally:
        conn.close()


# ---------------------------------------------------------------- confirmar antes de convertir (sin Qt)
@pytest.mark.parametrize("version, expected", [(0, False), (1, True), (9, True), (SCHEMA_VERSION, False),
                                               (SCHEMA_VERSION + 1, False), (99, False)])
def test_confirmation_is_only_needed_for_an_older_format(version, expected):
    assert mn.needs_confirmation(version) is expected


def test_describe_pending_says_which_formats_and_where_the_copy_goes(tmp_path):
    path = tmp_path / "library.db"
    info = mn.describe_pending(path, 9)
    assert info["fromVersion"] == 9 and info["toVersion"] == SCHEMA_VERSION
    assert info["backup"] == str(backup_path(path, 9)) and info["backupExists"] is False and info["folderUrl"].startswith("file://")
    backup_path(path, 9).write_bytes(b"copia")
    assert mn.describe_pending(path, 9)["backupExists"] is True


def test_peeking_at_an_old_library_does_not_migrate_it(tmp_path):
    path = _migrated_library(tmp_path)
    old = tmp_path / "vieja" / "library.db"
    old.parent.mkdir()
    old.write_bytes(backup_path(path, 9).read_bytes())          # una base v9 como la deja la versión anterior
    assert mn.peek_version(old) == 9 and mn.needs_confirmation(mn.peek_version(old))
    assert mn.peek_version(old) == 9                            # mirar no cambia nada
    assert not (old.parent / "library.db.v9.bak").exists()      # ni crea copias: eso lo hace migrate() al abrir


def test_the_failure_messages_now_point_to_restore_instead_of_manual_steps(tmp_path):
    path = tmp_path / "library.db"
    connect(path).close()
    conn = sqlite3.connect(path)
    conn.execute("PRAGMA user_version = 99")
    conn.commit()
    conn.close()
    try:
        connect(path)
    except RuntimeError as exc:
        error = exc
    backup = backup_path(path, SCHEMA_VERSION)
    backup.write_bytes(b"copia")
    newer = mn.describe_failure(path, error)
    assert "Restaurar copia anterior" in newer["message"] and "sustituye" not in newer["message"] and "backups" in newer["message"]
    path.write_text("no soy una base")
    try:
        connect(path)
    except sqlite3.DatabaseError as exc:
        damaged = mn.describe_failure(path, exc)
    assert "Restaurar copia anterior" in damaged["message"] and "no se borra" in damaged["message"]
    other = mn.describe_failure(path, ValueError("x"), before=SCHEMA_VERSION)
    assert "Restaurar copia anterior" in other["message"]


# ---------------------------------------------------------------- objetos de Qt sin QML
def test_the_prompt_remembers_the_first_decision_only():
    pytest.importorskip("PySide6.QtCore")
    from sonoteca.ui.migration_prompt import MigrationPrompt

    seen = []
    prompt = MigrationPrompt({"fromVersion": 9, "toVersion": 10, "backup": "x", "backupExists": False, "folderUrl": ""})
    prompt.decided.connect(seen.append)
    assert prompt.info()["fromVersion"] == 9 and prompt.accepted is False
    prompt.accept()
    prompt.decline()                                  # cerrar la ventana después de aceptar no lo deshace
    assert prompt.accepted is True and seen == [True]
    other = MigrationPrompt({})
    other.decline()
    other.accept()
    assert other.accepted is False


def test_portable_controller_lists_backups_and_stages_a_restore(tmp_path):
    pytest.importorskip("PySide6.QtCore")
    from sonoteca.ui.portable_controller import PortableController

    data = tmp_path / "data"
    data.mkdir()
    path = _migrated_library(data)
    old = os.environ.get("SONOTECA_DATA_DIR")
    os.environ["SONOTECA_DATA_DIR"] = str(data)
    try:
        controller = PortableController(path)
        listed = controller.backups()
        assert [b["version"] for b in listed] == [9] and listed[0]["ok"] is True
        assert listed[0]["when"].count("/") == 2 and listed[0]["sizeText"].endswith("KB")
        assert controller.stageRestore(str(tmp_path / "no-existe.v9.bak"))["ok"] is False
        assert not db_restore.has_pending_restore(data)
        assert controller.stageRestore(listed[0]["path"]) == {"ok": True, "error": ""}
        assert db_restore.has_pending_restore(data) and _titles(path) == ["antes"]   # preparar no cambia nada
    finally:
        if old is None:
            os.environ.pop("SONOTECA_DATA_DIR", None)
        else:
            os.environ["SONOTECA_DATA_DIR"] = old


def test_startup_window_can_restore_a_copy_when_the_library_does_not_open(tmp_path):
    pytest.importorskip("PySide6.QtCore")
    from sonoteca.ui.startup_controller import StartupController

    path = _migrated_library(tmp_path)
    path.write_bytes("dañada".encode() * 100)
    controller = StartupController(path)
    bad = controller.restore(str(tmp_path / "library.db.v1.bak"))
    assert bad["ok"] is False and "No existe" in bad["error"]
    done = controller.restore(str(backup_path(path, 9)))
    assert done["ok"] is True and done["version"] == 9 and Path(done["aside"]).is_dir()
    assert _titles(path) == ["antes"]


# ---------------------------------------------------------------- texto de app.py y de los QML
def test_app_asks_before_converting_and_before_opening_anything():
    app = _read("app.py")
    ask = app.index("migration_notice.needs_confirmation(version_before)")
    assert ask < app.index("engine = QQmlApplicationEngine()") < app.index("controller = LibraryController(db_path)")
    assert "and not _confirm_migration(app, real_db, version_before)" in app and "return 0" in app[ask:ask + 400]
    assert "def _confirm_migration(" in app and "SONOTECA_AUTO_MIGRATE" in app and "setQuitOnLastWindowClosed(False)" in app
    assert 'setContextProperty("startupActions", actions)' in app and "restored = None" in app and '"restore": restored' in app


def test_the_confirmation_window_explains_and_lets_the_user_decline():
    qml = _read("qml", "MigrationConfirm.qml")
    for fragment in ("migrationPrompt.info()", "Hay que actualizar tu biblioteca", "migrationPrompt.accept()",
                     "migrationPrompt.decline()", "onClosing: migrationPrompt.decline()", "Restaurar copia anterior",
                     "win.info.backup || \"\"", "(win.info.fromVersion || 0)"):
        assert fragment in qml, fragment
    assert "MigrationConfirm 1.0 MigrationConfirm.qml" in _read("qml", "qmldir")


def test_restore_is_reachable_from_the_menu_the_transfer_window_and_the_error_window():
    main, transfer = _read("qml", "Main.qml"), _read("qml", "LibraryTransfer.qml")
    assert 'text: "Restaurar copia anterior\\u2026"' in main and "AppMenuItem { action: actRestore }" in main
    assert "function restoreBackup() { restorePopup.begin() }" in transfer and "portable.backups()" in transfer
    assert "portable.stageRestore(items[selected].path)" in transfer and "modelData.version || 0" in transfer
    error = _read("qml", "StartupError.qml")
    assert 'startupError.kind !== "locked"' in error and "startupActions.restore(startupError.backup)" in error
    notice = _read("qml", "MigrationNoticeDialog.qml")
    assert "root.info.restore" in notice and "Archivo \\u25b8 Restaurar copia anterior" in notice
    assert "visible: !!root.info.migrated" in notice
