"""Volver a una copia de seguridad previa a una actualización de la base (`library.db.v<N>.bak`). Sin Qt.

Esas copias las crea `db.migrate()` ANTES de subir el esquema (docs/MIGRACIONES.md). Restaurar NUNCA borra nada: la base
actual (con su -wal/-shm) se aparta en `backups/antes-de-restaurar-<fecha>/` y la copia se conserva, así que se puede
restaurar otra vez. Lo creado después de la copia (listas, reproducciones…) queda en la base apartada, no en la restaurada.

Se aplica con la app CERRADA. Desde la interfaz se prepara con `stage_restore` y se aplica al arrancar, antes de abrir la
base (mismo patrón que importar y «empezar desde cero» en portable.py).
"""
from __future__ import annotations

import json
import os
import re
import shutil
import sqlite3
from datetime import datetime
from pathlib import Path

from . import paths
from .db import SCHEMA_VERSION

RESTORE_MARKER = "pending_restore"
_BAK = re.compile(r"\.v(\d+)\.bak$")


class RestoreError(Exception):
    """Mensaje listo para mostrar al usuario."""


def check_backup(path: Path | str) -> int:
    """Comprueba que `path` es una copia utilizable y devuelve la versión del esquema que contiene. Solo lectura (modo
    `immutable`: no deja archivos -wal/-shm junto a la copia)."""
    p = Path(path)
    match = _BAK.search(p.name)
    if not p.is_file():
        raise RestoreError(f"No existe la copia «{p.name}».")
    if not match:
        raise RestoreError(f"«{p.name}» no parece una copia de Sonoteca (el nombre debe terminar en .v<N>.bak).")
    try:
        conn = sqlite3.connect(f"{p.resolve().as_uri()}?mode=ro&immutable=1", uri=True)
        try:
            verdict = conn.execute("PRAGMA integrity_check").fetchone()[0]
            version = int(conn.execute("PRAGMA user_version").fetchone()[0])
        finally:
            conn.close()
    except sqlite3.Error as exc:
        raise RestoreError(f"No se pudo leer la copia «{p.name}»: {exc}") from exc
    if verdict != "ok":
        raise RestoreError(f"La copia «{p.name}» está dañada; no se restauró nada.")
    if version != int(match.group(1)):
        raise RestoreError(f"La copia «{p.name}» contiene el formato v{version}, no el v{match.group(1)} que dice su nombre; "
                           "no se restauró nada.")
    return version


def list_backups(db_path: Path | str) -> list[dict]:
    """Copias `library.db.v<N>.bak` junto a la base: la más nueva (mayor versión) primero. `ok` dice si se puede restaurar."""
    db = Path(db_path)
    found = []
    for item in db.parent.glob(db.name + ".v*.bak"):
        match = _BAK.search(item.name)
        if not match or not item.is_file():
            continue
        try:
            check_backup(item)
            ok, problem = True, ""
        except RestoreError as exc:
            ok, problem = False, str(exc)
        stat = item.stat()
        found.append({"path": str(item), "name": item.name, "version": int(match.group(1)), "size": stat.st_size,
                      "mtime": stat.st_mtime, "ok": ok, "problem": problem})
    return sorted(found, key=lambda b: (b["version"], b["mtime"]), reverse=True)


def _ensure_not_in_use(db_path: Path) -> None:
    """Mejor esfuerzo: si otra ventana de Sonoteca tiene la base ocupada, no se toca nada. (Una base dañada SÍ se puede restaurar.)"""
    if not db_path.exists():
        return
    try:
        conn = sqlite3.connect(db_path, timeout=0)
        try:
            conn.execute("BEGIN IMMEDIATE")
            conn.execute("ROLLBACK")
        finally:
            conn.close()
    except sqlite3.OperationalError as exc:
        if "locked" in str(exc).lower() or "busy" in str(exc).lower():
            raise RestoreError("La biblioteca está en uso: cierra Sonoteca (y cualquier otro programa que la use) y vuelve a "
                               "intentarlo.") from exc
    except sqlite3.DatabaseError:
        pass


