"""Listas de reproducción personalizadas (guardadas en la base de datos).

Una lista es un nombre (único, sin distinguir mayúsculas) y una secuencia ordenada de pistas; la
misma pista puede aparecer más de una vez. Si una pista desaparece de la biblioteca, sale de las
listas sola (ON DELETE CASCADE).
"""
from __future__ import annotations

import random
import sqlite3

MAX_NAME = 80


def clean_name(name: str) -> str:
    cleaned = " ".join(str(name).split())
    if not cleaned:
        raise ValueError("Escribe un nombre para la lista")
    if len(cleaned) > MAX_NAME:
        raise ValueError(f"El nombre es demasiado largo (máximo {MAX_NAME} caracteres)")
    return cleaned


def _require(conn: sqlite3.Connection, playlist_id: int) -> None:
    if conn.execute("SELECT 1 FROM playlists WHERE id = ?", (playlist_id,)).fetchone() is None:
        raise ValueError("La lista ya no existe")


def create(conn: sqlite3.Connection, name: str) -> int:
    name = clean_name(name)
    try:
        with conn:
            return conn.execute("INSERT INTO playlists (name) VALUES (?)", (name,)).lastrowid
    except sqlite3.IntegrityError:
        raise ValueError(f"Ya existe una lista llamada \u00ab{name}\u00bb") from None


def rename(conn: sqlite3.Connection, playlist_id: int, name: str) -> None:
    name = clean_name(name)
    _require(conn, playlist_id)
    try:
        with conn:
            conn.execute("UPDATE playlists SET name = ? WHERE id = ?", (name, playlist_id))
    except sqlite3.IntegrityError:
        raise ValueError(f"Ya existe una lista llamada \u00ab{name}\u00bb") from None


def delete(conn: sqlite3.Connection, playlist_id: int) -> None:
    with conn:
        conn.execute("DELETE FROM playlists WHERE id = ?", (playlist_id,))


_SUMMARY = """
    SELECT p.id, p.name, COUNT(pt.track_id) AS tracks, COALESCE(SUM(t.duration), 0) AS duration
    FROM playlists p
    LEFT JOIN playlist_tracks pt ON pt.playlist_id = p.id
    LEFT JOIN tracks t ON t.id = pt.track_id
"""


def list_playlists(conn: sqlite3.Connection) -> list[sqlite3.Row]:
    return conn.execute(_SUMMARY + " GROUP BY p.id ORDER BY p.name COLLATE NOCASE").fetchall()


def cover_album_ids(conn: sqlite3.Connection, playlist_id: int, limit: int = 4, seed: int | None = None) -> list[int]:
    """Álbumes distintos de la lista para el collage de su portada. Sin `seed`: los primeros, en el orden en que aparecen.
    Con `seed`: `limit` álbumes elegidos al azar con esa semilla (misma semilla y mismos álbumes = misma portada)."""
    rows = conn.execute(
        "SELECT t.album_id FROM playlist_tracks pt JOIN tracks t ON t.id = pt.track_id"
        " WHERE pt.playlist_id = ? GROUP BY t.album_id ORDER BY MIN(pt.position)", (playlist_id,)).fetchall()
    ids = [r["album_id"] for r in rows]
    if seed is None:
        return ids[:limit]
    return random.Random(seed).sample(ids, min(limit, len(ids)))


def default_cover_seed(playlist_id: int) -> int:
    """Semilla de una lista que aún no se ha «recreado»: parece azar pero no cambia cada vez que se abre la app."""
    return (int(playlist_id) * 2654435761 + 12345) % (2 ** 31) or 1


def get_playlist(conn: sqlite3.Connection, playlist_id: int) -> sqlite3.Row | None:
    return conn.execute(_SUMMARY + " WHERE p.id = ? GROUP BY p.id", (playlist_id,)).fetchone()


def describe_artists(conn: sqlite3.Connection, playlist_id: int, limit: int = 3) -> str:
    """Resumen de los artistas de la lista para su cabecera: «Con A, B y C» o «Con A, B, C y 2 más».

    Se ordenan por cuántas canciones tienen en la lista (a igualdad, por aparición). Vacía si no hay
    canciones."""
    rows = conn.execute(
        "SELECT ar.name AS name FROM playlist_tracks pt JOIN tracks t ON t.id = pt.track_id"
        " JOIN artists ar ON ar.id = t.artist_id WHERE pt.playlist_id = ?"
        " GROUP BY ar.id ORDER BY COUNT(*) DESC, MIN(pt.position)", (playlist_id,)).fetchall()
    names = [r["name"] for r in rows]
    if not names:
        return ""
    if len(names) <= limit:
        shown = names
        tail = ""
    else:
        shown = names[:limit]
        tail = f"{len(names) - limit} m\u00e1s"
    parts = shown + ([tail] if tail else [])
    if len(parts) == 1:
        return f"Con {parts[0]}"
    return "Con " + ", ".join(parts[:-1]) + " y " + parts[-1]


