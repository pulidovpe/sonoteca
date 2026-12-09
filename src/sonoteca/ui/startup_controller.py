"""Acciones de la ventana de error de arranque (expuesto a QML como `startupActions`): restaurar una copia de seguridad."""
from __future__ import annotations

from pathlib import Path

from PySide6.QtCore import QObject, Slot

from sonoteca.core import db_restore


class StartupController(QObject):
    def __init__(self, db_path: Path | str, parent: QObject | None = None) -> None:
        super().__init__(parent)
        self._db_path = Path(db_path)

    @Slot(str, result="QVariantMap")
    def restore(self, backup_path: str) -> dict:
        """Sustituye la base (que no abre) por la copia. Aquí no hay nada abierto, así que se aplica en el acto; la base
        anterior no se borra: queda en `aside`."""
        try:
            report = db_restore.restore_now(self._db_path, backup_path)
        except db_restore.RestoreError as exc:
            return {"ok": False, "error": str(exc), "aside": "", "version": 0}
        return {"ok": True, "error": "", "aside": report["aside"], "version": report["version"]}