def restore_now(db_path: Path | str, backup: Path | str, aside_root: Path | None = None) -> dict:
    """Sustituye la base por la copia. Con la app cerrada. Devuelve version, backup, aside (dónde quedó la base anterior),
    moved (archivos apartados) y needs_migration (esta versión de Sonoteca volverá a actualizarla al abrirla)."""
    db_path, backup = Path(db_path), Path(backup)
    version = check_backup(backup)
    backups_root = aside_root or db_path.parent / "backups"
    created_root = not backups_root.exists()
    aside = backups_root / f"antes-de-restaurar-{datetime.now():%Y%m%d-%H%M%S}"
    staged = db_path.with_name(db_path.name + ".restore.tmp")
    moved: list[tuple[Path, Path]] = []

    def discard() -> None:                               # nada se tocó o se deshizo: no se deja ni la carpeta de apartado
        shutil.rmtree(aside, ignore_errors=True)
        if created_root:
            try:
                backups_root.rmdir()
            except OSError:
                pass
        try:
            staged.unlink(missing_ok=True)
        except OSError:
            pass

    try:
        aside.mkdir(parents=True, exist_ok=True)
        for suffix in ("-wal", "-shm"):                  # instantánea ANTES de comprobar si está en uso: comprobarlo abre la
            current = Path(str(db_path) + suffix)        # base y SQLite puede limpiar (borrar) estos archivos al cerrarla
            if current.exists():
                shutil.copy2(current, aside / current.name)
        _ensure_not_in_use(db_path)
        shutil.copy2(backup, staged)                     # primero la copia: si falla, todavía no se movió nada
        for suffix in ("", "-wal", "-shm"):
            current = Path(str(db_path) + suffix)
            if current.exists():
                target = aside / current.name
                if suffix:
                    target.unlink(missing_ok=True)       # el original sustituye a su instantánea
                shutil.move(str(current), str(target))
                moved.append((current, target))
        os.replace(staged, db_path)
    except RestoreError:
        discard()
        raise
    except (OSError, shutil.Error) as exc:
        for original, target in reversed(moved):         # deshacer: la base actual vuelve a su sitio
            try:
                shutil.move(str(target), str(original))
            except OSError:
                pass
        discard()
        raise RestoreError(f"No se pudo restaurar la copia: {exc}. La biblioteca actual no se modificó.") from exc
    return {"version": version, "backup": str(backup), "aside": str(aside),
            "moved": sorted(item.name for item in aside.iterdir()), "needs_migration": version < SCHEMA_VERSION}


# ---- preparar para el próximo arranque (desde la interfaz) ----
def stage_restore(backup: Path | str, data: Path | None = None) -> dict:
    """Valida la copia y deja el marcador; se aplica al volver a abrir la app, antes de abrir la base."""
    data = data or paths.data_dir()
    version = check_backup(backup)
    data.mkdir(parents=True, exist_ok=True)
    shutil.rmtree(data / "pending_import", ignore_errors=True)       # esta petición manda sobre importar / empezar de cero
    (data / "pending_reset").unlink(missing_ok=True)
    (data / RESTORE_MARKER).write_text(json.dumps({"backup": str(Path(backup).resolve())}), encoding="utf-8")
    return {"version": version, "backup": str(backup)}


def has_pending_restore(data: Path | None = None) -> bool:
    return ((data or paths.data_dir()) / RESTORE_MARKER).exists()


def cancel_pending_restore(data: Path | None = None) -> None:
    ((data or paths.data_dir()) / RESTORE_MARKER).unlink(missing_ok=True)


def apply_pending_restore(data: Path | None = None) -> dict | None:
    """Aplica una restauración preparada. Llamar al arrancar, ANTES de abrir la base. None si no había nada; si no se pudo,
    devuelve {"error": mensaje} (el arranque sigue con la base actual, sin tocar)."""
    data = data or paths.data_dir()
    marker = data / RESTORE_MARKER
    if not marker.exists():
        return None
    try:
        backup = Path(json.loads(marker.read_text(encoding="utf-8"))["backup"])
    except (OSError, ValueError, KeyError, TypeError):
        marker.unlink(missing_ok=True)
        return {"error": "No se pudo leer la petición de restaurar la copia."}
    marker.unlink(missing_ok=True)       # se quita ANTES de intentar: si algo falla no se repite en cada arranque
    try:
        return restore_now(data / "library.db", backup)
    except RestoreError as exc:
        return {"error": str(exc)}
