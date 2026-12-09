"""Búsqueda de música local desde la interfaz (expuesto a QML como `scanner`).

El escaneo corre en un hilo aparte con su propia conexión a la base; las señales se emiten desde
ese hilo y Qt las entrega en cola al hilo principal, así la ventana nunca se congela.
"""
from __future__ import annotations

import os
import threading
import time
from pathlib import Path

from PySide6.QtCore import Property, QObject, QStandardPaths, QStorageInfo, Signal, Slot

from sonoteca.core import dropped, scanner
from sonoteca.core.db import connect

_EXTERNAL_PREFIXES = ("/Volumes/", "/media/", "/run/media/", "/mnt/")


def _standard(location: QStandardPaths.StandardLocation) -> str:
    found = QStandardPaths.standardLocations(location)
    return found[0] if found else ""


def suggested_folders() -> list[dict]:
    """Carpetas donde suele haber música: Música, Descargas, Escritorio, Documentos, Películas y
    discos externos. Solo las que existen. `checked` marca la que se escaneará por defecto."""
    options = [
        (QStandardPaths.StandardLocation.MusicLocation, "Música", True),
        (QStandardPaths.StandardLocation.DownloadLocation, "Descargas", False),
        (QStandardPaths.StandardLocation.DesktopLocation, "Escritorio", False),
        (QStandardPaths.StandardLocation.DocumentsLocation, "Documentos", False),
        (QStandardPaths.StandardLocation.MoviesLocation, "Películas / videos", False),
    ]
    out: list[dict] = []
    seen: set[str] = set()
    for location, label, checked in options:
        path = _standard(location)
        if path and Path(path).is_dir() and path not in seen:
            seen.add(path)
            out.append({"path": path, "label": label, "checked": checked})
    for volume in QStorageInfo.mountedVolumes():
        root = volume.rootPath()
        if volume.isValid() and volume.isReady() and not volume.isRoot() and root not in seen \
                and (root.startswith(_EXTERNAL_PREFIXES) or (os.name == "nt" and len(root) <= 3)):
            seen.add(root)
            out.append({"path": root, "label": f"Disco: {volume.displayName() or root}", "checked": False})
    return out


