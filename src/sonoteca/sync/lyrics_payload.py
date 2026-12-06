"""La letra de una pista para el móvil.

El móvil NO vuelve a leer el LRC: el servidor manda las líneas ya armadas, exactamente como las arma el escritorio
(`core.lyrics.build_lines`), y las traducciones alineadas línea por línea con ellas. Así el móvil nunca desalinea una
traducción por interpretar el LRC distinto. Una traducción que no tiene el mismo número de líneas que la letra se omite
(igual que hace el escritorio con las desalineadas).

`rev` es una huella corta de la letra y de todas sus traducciones: el manifiesto la anuncia (`lyrics_rev`) y el móvil
vuelve a pedir la letra solo cuando cambia (p. ej. se tradujo después de haberla bajado). Sin red y sin Qt.
"""
from __future__ import annotations

import hashlib
import sqlite3

from ..core import lyrics as core_lyrics

# Misma condición que `has_lyrics` del manifiesto: con texto y no instrumental.
_HAS_TEXT = "l.instrumental = 0 AND (COALESCE(l.synced_lrc, '') <> '' OR COALESCE(l.original_text, '') <> '')"


def revision(synced: str | None, original: str | None, translations: list[tuple[str, str]]) -> str:
    """Huella corta (16 hex) de la letra y de sus traducciones (`(idioma, texto)`): cambia si cambia cualquiera."""
    digest = hashlib.sha1()
    for part in (synced or "", original or ""):
        digest.update(part.encode("utf-8", "surrogatepass"))
        digest.update(b"\0")
    for lang, text in sorted(translations):
        digest.update(f"{lang}\0{text}\0".encode("utf-8", "surrogatepass"))
    return digest.hexdigest()[:16]


def lyrics_payload(conn: sqlite3.Connection, track_id: int) -> dict | None:
    """El JSON de `GET /v1/tracks/{uuid}/lyrics`, o `None` si la pista no tiene letra (o es instrumental)."""
    row = conn.execute(
        f"SELECT l.synced_lrc, l.original_text, l.language FROM lyrics l WHERE l.track_id = ? AND {_HAS_TEXT}",
        (track_id,)).fetchone()
    if row is None:
        return None
    lines = core_lyrics.build_lines(row["synced_lrc"], row["original_text"])
    stored = conn.execute("SELECT target_lang, text, provider FROM translations WHERE track_id = ? ORDER BY target_lang",
                          (track_id,)).fetchall()
    translations = []
    for tr in stored:
        translated = tr["text"].split("\n")
        if len(translated) == len(lines):
            translations.append({"lang": tr["target_lang"], "provider": tr["provider"] or "", "lines": translated})
    return {
        # campos originales (se conservan por compatibilidad)
        "synced_lrc": row["synced_lrc"] or "", "original_text": row["original_text"] or "", "language": row["language"] or "",
        # lo que usa el móvil
        "synced": bool(lines) and lines[0].time_ms is not None,
        "lines": [{"t": -1 if line.time_ms is None else line.time_ms, "text": line.text} for line in lines],
        "translations": translations,
        "rev": revision(row["synced_lrc"], row["original_text"], [(tr["target_lang"], tr["text"]) for tr in stored]),
    }


def revisions(conn: sqlite3.Connection) -> dict[int, str]:
    """`track_id` -> revisión, de todas las pistas con letra, en dos consultas (para el manifiesto)."""
    translations: dict[int, list[tuple[str, str]]] = {}
    for tr in conn.execute("SELECT track_id, target_lang, text FROM translations"):
        translations.setdefault(tr["track_id"], []).append((tr["target_lang"], tr["text"]))
    found = conn.execute(f"SELECT l.track_id, l.synced_lrc, l.original_text FROM lyrics l WHERE {_HAS_TEXT}")
    return {row["track_id"]: revision(row["synced_lrc"], row["original_text"], translations.get(row["track_id"], []))
            for row in found}
