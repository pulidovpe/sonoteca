"""Ventana previa a convertir la base de datos a un formato nuevo: pide permiso (expuesto a QML como `migrationPrompt`)."""
from __future__ import annotations

from PySide6.QtCore import QObject, Signal, Slot


class MigrationPrompt(QObject):
    """El usuario decide si Sonoteca puede convertir su biblioteca (antes de abrirla). Ver app._confirm_migration."""
    decided = Signal(bool)

    def __init__(self, info: dict, parent: QObject | None = None) -> None:
        super().__init__(parent)
        self._info = dict(info)
        self._decided = False
        self._accepted = False

    @property
    def accepted(self) -> bool:
        return self._accepted

    @Slot(result="QVariantMap")
    def info(self) -> dict:
        """{fromVersion, toVersion, backup, backupExists, folderUrl}"""
        return dict(self._info)

    @Slot()
    def accept(self) -> None:
        self._finish(True)

    @Slot()
    def decline(self) -> None:
        self._finish(False)

    def _finish(self, value: bool) -> None:
        if self._decided:           # cerrar la ventana después de elegir no cambia la decisión
            return
        self._decided = True
        self._accepted = value
        self.decided.emit(value)
