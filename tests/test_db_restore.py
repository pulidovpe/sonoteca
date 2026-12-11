"""Restaurar una copia previa a una migración (library.db.v<N>.bak): core/db_restore.py y el comando `sonoteca db-restore`."""
from __future__ import annotations

import contextlib
import io
import os
import sqlite3
from pathlib import Path

import pytest
from sync_support import add_track, downgrade_to_v9

from sonoteca import cli
from sonoteca.core import db_restore, portable
from sonoteca.core.db import SCHEMA_VERSION, backup_path, connect


def _migrated_library(tmp_path):
    """Biblioteca real de la 1.0.0 (v9) con una pista, ya migrada a v10 (deja library.db.v9.bak) y con una pista MÁS creada
    después de migrar. Devuelve la ruta de la base."""
    path = tmp_path / "library.db"
    conn = connect(path)
    add_track(conn, tmp_path / "m", "antes")
    downgrade_to_v9(conn)
    conn.close()
    conn = connect(path)                                   # migra y deja la copia
    add_track(conn, tmp_path / "m", "despues")
    conn.close()
    return path


def _titles(path):
    conn = sqlite3.connect(path)
    try:
        return sorted(r[0] for r in conn.execute("SELECT title FROM tracks"))
    finally:
        conn.close()


def _version(path):
    conn = sqlite3.connect(path)
    try:
        return conn.execute("PRAGMA user_version").fetchone()[0]
    finally:
        conn.close()


def test_list_backups_reports_version_and_state(tmp_path):
    path = _migrated_library(tmp_path)
    (tmp_path / "library.db.v3.bak").write_bytes(b"esto no es una base" * 50)
    (tmp_path / "library.db.v9.bak.tmp").write_bytes(b"x")                      # restos de una copia a medias: no cuentan
    listed = db_restore.list_backups(path)
    assert [b["version"] for b in listed] == [9, 3]
    assert listed[0]["ok"] is True and listed[0]["name"] == "library.db.v9.bak" and listed[0]["size"] > 0
    assert listed[1]["ok"] is False and "no se pudo leer" in listed[1]["problem"].lower()
    assert db_restore.list_backups(tmp_path / "otra" / "library.db") == []
    assert not (tmp_path / "library.db.v9.bak-wal").exists()                    # comprobar no deja archivos laterales


@pytest.mark.parametrize("make", ["missing", "garbage", "wrong_name", "version_mismatch"])
def test_check_backup_rejects_what_cannot_be_restored(tmp_path, make):
    path = _migrated_library(tmp_path)
    if make == "missing":
        target = tmp_path / "library.db.v7.bak"
    elif make == "garbage":
        target = tmp_path / "library.db.v7.bak"
        target.write_bytes(b"basura" * 100)
    elif make == "wrong_name":
        target = tmp_path / "copia.db"
        target.write_bytes(path.read_bytes())
    else:                                                                    # una v9 con nombre de v5
        target = tmp_path / "library.db.v5.bak"
        target.write_bytes(backup_path(path, 9).read_bytes())
    with pytest.raises(db_restore.RestoreError):
        db_restore.check_backup(target)


def test_restore_now_brings_back_the_old_library_and_keeps_everything(tmp_path):
    path = _migrated_library(tmp_path)
    assert _version(path) == SCHEMA_VERSION and _titles(path) == ["antes", "despues"]
    bak = backup_path(path, 9)
    report = db_restore.restore_now(path, bak)
    assert _version(path) == 9 and _titles(path) == ["antes"]                  # lo de después de migrar queda fuera…
    aside = Path(report["aside"])
    assert report["version"] == 9 and report["needs_migration"] is True
    assert _version(aside / "library.db") == SCHEMA_VERSION and _titles(aside / "library.db") == ["antes", "despues"]   # …pero apartado
    assert bak.exists()                                                       # la copia se conserva: se puede repetir
    assert not (tmp_path / "library.db.restore.tmp").exists()
    db_restore.restore_now(path, bak)                                         # repetir no falla ni pierde nada
    assert _titles(path) == ["antes"] and len(list((tmp_path / "backups").iterdir())) >= 1


def test_restore_now_moves_the_wal_and_shm_of_the_current_library_aside(tmp_path):
    path = _migrated_library(tmp_path)
    path.write_bytes("dañada".encode() * 200)                                 # base que no abre: SQLite no puede limpiar sus -wal/-shm
    (tmp_path / "library.db-wal").write_bytes(b"resto de la base anterior")
    (tmp_path / "library.db-shm").write_bytes(b"indice")
    report = db_restore.restore_now(path, backup_path(path, 9))
    assert not (tmp_path / "library.db-wal").exists() and not (tmp_path / "library.db-shm").exists()   # un -wal viejo corrompería
    assert {"library.db", "library.db-wal", "library.db-shm"} <= set(report["moved"])
    assert (Path(report["aside"]) / "library.db-wal").read_bytes() == b"resto de la base anterior"    # apartados, no borrados
    reopened = connect(path)                                                  # y la restaurada abre y se vuelve a migrar sola
    try:
        assert reopened.execute("PRAGMA user_version").fetchone()[0] == SCHEMA_VERSION
        assert reopened.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
        assert [r[0] for r in reopened.execute("SELECT title FROM tracks")] == ["antes"]
    finally:
        reopened.close()


def test_restore_now_refuses_a_busy_library_without_touching_anything(tmp_path):
    path = _migrated_library(tmp_path)
    holder = sqlite3.connect(path, timeout=0)
    holder.execute("BEGIN IMMEDIATE")                                         # otra ventana escribiendo
    try:
        with pytest.raises(db_restore.RestoreError, match="en uso"):
            db_restore.restore_now(path, backup_path(path, 9))
    finally:
        holder.rollback()
        holder.close()
    assert _version(path) == SCHEMA_VERSION and _titles(path) == ["antes", "despues"]
    assert not (tmp_path / "backups").exists()


