"""Diagnóstico de SOLO LECTURA: por qué una lista tiene menos pistas en el móvil que en el escritorio.

Uso:  python3 tools/diagnostico_sync.py [ruta/a/library.db]      (por defecto ~/sonoteca-dev/library.db)

Para cada lista cuenta cuántas pistas son audio, cuántas son vídeo (no se sincronizan), cuántas tienen el archivo ausente del disco
(no se pueden descargar: el servidor responde 410) y cuántas aún no tienen una huella vigente. No modifica nada.

«Huella vigente» se decide COMO LO HACE EL SERVIDOR: comparando la huella con el tamaño y la fecha del archivo REAL en el disco
(no con los que la base guardó en el último escaneo). Así los números coinciden con el aviso «el escritorio aún calcula la huella de N
archivos» del móvil. Que la base vaya por detrás del disco se cuenta aparte: no impide sincronizar, pero los títulos y tags que
ve el móvil pueden ir atrasados hasta que se use «Buscar música».
"""
import os
import sqlite3
import sys

AUSENTE, SIN_HUELLA, HUELLA_VIEJA, VIGENTE = "ausente", "sin_huella", "huella_vieja", "vigente"


def estado_huella(ruta, content_hash, hash_size, hash_mtime_ns):
    """Estado de la huella de un archivo de audio, mirando el archivo real en disco (igual que el manifiesto)."""
    try:
        real = os.stat(ruta)
    except OSError:
        return AUSENTE, None
    if content_hash is None:
        return SIN_HUELLA, real
    if (hash_size, hash_mtime_ns) != (real.st_size, real.st_mtime_ns):
        return HUELLA_VIEJA, real   # el archivo cambió después de calcular su huella: el servidor la recalcula
    return VIGENTE, real


def main() -> None:
    db = sys.argv[1] if len(sys.argv) > 1 else os.path.expanduser("~/sonoteca-dev/library.db")
    con = sqlite3.connect(f"file:{db}?mode=ro", uri=True)   # solo lectura
    con.row_factory = sqlite3.Row
    print("Base:", db, "\n")
    archivos = con.execute(
        "SELECT path, content_hash, hash_size, hash_mtime_ns, size, mtime_ns FROM files WHERE kind = 'audio'"
    ).fetchall()
    ausentes, sin_hash, hash_viejo, base_atrasada = [], [], [], []
    for r in archivos:
        estado, real = estado_huella(r["path"], r["content_hash"], r["hash_size"], r["hash_mtime_ns"])
        if estado == AUSENTE:
            ausentes.append(r["path"])
            continue
        if estado == SIN_HUELLA:
            sin_hash.append(r["path"])
        elif estado == HUELLA_VIEJA:
            hash_viejo.append(r["path"])
        if (r["size"], r["mtime_ns"]) != (real.st_size, real.st_mtime_ns):
            base_atrasada.append(r["path"])   # el archivo cambió después del último escaneo del escritorio
    print(f"Archivos de audio de la biblioteca que NO existen en el disco: {len(ausentes)} de {len(archivos)}")
    for ruta in ausentes[:15]:
        print("   FALTA EN DISCO:", ruta)
    print()
    print("Huellas (según el archivo REAL; es lo que cuenta el aviso «calcula la huella de N archivos» del móvil):")
    print(f"   sin huella todavía: {len(sin_hash)}")
    print(f"   con la huella de otra versión del archivo (cambió; el servidor la recalcula): {len(hash_viejo)}")
    print(f"   total pendientes: {len(sin_hash) + len(hash_viejo)}")
    for ruta in (sin_hash + hash_viejo)[:8]:
        print("      ", ruta)
    print()
    print("Base del escritorio por detrás del disco (NO impide sincronizar; títulos y tags pueden ir atrasados; 'Buscar música' lo refresca):")
    print(f"   {len(base_atrasada)} archivos")
    for ruta in base_atrasada[:8]:
        print("      ", ruta)
    print()
    print("Listas (en el escritorio / audio / vídeo / archivo ausente / sin huella vigente):")
    for lista in con.execute("SELECT id, name FROM playlists ORDER BY name"):
        filas = con.execute(
            """SELECT t.title, f.kind, f.path, f.content_hash, f.hash_size, f.hash_mtime_ns
               FROM playlist_tracks pt JOIN tracks t ON t.id = pt.track_id JOIN files f ON f.id = t.file_id
               WHERE pt.playlist_id = ? ORDER BY pt.position""",
            (lista["id"],),
        ).fetchall()
        video = [r for r in filas if r["kind"] != "audio"]
        audio = [r for r in filas if r["kind"] == "audio"]
        estados = [(r, estado_huella(r["path"], r["content_hash"], r["hash_size"], r["hash_mtime_ns"])[0]) for r in audio]
        falta = [r for r, e in estados if e == AUSENTE]
        sin_huella = [r for r, e in estados if e in (SIN_HUELLA, HUELLA_VIEJA)]
        marca = "  <-- difiere" if (video or falta or sin_huella) else ""
        print(f"  {lista['name']}: {len(filas)} / {len(audio)} / {len(video)} / {len(falta)} / {len(sin_huella)}{marca}")
        for r in video[:5]:
            print("       vídeo (no se sincroniza):", r["title"])
        for r in falta[:5]:
            print("       archivo ausente:", r["title"], "->", r["path"])
        for r in sin_huella[:5]:
            print("       sin huella vigente (aún por calcular):", r["title"])


if __name__ == "__main__":
    main()