class ScanController(QObject):
    busyChanged = Signal()
    progress = Signal(int, str)           # archivos revisados, carpeta que se está recorriendo
    scanFinished = Signal("QVariantMap")  # resumen: added, updated, removed, errors, folders, excluded
    scanError = Signal(str)
    dropProgress = Signal(int, str)         # lo soltado sobre la ventana: archivos revisados, carpeta (señales PROPIAS: ScanDialog no se entera)
    dropFinished = Signal("QVariantMap")    # resumen: added, updated, errors, excluded e ids (pistas, en el orden soltado)
    dropError = Signal(str)

    def __init__(self, db_path: Path | str | None = None, parent: QObject | None = None) -> None:
        super().__init__(parent)
        self._db_arg = db_path
        self._busy = False

    @Property(bool, notify=busyChanged)
    def busy(self) -> bool:
        return self._busy

    @Slot(result="QVariantList")
    def suggestedFolders(self) -> list:
        return suggested_folders()

    @Slot("QVariantList")
    def scan(self, folders: list) -> None:
        """Indexa las carpetas indicadas (solo relee archivos nuevos o modificados)."""
        paths_ = [str(p) for p in folders if str(p)]
        if self._busy:
            self.scanError.emit("Ya hay una búsqueda en curso")
            return
        if not paths_:
            self.scanError.emit("Elige al menos una carpeta")
            return
        self._busy = True
        self.busyChanged.emit()

        def run() -> None:
            totals = {"added": 0, "updated": 0, "removed": 0, "errors": 0, "folders": 0, "excluded": 0}
            seen_before = 0
            try:
                conn = connect(self._db_arg)
                try:
                    for folder in paths_:
                        last = [0.0]

                        def report(count: int, path: Path, base=seen_before, last=last) -> None:
                            now = time.monotonic()
                            if now - last[0] >= 0.1:   # no inundar la interfaz con una señal por archivo
                                last[0] = now
                                self.progress.emit(base + count, str(path.parent))

                        try:
                            result = scanner.scan(conn, folder, progress=report)
                        except NotADirectoryError:
                            self.scanError.emit(f"«{folder}» no es una carpeta")
                            continue
                        if result.root_excluded:   # la carpeta pedida fue quitada de la biblioteca: no se escanea
                            totals["excluded"] += 1
                            continue
                        seen_before += result.total_seen
                        totals["folders"] += 1
                        totals["added"] += result.added
                        totals["updated"] += result.updated
                        totals["removed"] += result.removed
                        totals["errors"] += len(result.errors)
                finally:
                    conn.close()
                self.scanFinished.emit(totals)
            except Exception as exc:  # noqa: BLE001  (se informa a la interfaz en vez de perderse)
                self.scanError.emit(f"Error al buscar música: {exc}")
            finally:
                self._busy = False
                self.busyChanged.emit()

        threading.Thread(target=run, daemon=True).start()

    @Slot("QVariantList", result="QVariantMap")
    def inspectDrop(self, urls: list) -> dict:
        """Qué hay en lo soltado: canciones, carpetas, nombre propuesto para la lista y si está en un dispositivo externo."""
        files = dropped.collect(urls)
        folders = sum(1 for u in urls if dropped.to_path(u).is_dir())
        parents = {f.parent for f in files}
        return {"count": len(files), "folders": folders, "name": dropped.default_list_name(urls),
                "external": any(dropped.is_external(p) for p in parents), "videos": sum(1 for f in files if f.suffix.lower() == ".mp4")}

    @Slot("QVariantList", result="QVariantList")
    def idsForPaths(self, paths: list) -> list[int]:
        """Ids de la biblioteca de esos archivos, en el mismo orden (0 si alguno no está). Tras `addDropped`."""
        conn = connect(self._db_arg)
        try:
            return dropped.library_ids(conn, [dropped.to_path(p) for p in paths])
        finally:
            conn.close()

    @Slot("QVariantList")
    def addDropped(self, urls: list) -> None:
        """Agrega a la biblioteca lo soltado (carpetas con subcarpetas y archivos sueltos). Avisa con dropFinished, que trae los ids
        de las pistas en el orden soltado para que la interfaz cree la lista si se pidió. No usa scanFinished: ScanDialog no debe enterarse."""
        items = [dropped.to_path(u) for u in urls]
        if self._busy:
            self.dropError.emit("Ya hay una búsqueda en curso")
            return
        self._busy = True
        self.busyChanged.emit()

        def run() -> None:
            totals: dict = {"added": 0, "updated": 0, "errors": 0, "excluded": 0, "excluded_files": 0, "reincluded": [], "ids": []}
            try:
                conn = connect(self._db_arg)
                try:
                    seen_before = [0]
                    last = [0.0]

                    def report(count: int, path: Path) -> None:
                        now = time.monotonic()
                        if now - last[0] >= 0.1:
                            last[0] = now
                            self.dropProgress.emit(seen_before[0] + count, str(path.parent))

                    # Soltar es pedir que entre: se anulan las exclusiones («carpeta quitada») que lo cubren, salvo en dispositivos externos
                    totals["reincluded"] = dropped.reinclude(conn, [*(p for p in items if p.is_dir()),
                                                                    *dropped.collect([p for p in items if not p.is_dir()])])
                    for folder in (p for p in items if p.is_dir()):
                        result = scanner.scan(conn, folder, progress=report)
                        if result.root_excluded:
                            totals["excluded"] += 1
                            continue
                        seen_before[0] += result.total_seen
                        totals["added"] += result.added
                        totals["updated"] += result.updated
                        totals["errors"] += len(result.errors)
                    loose = dropped.collect([p for p in items if not p.is_dir()])
                    if loose:
                        totals["excluded_files"] = dropped.excluded_count(conn, loose)    # los que add_files saltará en silencio
                        result = scanner.add_files(conn, loose, progress=report)
                        totals["added"] += result.added
                        totals["updated"] += result.updated
                        totals["errors"] += len(result.errors)
                    for file in dropped.collect(items):
                        row = conn.execute("SELECT t.id FROM files f JOIN tracks t ON t.file_id = f.id WHERE f.path = ?",
                                           (str(Path(file).resolve()),)).fetchone()
                        if row is not None:
                            totals["ids"].append(row[0])
                finally:
                    conn.close()
                self.dropFinished.emit(totals)
            except Exception as exc:  # noqa: BLE001  (se informa a la interfaz en vez de perderse)
                self.dropError.emit(f"Error al agregar la música: {exc}")
            finally:
                self._busy = False
                self.busyChanged.emit()

        threading.Thread(target=run, daemon=True).start()