def test_a_damaged_library_can_be_restored(tmp_path):
    path = _migrated_library(tmp_path)
    for suffix in ("-wal", "-shm"):
        (tmp_path / ("library.db" + suffix)).unlink(missing_ok=True)
    path.write_bytes("dañada".encode() * 200)
    db_restore.restore_now(path, backup_path(path, 9))
    assert _titles(path) == ["antes"]


def test_a_failed_restore_leaves_the_current_library_where_it_was(tmp_path):
    path = _migrated_library(tmp_path)
    before = path.read_bytes()
    real_replace = os.replace
    def boom(src, dst):
        raise OSError("disco lleno")
    os.replace = boom
    try:
        with pytest.raises(db_restore.RestoreError, match="no se modific"):
            db_restore.restore_now(path, backup_path(path, 9))
    finally:
        os.replace = real_replace
    assert path.read_bytes() == before and not (tmp_path / "library.db.restore.tmp").exists()
    assert not (tmp_path / "backups").exists()                                 # ni carpeta de apartado a medias


# ---- preparar y aplicar al arrancar ----
def test_staged_restore_is_applied_once_at_startup(tmp_path):
    data = tmp_path / "data"
    data.mkdir()
    path = _migrated_library(data)
    assert db_restore.apply_pending_restore(data) is None                     # nada pendiente
    staged = db_restore.stage_restore(backup_path(path, 9), data)
    assert staged["version"] == 9 and db_restore.has_pending_restore(data)
    assert _titles(path) == ["antes", "despues"]                              # preparar no toca la base
    report = db_restore.apply_pending_restore(data)
    assert report["version"] == 9 and _titles(path) == ["antes"] and not db_restore.has_pending_restore(data)
    assert db_restore.apply_pending_restore(data) is None                     # no se repite


def test_staging_validates_and_can_be_cancelled(tmp_path):
    data = tmp_path / "data"
    data.mkdir()
    path = _migrated_library(data)
    with pytest.raises(db_restore.RestoreError):
        db_restore.stage_restore(data / "library.db.v1.bak", data)
    assert not db_restore.has_pending_restore(data)
    db_restore.stage_restore(backup_path(path, 9), data)
    db_restore.cancel_pending_restore(data)
    assert not db_restore.has_pending_restore(data) and db_restore.apply_pending_restore(data) is None


def test_a_pending_restore_that_cannot_be_applied_reports_the_error_and_does_not_repeat(tmp_path):
    data = tmp_path / "data"
    data.mkdir()
    path = _migrated_library(data)
    db_restore.stage_restore(backup_path(path, 9), data)
    backup_path(path, 9).unlink()                                             # la copia desapareció entre medias
    report = db_restore.apply_pending_restore(data)
    assert "error" in report and not db_restore.has_pending_restore(data) and _titles(path) == ["antes", "despues"]
    (data / db_restore.RESTORE_MARKER).write_text("{no es json", encoding="utf-8")
    assert "error" in db_restore.apply_pending_restore(data) and not db_restore.has_pending_restore(data)


def test_restore_request_cancels_other_pending_operations_and_vice_versa(tmp_path):
    data = tmp_path / "data"
    data.mkdir()
    path = _migrated_library(data)
    portable.stage_reset(True, data)
    (data / "pending_import").mkdir()
    db_restore.stage_restore(backup_path(path, 9), data)
    assert not portable.has_pending_reset(data) and not (data / "pending_import").exists()
    portable.stage_reset(True, data)                                          # pedir «empezar de cero» después anula la restauración
    assert not db_restore.has_pending_restore(data)


# ---- comando de consola ----
def _run(*argv, env_data):
    out, err = io.StringIO(), io.StringIO()
    old = os.environ.get("SONOTECA_DATA_DIR")
    os.environ["SONOTECA_DATA_DIR"] = str(env_data)
    try:
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = cli.main(list(argv))
    finally:
        if old is None:
            os.environ.pop("SONOTECA_DATA_DIR", None)
        else:
            os.environ["SONOTECA_DATA_DIR"] = old
    return code, out.getvalue(), err.getvalue()


def test_cli_lists_the_copies_and_explains_how_to_restore(tmp_path):
    _migrated_library(tmp_path)
    code, out, _ = _run("db-restore", env_data=tmp_path)
    assert code == 0 and "library.db.v9.bak" in out and "--esquema 9" in out and "--yes" in out
    empty = tmp_path / "vacia"
    empty.mkdir()
    code, out, _ = _run("db-restore", env_data=empty)
    assert code == 0 and "No hay copias" in out


def test_cli_needs_confirmation_and_then_restores(tmp_path):
    path = _migrated_library(tmp_path)
    code, out, err = _run("db-restore", "--esquema", "9", env_data=tmp_path)
    assert code == 2 and "--yes" in err and _titles(path) == ["antes", "despues"]          # sin --yes no se hace nada
    code, out, err = _run("db-restore", "--esquema", "9", "--yes", env_data=tmp_path)
    assert code == 0 and _titles(path) == ["antes"] and "backups" in out and "volverá a actualizarla" in out


def test_cli_reports_problems_without_a_traceback(tmp_path):
    _migrated_library(tmp_path)
    code, _, err = _run("db-restore", "--esquema", "4", "--yes", env_data=tmp_path)
    assert code == 1 and "No existe la copia" in err
    code, _, err = _run("db-restore", str(tmp_path / "library.db"), "--yes", env_data=tmp_path)
    assert code == 1 and "no parece una copia" in err
