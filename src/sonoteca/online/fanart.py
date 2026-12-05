"""fanart.tv — RESPALDO OPCIONAL de portadas (solo si el usuario pone su clave en Ajustes ▸ Internet).

Busca por el MISMO identificador de grupo de lanzamientos de MusicBrainz que usa Cover Art Archive (no hay que adivinar
coincidencias por nombre) y vive en otra infraestructura que archive.org. Necesita una clave: `api_key` (clave de proyecto)
y, opcional, `client_key` (clave personal, para ver antes las imágenes nuevas). Revisa las condiciones de fanart.tv antes de usarlo.
"""
from __future__ import annotations

from sonoteca.core.tag_writer import image_mime

from .http import HttpClient

BASE = "https://webservice.fanart.tv/v3/music/albums"
MAX_TRIES = 3   # como mucho se prueban las 3 portadas con más votos


def enabled(settings) -> bool:
    """El respaldo solo se usa si hay clave (el usuario lo activa a propósito)."""
    return bool(str(getattr(settings, "fanart_key", "") or "").strip())


def _params(settings) -> dict:
    params = {"api_key": str(settings.fanart_key).strip()}
    client_key = str(getattr(settings, "fanart_client_key", "") or "").strip()
    if client_key:
        params["client_key"] = client_key
    return params


def cover_urls(client: HttpClient, release_group_id: str) -> list[str]:
    """Direcciones de las portadas del álbum, las de más votos primero ([] si no hay)."""
    data = client.get_json(f"{BASE}/{release_group_id}", params=_params(client.settings))
    albums = data.get("albums") if isinstance(data, dict) else None
    if not isinstance(albums, dict):
        return []
    entry = albums.get(release_group_id)
    if entry is None and len(albums) == 1:
        entry = next(iter(albums.values()))
    if not isinstance(entry, dict):
        return []
    covers = [c for c in entry.get("albumcover", []) if isinstance(c, dict) and c.get("url")]

    def likes(cover: dict) -> int:
        try:
            return int(cover.get("likes") or 0)
        except (TypeError, ValueError):
            return 0

    return [str(c["url"]) for c in sorted(covers, key=likes, reverse=True)]


def fetch_front(client: HttpClient, release_group_id: str) -> bytes | None:
    """La portada con más votos que sea una imagen JPG/PNG válida (None si no hay)."""
    for url in cover_urls(client, release_group_id)[:MAX_TRIES]:
        result = client.get_bytes(url)
        if result is None:
            continue
        data, _content_type = result
        try:
            image_mime(data)
        except ValueError:
            continue
        return data
    return None
