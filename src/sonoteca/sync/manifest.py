"""Manifiesto de sincronización: lo que el móvil necesita saber de la biblioteca (sin tocar archivos ni internet)."""
from __future__ import annotations

import os
import sqlite3
from datetime import datetime, timezone

from . import API_VERSION
from ..core.db import SCHEMA_VERSION
from .artist_info import revisions as artist_revisions
from .lyrics_payload import revisions as lyrics_revisions

_TRACKS = """
    SELECT t.id AS track_id, aa.id AS album_artist_id, t.uuid, f.content_hash AS raw_hash, f.hash_size AS raw_size, f.hash_mtime_ns AS raw_mtime, f.format, f.path AS path, t.title,
           ar.name AS artist, aa.name AS album_artist, al.title AS album,
           t.track_no, t.disc_no, COALESCE(t.year, al.year) AS year, t.duration, t.genre, t.has_cover,
           COALESCE((SELECT ps.plays FROM play_stats ps WHERE ps.track_id = t.id), 0) AS plays,
           EXISTS (SELECT 1 FROM lyrics l WHERE l.track_id = t.id AND l.instrumental = 0
                   AND (COALESCE(l.synced_lrc, '') <> '' OR COALESCE(l.original_text, '') <> '')) AS has_lyrics
    FROM tracks t
    JOIN files f    ON f.id  = t.file_id
    JOIN artists ar ON ar.id = t.artist_id
    JOIN albums al  ON al.id = t.album_id
    JOIN artists aa ON aa.id = al.album_artist_id
    WHERE f.kind = 'audio'
"""


def now_iso() -> str:
    moment = datetime.now(timezone.utc)
    return moment.strftime("%Y-%m-%dT%H:%M:%S.") + f"{moment.microsecond // 1000:03d}Z"


def build_manifest(conn: sqlite3.Connection) -> dict:
    """TODAS las pistas de audio, listas (con el orden de sus pistas por uuid) y listas borradas.

    Una pista sin huella vigente se anuncia igual, con `hash` y `size` en null (se cuenta en `pending_hash` y la huella se
    calcula en segundo plano): así el móvil ve el catálogo completo y puede borrar con seguridad lo que ya no existe
    (`complete: true`). Antes solo se anunciaban las pistas con huella, y mientras hubiera pendientes el móvil no borraba
    nada: no aparecían las novedades y seguían viéndose artistas y nombres viejos."""
    tracks, pending, missing = [], 0, 0
    revs = lyrics_revisions(conn)
    artist_revs = artist_revisions(conn)
    for row in conn.execute(_TRACKS + " ORDER BY al.id, t.disc_no, t.track_no, t.id"):
        item = dict(row)
        path = item.pop("path")
        # huella corta de la letra y sus traducciones (null si no hay letra): el móvil vuelve a pedirla solo si cambia
        item["lyrics_rev"] = revs.get(item.pop("track_id"))
        # huella de la biografía del artista de álbum (null si no tiene): el móvil vuelve a pedirla solo si cambia
        item["artist_rev"] = artist_revs.get(item.pop("album_artist_id"))
        raw_hash, raw_size, raw_mtime = item.pop("raw_hash"), item.pop("raw_size"), item.pop("raw_mtime")
        item["has_cover"] = bool(item["has_cover"])
        item["has_lyrics"] = bool(item["has_lyrics"])
        # Una pista cuyo archivo ya NO está en el disco del escritorio (borrado, movido, disco externo desconectado) se anuncia
        # como no disponible: sigue en el catálogo del móvil (lo ya descargado no se pierde), pero no se ofrece para descargar
        # (pedirla daría 410) y NO cuenta como «huella pendiente» para siempre.
        try:
            stamp = os.stat(path)
        except OSError:
            stamp = None
        item["available"] = stamp is not None
        if stamp is None:
            item["hash"], item["size"] = None, None
            missing += 1
        elif raw_hash is not None and raw_size == stamp.st_size and raw_mtime == stamp.st_mtime_ns:
            # la huella vale solo si se calculó con el tamaño y la fecha ACTUALES del archivo en el disco (lo que luego se sirve)
            item["hash"], item["size"] = raw_hash, raw_size
        else:
            item["hash"], item["size"] = None, None
            pending += 1
        tracks.append(item)
    video = conn.execute("SELECT COUNT(*) FROM tracks t JOIN files f ON f.id = t.file_id WHERE f.kind <> 'audio'").fetchone()[0]

    playlists = []
    for pl in conn.execute("SELECT id, uuid, name, updated_at FROM playlists ORDER BY name COLLATE NOCASE"):
        uuids = [r["uuid"] for r in conn.execute(
            "SELECT t.uuid FROM playlist_tracks pt JOIN tracks t ON t.id = pt.track_id"
            " JOIN files f ON f.id = t.file_id WHERE pt.playlist_id = ? AND f.kind = 'audio' ORDER BY pt.position",
            (pl["id"],))]
        playlists.append({"uuid": pl["uuid"], "name": pl["name"], "updated_at": pl["updated_at"], "tracks": uuids})
    deleted = [dict(r) for r in conn.execute("SELECT uuid, deleted_at FROM deleted_playlists ORDER BY deleted_at")]
    return {"api": API_VERSION, "schema": SCHEMA_VERSION, "generated_at": now_iso(), "pending_hash": pending, "complete": True,
            "missing_files": missing, "video_tracks": video,
            "tracks": tracks, "playlists": playlists, "deleted_playlists": deleted}
