"""La ficha del artista para el móvil: biografía con su fuente, y una revisión que avisa de los cambios."""
from __future__ import annotations

import threading

import pytest
from sync_support import add_track
from test_sync_server import Client, _pair

from sonoteca.core.db import connect
from sonoteca.sync.artist_info import artist_info_payload, revision, revisions
from sonoteca.sync.manifest import build_manifest
from sonoteca.sync.server import make_server


def set_bio(conn, track_id, bio, source="wikipedia", url="https://es.wikipedia.org/wiki/X", lang="es"):
    """Escribe la biografía en el ARTISTA DE ÁLBUM de la pista (como hace el escritorio)."""
    with conn:
        conn.execute(
            "UPDATE artists SET bio = ?, bio_source = ?, bio_url = ?, bio_lang = ? WHERE id ="
            " (SELECT al.album_artist_id FROM tracks t JOIN albums al ON al.id = t.album_id WHERE t.id = ?)",
            (bio, source, url, lang, track_id))


@pytest.fixture
def lib(tmp_path):
    conn = connect(tmp_path / "lib.db")
    t1 = add_track(conn, tmp_path / "m", "uno", artist="Juanes")
    t2 = add_track(conn, tmp_path / "m", "dos", artist="Juanes", album="Otro", track_no=2)   # mismo artista de álbum
    t3 = add_track(conn, tmp_path / "m", "tres", artist="Alguien")                           # sin biografía
    yield conn, t1, t2, t3
    conn.close()


def test_the_payload_carries_the_biography_and_its_source(lib):
    conn, t1, _, _ = lib
    set_bio(conn, t1, "  Juan Esteban Aristizábal es un cantautor colombiano.  ")
    info = artist_info_payload(conn, t1)
    assert info["name"] == "Juanes"
    assert info["bio"] == "Juan Esteban Aristizábal es un cantautor colombiano."      # sin espacios de más
    assert (info["bio_source"], info["bio_url"], info["bio_lang"]) == ("wikipedia", "https://es.wikipedia.org/wiki/X", "es")
    assert len(info["rev"]) == 16


def test_no_biography_means_none(lib):
    conn, t1, _, t3 = lib
    assert artist_info_payload(conn, t3) is None
    set_bio(conn, t1, "   ")                         # solo espacios: tampoco hay biografía
    assert artist_info_payload(conn, t1) is None
    assert revisions(conn) == {}


def test_it_is_the_album_artist_that_counts_not_the_track_artist(lib):
    conn, t1, _, t3 = lib
    set_bio(conn, t1, "Biografía de Juanes.")
    other = conn.execute("SELECT id FROM artists WHERE name = 'Alguien'").fetchone()[0]
    with conn:                                        # t3 se acredita a «Alguien» como artista de pista, pero su álbum es de Alguien
        conn.execute("UPDATE tracks SET artist_id = (SELECT id FROM artists WHERE name = 'Juanes') WHERE id = ?", (t3,))
    assert artist_info_payload(conn, t3) is None      # el artista de ÁLBUM de t3 sigue siendo Alguien, que no tiene biografía
    assert conn.execute("SELECT 1 FROM artists WHERE id = ?", (other,)).fetchone()


def test_the_revision_changes_with_the_text_the_source_the_link_and_the_language(lib):
    conn, t1, _, _ = lib
    set_bio(conn, t1, "uno")
    base = artist_info_payload(conn, t1)["rev"]
    assert base == artist_info_payload(conn, t1)["rev"]                                  # estable
    revs = set()
    for kwargs in ({"bio": "dos"}, {"bio": "uno", "source": "otra"}, {"bio": "uno", "url": "https://x"}, {"bio": "uno", "lang": "en"}):
        set_bio(conn, t1, **kwargs)
        revs.add(artist_info_payload(conn, t1)["rev"])
    assert base not in revs and len(revs) == 4


def test_the_revision_function_separates_the_fields():
    assert revision("ab", "c", "", "") != revision("a", "bc", "", "")


def test_the_manifest_announces_the_same_revision_for_every_track_of_the_artist(lib):
    conn, t1, t2, t3 = lib
    set_bio(conn, t1, "Biografía de Juanes.")
    by_title = {t["title"]: t for t in build_manifest(conn)["tracks"]}
    assert by_title["uno"]["artist_rev"] == by_title["dos"]["artist_rev"] == artist_info_payload(conn, t1)["rev"]
    assert by_title["tres"]["artist_rev"] is None
    assert "album_artist_id" not in by_title["uno"] and "track_id" not in by_title["uno"]   # ids internos: no salen del escritorio


def test_the_route_serves_the_artist_info_and_404_without_biography(tmp_path):
    db = tmp_path / "lib.db"
    conn = connect(db)
    t1 = add_track(conn, tmp_path / "m", "uno", artist="Juanes")
    server = make_server(db, host="127.0.0.1", port=0, tls_dir=tmp_path / "tls")
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        client = Client(server, _pair(server))
        uuid = conn.execute("SELECT uuid FROM tracks WHERE id = ?", (t1,)).fetchone()[0]
        assert client.call("GET", f"/v1/tracks/{uuid}/artist-info")[0].status == 404
        set_bio(conn, t1, "Biografía de Juanes.")
        status, data = client.json("GET", f"/v1/tracks/{uuid}/artist-info")
        assert status == 200 and data["name"] == "Juanes" and data["bio"] == "Biografía de Juanes."
        assert data["rev"] == revisions(conn)[conn.execute("SELECT album_artist_id FROM albums LIMIT 1").fetchone()[0]]
        assert client.call("GET", "/v1/tracks/00000000-0000-0000-0000-000000000000/artist-info")[0].status == 404
    finally:
        server.shutdown()
        server.server_close()
        conn.close()
