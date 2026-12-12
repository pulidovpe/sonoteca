"""La ficha de un artista para el móvil: su biografía, con la fuente y el idioma.

Se identifica por el ARTISTA DE ÁLBUM de una pista (el mismo con el que el móvil agrupa la pestaña Artistas y con el que ya
resuelve su foto en `/v1/tracks/{uuid}/artist`), así que el móvil la pide con el uuid de una pista de ese artista. Solo manda lo
que la app de escritorio ya tiene guardado: si la biografía no se ha descargado en el escritorio, no hay ficha (404).

`rev` es una huella corta del texto, la fuente, el enlace y el idioma: el manifiesto la anuncia por pista (`artist_rev`) y el móvil
solo vuelve a pedir la ficha cuando cambia. Sin red y sin Qt.
"""
from __future__ import annotations

import hashlib
import sqlite3


def revision(bio: str, source: str, url: str, lang: str) -> str:
    """Huella corta (16 hex) de la ficha: cambia si cambia el texto, la fuente, el enlace o el idioma."""
    digest = hashlib.sha1()
    for part in (bio, source, url, lang):
        digest.update(part.encode("utf-8", "surrogatepass"))
        digest.update(b"\0")
    return digest.hexdigest()[:16]


def _fields(row: sqlite3.Row) -> tuple[str, str, str, str]:
    return ((row["bio"] or "").strip(), (row["bio_source"] or "").strip(), (row["bio_url"] or "").strip(),
            (row["bio_lang"] or "").strip())


def artist_info_payload(conn: sqlite3.Connection, track_id: int) -> dict | None:
    """El JSON de `GET /v1/tracks/{uuid}/artist-info`, o `None` si el artista de álbum de la pista no tiene biografía."""
    row = conn.execute(
        "SELECT aa.name, aa.bio, aa.bio_source, aa.bio_url, aa.bio_lang FROM tracks t"
        " JOIN albums al ON al.id = t.album_id JOIN artists aa ON aa.id = al.album_artist_id WHERE t.id = ?",
        (track_id,)).fetchone()
    if row is None:
        return None
    bio, source, url, lang = _fields(row)
    if not bio:
        return None
    return {"name": row["name"], "bio": bio, "bio_source": source, "bio_url": url, "bio_lang": lang,
            "rev": revision(bio, source, url, lang)}


def revisions(conn: sqlite3.Connection) -> dict[int, str]:
    """`artists.id` -> revisión, de todos los artistas con biografía, en una sola consulta (para el manifiesto)."""
    found = conn.execute("SELECT id, bio, bio_source, bio_url, bio_lang FROM artists WHERE COALESCE(TRIM(bio), '') <> ''")
    return {row["id"]: revision(*_fields(row)) for row in found}
