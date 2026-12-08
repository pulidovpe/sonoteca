package io.github.pulidovpe.sonoteca.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsLookupTest {
    private val lines = listOf(LyricLine(1000, "a"), LyricLine(2500, "b"), LyricLine(2500, "b2"), LyricLine(4000, "c"))

    @Test
    fun findsTheLastLineWhoseStartHasPassed() {
        assertEquals(-1, LyricsLookup.currentIndex(lines, 0))      // aún no empezó la primera
        assertEquals(-1, LyricsLookup.currentIndex(lines, 999))
        assertEquals(0, LyricsLookup.currentIndex(lines, 1000))    // justo al empezar
        assertEquals(0, LyricsLookup.currentIndex(lines, 2499))
        assertEquals(2, LyricsLookup.currentIndex(lines, 2500))    // dos líneas con el mismo tiempo: la última
        assertEquals(2, LyricsLookup.currentIndex(lines, 3999))
        assertEquals(3, LyricsLookup.currentIndex(lines, 4000))
        assertEquals(3, LyricsLookup.currentIndex(lines, 999_999)) // pasada la última, se queda en ella
    }

    @Test
    fun anUnsyncedOrEmptyLyricHasNoCurrentLine() {
        assertEquals(-1, LyricsLookup.currentIndex(emptyList(), 5000))
        assertEquals(-1, LyricsLookup.currentIndex(listOf(LyricLine(-1, "x"), LyricLine(-1, "y")), 5000))
    }

    @Test
    fun aSingleLineWorks() {
        assertEquals(-1, LyricsLookup.currentIndex(listOf(LyricLine(500, "x")), 100))
        assertEquals(0, LyricsLookup.currentIndex(listOf(LyricLine(500, "x")), 500))
    }

    @Test
    fun picksTheChosenTranslationOrTheFirstOrNone() {
        val es = LyricTranslation("ES", "DeepL", listOf("x"))
        val fr = LyricTranslation("FR", "Google", listOf("y"))
        assertEquals(fr, LyricsLookup.pickTranslation(listOf(es, fr), true, "FR"))
        assertEquals(es, LyricsLookup.pickTranslation(listOf(es, fr), true, "DE"))   // el idioma elegido ya no está: la primera
        assertEquals(es, LyricsLookup.pickTranslation(listOf(es, fr), true, ""))
        assertNull(LyricsLookup.pickTranslation(listOf(es, fr), false, "FR"))        // desactivada
        assertNull(LyricsLookup.pickTranslation(emptyList(), true, "ES"))
    }
}
