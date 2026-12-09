"""Parte D2: agregar a la biblioteca archivos SUELTOS (lo soltado sobre la ventana). Necesita ffmpeg y mutagen, como las pruebas del escáner."""
from conftest import needs_ffmpeg

from sonoteca.core import library_folders, scanner
from sonoteca.core.db import connect

pytestmark = needs_ffmpeg


def test_add_files_indexes_only_the_given_files_and_registers_their_folder(tmp_path, library_dir):
    conn = connect(tmp_path / "t.db")
    mp3s = sorted(library_dir.rglob("*.mp3"))
    chosen = mp3s[:2]
    result = scanner.add_files(conn, chosen)
    assert result.added == 2 and not result.errors
    assert conn.execute("SELECT COUNT(*) FROM tracks").fetchone()[0] == 2                 # el resto NO se agrega
    folders = {r["path"] for r in conn.execute("SELECT path FROM library_folders")}
    assert folders == {str(p.resolve().parent) for p in chosen}
    again = scanner.add_files(conn, chosen)
    assert again.added == 0 and again.unchanged == 2                                       # repetir no duplica


def test_add_files_keeps_the_registry_of_subfolders_and_skips_excluded_files(tmp_path, library_dir):
    conn = connect(tmp_path / "t.db")
    scanner.scan(conn, library_dir)
    registered = {r["path"] for r in conn.execute("SELECT path FROM library_folders")}
    first = sorted(library_dir.rglob("*.mp3"))[0]
    track_id = conn.execute("SELECT t.id FROM tracks t JOIN files f ON f.id = t.file_id WHERE f.path = ?",
                            (str(first.resolve()),)).fetchone()[0]
    library_folders.exclude_files(conn, [track_id])                                         # el usuario la quitó
    assert scanner.add_files(conn, [first]).added == 0                                      # soltarla otra vez no la devuelve
    assert {r["path"] for r in conn.execute("SELECT path FROM library_folders")} >= registered - {str(first.resolve().parent)}
