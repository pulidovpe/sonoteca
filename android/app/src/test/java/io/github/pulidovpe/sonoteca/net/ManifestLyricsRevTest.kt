package io.github.pulidovpe.sonoteca.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManifestLyricsRevTest {
    private val json = """
{"api": 1, "schema": 10, "generated_at": "2026-12-06T10:00:00.000Z", "pending_hash": 0, "complete": true,
 "tracks": [
  {"uuid": "61993f2e-6ba5-48ee-be6d-f1033091439d", "hash": "aa", "size": 1, "format": "mp3", "title": "Con letra", "has_lyrics": true, "lyrics_rev": "f73bafb613dd228b"},
  {"uuid": "5e5fb46e-23f0-49e9-8ad3-95c4c6a6b2e5", "hash": "bb", "size": 1, "format": "mp3", "title": "Sin letra", "has_lyrics": false, "lyrics_rev": null},
  {"uuid": "11111111-2222-3333-4444-555555555555", "hash": "cc", "size": 1, "format": "mp3", "title": "Servidor antiguo", "has_lyrics": true}
 ],
 "playlists": [], "deleted_playlists": []}
"""

    @Test
    fun readsTheLyricsRevisionAndTreatsItAsOptional() {
        val tracks = parseManifest(json).tracks.associateBy { it.title }
        assertEquals("f73bafb613dd228b", tracks.getValue("Con letra").lyricsRev)
        assertNull(tracks.getValue("Sin letra").lyricsRev)
        assertNull(tracks.getValue("Servidor antiguo").lyricsRev) // un servidor anterior a 1.0.30 no la manda
    }
}
