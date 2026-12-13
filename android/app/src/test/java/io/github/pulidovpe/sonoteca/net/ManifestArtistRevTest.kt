package io.github.pulidovpe.sonoteca.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManifestArtistRevTest {
    private val json = """
{"api": 1, "schema": 10, "generated_at": "2026-12-12T10:00:00.000Z", "pending_hash": 0, "complete": true,
 "tracks": [
  {"uuid": "61993f2e-6ba5-48ee-be6d-f1033091439d", "hash": "aa", "size": 1, "format": "mp3", "title": "Con biografía", "album_artist": "Juanes", "artist_rev": "f73bafb613dd228b"},
  {"uuid": "5e5fb46e-23f0-49e9-8ad3-95c4c6a6b2e5", "hash": "bb", "size": 1, "format": "mp3", "title": "Sin biografía", "album_artist": "Alguien", "artist_rev": null},
  {"uuid": "11111111-2222-3333-4444-555555555555", "hash": "cc", "size": 1, "format": "mp3", "title": "Servidor antiguo", "album_artist": "Otro"}
 ],
 "playlists": [], "deleted_playlists": []}
"""

    @Test
    fun readsTheArtistRevisionAndTreatsItAsOptional() {
        val tracks = parseManifest(json).tracks.associateBy { it.title }
        assertEquals("f73bafb613dd228b", tracks.getValue("Con biografía").artistRev)
        assertNull(tracks.getValue("Sin biografía").artistRev)
        assertNull(tracks.getValue("Servidor antiguo").artistRev) // un servidor anterior no la manda
    }
}
