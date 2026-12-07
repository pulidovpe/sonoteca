package io.github.pulidovpe.sonoteca.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Respuestas generadas por el servidor real (sync/lyrics_payload.py): si el formato cambia, esta prueba lo detecta. */
class LyricsParserTest {
    private val synced = """{"synced_lrc": "[ar:X]\n[00:01.00]hola\n[00:02.50]adiós\n[00:04.00]fin", "original_text": "", "language": "es", "synced": true, "lines": [{"t": 1000, "text": "hola"}, {"t": 2500, "text": "adiós"}, {"t": 4000, "text": "fin"}], "translations": [{"lang": "EN", "provider": "DeepL", "lines": ["hello", "bye", "end"]}], "rev": "f73bafb613dd228b"}"""
    private val plain = """{"synced_lrc": "", "original_text": "uno\ndos", "language": "", "synced": false, "lines": [{"t": -1, "text": "uno"}, {"t": -1, "text": "dos"}], "translations": [], "rev": "65177b8d833d50c6"}"""

    @Test
    fun readsSyncedLyricsWithTheirTranslation() {
        val lyrics = LyricsParser.parse(synced)!!
        assertTrue(lyrics.synced)
        assertEquals("es", lyrics.language)
        assertEquals("f73bafb613dd228b", lyrics.rev)
        assertEquals(listOf(LyricLine(1000, "hola"), LyricLine(2500, "adiós"), LyricLine(4000, "fin")), lyrics.lines)
        assertEquals(listOf(LyricTranslation("EN", "DeepL", listOf("hello", "bye", "end"))), lyrics.translations)
    }

    @Test
    fun readsPlainLyricsWithoutTimes() {
        val lyrics = LyricsParser.parse(plain)!!
        assertFalse(lyrics.synced)
        assertEquals(listOf(LyricLine(-1, "uno"), LyricLine(-1, "dos")), lyrics.lines)
        assertEquals(emptyList<LyricTranslation>(), lyrics.translations)
    }

    @Test
    fun returnsNullForAnOldServerOrGarbage() {
        assertNull(LyricsParser.parse("""{"synced_lrc": "[00:01.00]hola", "original_text": "", "language": "es"}"""))
        assertNull(LyricsParser.parse("esto no es json"))
        assertNull(LyricsParser.parse(""))
    }

    @Test
    fun dropsATranslationThatDoesNotMatchLineByLine() {
        val bad = """{"synced": false, "language": "", "rev": "abc", "lines": [{"t": -1, "text": "a"}, {"t": -1, "text": "b"}],
            "translations": [{"lang": "ES", "provider": "x", "lines": ["solo una"]}, {"lang": "FR", "provider": "y", "lines": ["a", "b"]}]}"""
        val lyrics = LyricsParser.parse(bad)
        assertNotNull(lyrics)
        assertEquals(listOf("FR"), lyrics!!.translations.map { it.lang })
    }

    @Test
    fun toleratesMissingOptionalFields() {
        val minimal = """{"rev": "abc", "lines": [{"t": 500, "text": null}]}"""
        val lyrics = LyricsParser.parse(minimal)!!
        assertFalse(lyrics.synced)
        assertEquals("", lyrics.language)
        assertEquals(listOf(LyricLine(500, "")), lyrics.lines)
        assertEquals(emptyList<LyricTranslation>(), lyrics.translations)
    }
}
