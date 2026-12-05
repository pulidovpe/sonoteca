"""Cover Art Archive (gratuito, sin clave): portadas de álbumes por su id de MusicBrainz."""
from __future__ import annotations

from sonoteca.core.tag_writer import image_mime

from . import servers
from .http import HttpClient, OnlineError

BASE = servers.DEFAULT_COVERART   # predeterminado; el activo sale de servers.coverart_base()
SIZES = (250, 500, 1200)  # tamaños que ofrece el servicio


def fetch_front(client: HttpClient, release_group_id: str, size: int = 500) -> bytes | None:
    """Portada frontal del grupo de lanzamientos (None si no hay). Sigue la redirección a archive.org."""
    if size not in SIZES:
        raise ValueError(f"Tamaño no disponible: {size}. Usa uno de {SIZES}")
    result = client.get_bytes(f"{servers.coverart_base()}/release-group/{release_group_id}/front-{size}")
    if result is None:
        return None
    data, _content_type = result
    image_mime(data)  # ValueError si el servicio no devolvió una imagen JPG/PNG
    return data


def fetch_best(client: HttpClient, release_group_id: str, sizes=(1200, 500)) -> bytes | None:
    """La imagen más grande disponible entre `sizes`. Si un tamaño FALLA (servicio saturado, tiempo agotado) se prueba el
    siguiente, más ligero. None solo si el último tamaño dice de forma definitiva que no hay portada; si falló, se repite el error."""
    last_error: OnlineError | None = None
    for size in sizes:
        try:
            data = fetch_front(client, release_group_id, size)
        except OnlineError as exc:
            last_error = exc
            continue
        if data:
            return data
        last_error = None            # respuesta definitiva (404) para este tamaño
    if last_error is not None:
        raise last_error
    return None
