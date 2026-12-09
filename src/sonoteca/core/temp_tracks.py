"""Pistas temporales de «Solo reproducir»: archivos soltados que suenan sin entrar en la biblioteca.

Viven solo en memoria: no hay filas en la base de datos, no cuentan reproducciones y no se restauran al reabrir la app.
Se identifican con ids NEGATIVOS (-1, -2…) para que nunca choquen con los de la biblioteca (siempre positivos) y para que
cualquier parte de la app pueda distinguirlas con `is_temp`. Un id temporal no se reutiliza durante la sesión.

Cada fila tiene las mismas claves que `library.get_track` (id, path, title, artist, album, album_id, artist_id, year, kind,
format, duration), con `album_id` y `artist_id` en 0 (sin enlace a álbum ni a artista).
"""
from __future__ import annotations

import os
from collections.abc import Callable, Iterable
from pathlib import Path

from .models import UNKNOWN_ALBUM, UNKNOWN_ARTIST


def is_temp(track_id: int) -> bool:
    """¿Es el id de una pista temporal (no de la biblioteca)?"""
    return int(track_id) < 0


class TempTracks:
    def __init__(self, read: Callable[[Path], object] | None = None) -> None:
        """`read`: lector de tags (por defecto `tags.read_tags`; se importa al primer uso para no exigir mutagen antes)."""
        self._read = read
        self._rows: dict[int, dict] = {}
        self._ids_by_file: dict[str, int] = {}
        self._next = -1

    def __len__(self) -> int:
        return len(self._rows)

    def _reader(self) -> Callable[[Path], object]:
        if self._read is None:
            from .tags import read_tags
            self._read = read_tags
        return self._read

    @staticmethod
    def _key(path: Path) -> str:
        return os.path.normcase(os.path.abspath(path))

    def add(self, files: Iterable[str | Path]) -> tuple[list[int], int]:
        """Registra los archivos y devuelve (ids en el mismo orden, cuántos no se pudieron leer y se omitieron).
        Un archivo ya registrado conserva su id."""
        ids: list[int] = []
        skipped = 0
        for file in files:
            path = Path(file)
            key = self._key(path)
            known = self._ids_by_file.get(key)
            if known is not None:
                ids.append(known)
                continue
            try:
                meta = self._reader()(path)
            except Exception:       # TagReadError, OSError…: un archivo ilegible no debe impedir reproducir el resto
                skipped += 1
                continue
            track_id = self._next
            self._next -= 1
            self._rows[track_id] = {
                "id": track_id, "path": str(path), "title": meta.title or path.stem,
                "artist": meta.artist or UNKNOWN_ARTIST, "album": meta.album or UNKNOWN_ALBUM,
                "album_id": 0, "artist_id": 0, "year": meta.year, "kind": meta.kind, "format": meta.format,
                "duration": float(meta.duration or 0.0),
            }
            self._ids_by_file[key] = track_id
            ids.append(track_id)
        return ids, skipped

    def get(self, track_id: int) -> dict | None:
        return self._rows.get(int(track_id))

    def keep_only(self, ids: Iterable[int]) -> None:
        """Olvida las pistas temporales que ya no están en la lista (el contador de ids no retrocede)."""
        wanted = {int(i) for i in ids}
        for track_id in [i for i in self._rows if i not in wanted]:
            row = self._rows.pop(track_id)
            self._ids_by_file.pop(self._key(Path(row["path"])), None)
