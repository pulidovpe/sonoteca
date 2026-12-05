"""Portadas de álbumes: Cover Art Archive y, si no responde o no la tiene, el respaldo opcional (fanart.tv).

Reglas (para que la interfaz no confunda «no existe» con «no se pudo descargar»):
- Devuelve la imagen si alguna fuente la tiene.
- Devuelve None solo si la fuente principal dijo de forma definitiva que no hay portada.
- Si la principal FALLÓ (saturada, tiempo agotado, imagen inválida) y el respaldo tampoco la dio, se repite el error de la principal.
- Un fallo del respaldo nunca oculta el veredicto de la principal.
- OfflineError siempre se propaga.
"""
from __future__ import annotations

from . import coverart, fanart
from .http import HttpClient, OnlineError


def _with_fallback(client: HttpClient, release_group_id: str, primary, fallback_enabled: bool) -> bytes | None:
    primary_error: Exception | None = None
    try:
        data = primary()
        if data:
            return data
    except (OnlineError, ValueError) as exc:
        primary_error = exc
    if fallback_enabled:
        try:
            data = fanart.fetch_front(client, release_group_id)
            if data:
                return data
        except (OnlineError, ValueError):
            pass
    if isinstance(primary_error, ValueError):       # el servicio devolvió algo que no es una imagen
        raise OnlineError("El servicio de portadas devolvió una imagen no válida") from primary_error
    if primary_error is not None:
        raise primary_error
    return None


def fetch_cover(client: HttpClient, release_group_id: str) -> bytes | None:
    """La portada más grande disponible (para guardarla)."""
    return _with_fallback(client, release_group_id, lambda: coverart.fetch_best(client, release_group_id),
                          fanart.enabled(getattr(client, "settings", None)))


def fetch_thumbnail(client: HttpClient, release_group_id: str, size: int = 250) -> bytes | None:
    """Miniatura para elegir entre candidatos (el respaldo da la imagen entera: Qt la reduce al mostrarla)."""
    return _with_fallback(client, release_group_id, lambda: coverart.fetch_front(client, release_group_id, size),
                          fanart.enabled(getattr(client, "settings", None)))