def track_ids(conn: sqlite3.Connection, playlist_id: int) -> list[int]:
    rows = conn.execute("SELECT track_id FROM playlist_tracks WHERE playlist_id = ?"
                        " ORDER BY position", (playlist_id,)).fetchall()
    return [r["track_id"] for r in rows]


def tracks(conn: sqlite3.Connection, playlist_id: int) -> list[sqlite3.Row]:
    """Pistas en orden, con su posición (desde 0) dentro de la lista."""
    return conn.execute(
        """
        SELECT pt.position, t.id, t.title, t.duration, ar.name AS artist, al.title AS album,
               al.id AS album_id, COALESCE(t.year, al.year) AS year
        FROM playlist_tracks pt
        JOIN tracks t   ON t.id  = pt.track_id
        JOIN artists ar ON ar.id = t.artist_id
        JOIN albums al  ON al.id = t.album_id
        WHERE pt.playlist_id = ?
        ORDER BY pt.position
        """,
        (playlist_id,),
    ).fetchall()


def _existing(conn: sqlite3.Connection, ids: list[int]) -> list[int]:
    return [i for i in (int(x) for x in ids)
            if conn.execute("SELECT 1 FROM tracks WHERE id = ?", (i,)).fetchone()]


def _rewrite(conn: sqlite3.Connection, playlist_id: int, ids: list[int]) -> None:
    """Escribe la lista completa con posiciones 0..n-1 (la clave primaria incluye la posición,
    así que reordenar es más simple y seguro reescribiendo)."""
    with conn:
        conn.execute("DELETE FROM playlist_tracks WHERE playlist_id = ?", (playlist_id,))
        conn.executemany("INSERT INTO playlist_tracks (playlist_id, track_id, position)"
                         " VALUES (?, ?, ?)", [(playlist_id, t, i) for i, t in enumerate(ids)])


def already_in(conn: sqlite3.Connection, playlist_id: int, ids: list[int]) -> list[int]:
    """Las pistas de `ids` que ya están en la lista (sin repetir, en el orden pedido)."""
    _require(conn, playlist_id)
    present = set(track_ids(conn, playlist_id))
    seen: set[int] = set()
    out: list[int] = []
    for i in (int(x) for x in ids):
        if i in present and i not in seen:
            seen.add(i)
            out.append(i)
    return out


def member_track_ids(conn: sqlite3.Connection) -> set[int]:
    """Pistas que están en alguna lista guardada (para la columna «En lista»)."""
    return {r[0] for r in conn.execute("SELECT DISTINCT track_id FROM playlist_tracks")}


def lists_with_track(conn: sqlite3.Connection, track_id: int) -> list[str]:
    """Nombres de las listas guardadas que contienen la pista, por orden alfabético."""
    return [r[0] for r in conn.execute(
        "SELECT DISTINCT p.name FROM playlists p JOIN playlist_tracks pt ON pt.playlist_id = p.id"
        " WHERE pt.track_id = ? ORDER BY p.name COLLATE NOCASE", (int(track_id),))]


def add_tracks(conn: sqlite3.Connection, playlist_id: int, ids: list[int], skip_existing: bool = False) -> int:
    """Agrega al final. Devuelve cuántas pistas se agregaron (las que no existen se ignoran).
    Con `skip_existing` no agrega las que ya están en la lista ni repite una pista pedida dos veces."""
    _require(conn, playlist_id)
    valid = _existing(conn, ids)
    current = track_ids(conn, playlist_id)
    if skip_existing:
        present = set(current)
        fresh: list[int] = []
        for i in valid:
            if i not in present:
                present.add(i)
                fresh.append(i)
        valid = fresh
    if valid:
        _rewrite(conn, playlist_id, current + valid)
    return len(valid)


def remove_at(conn: sqlite3.Connection, playlist_id: int, position: int) -> None:
    ids = track_ids(conn, playlist_id)
    if not 0 <= position < len(ids):
        raise IndexError(position)
    del ids[position]
    _rewrite(conn, playlist_id, ids)


def move(conn: sqlite3.Connection, playlist_id: int, src: int, dst: int) -> None:
    ids = track_ids(conn, playlist_id)
    if not (0 <= src < len(ids) and 0 <= dst < len(ids)):
        raise IndexError((src, dst))
    ids.insert(dst, ids.pop(src))
    _rewrite(conn, playlist_id, ids)


def replace_all(conn: sqlite3.Connection, playlist_id: int, ids: list[int]) -> None:
    _require(conn, playlist_id)
    _rewrite(conn, playlist_id, _existing(conn, ids))


def create_from_tracks(conn: sqlite3.Connection, name: str, ids: list[int]) -> int:
    """Crea una lista con esas pistas (p. ej. «Guardar la lista actual como lista…»)."""
    playlist_id = create(conn, name)
    add_tracks(conn, playlist_id, ids)
    return playlist_id
