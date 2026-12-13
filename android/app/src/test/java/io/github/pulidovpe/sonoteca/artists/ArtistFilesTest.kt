package io.github.pulidovpe.sonoteca.artists

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistFilesTest {
    @Test
    fun theKeyIsAStableHashOfTheNameAndNeverTheNameItself() {
        val key = ArtistFiles.key("Marco Antonio Solís")
        assertTrue(Regex("^[0-9a-f]{40}$").matches(key))
        assertEquals(key, ArtistFiles.key("Marco Antonio Solís"))
        assertNotEquals(key, ArtistFiles.key("Marco Antonio Solis")) // otro texto, otra ficha (como las distingue el escritorio)
        assertNotEquals(ArtistFiles.key("A"), ArtistFiles.key("a"))
    }

    @Test
    fun theNameCarriesTheKeyAndTheRevisionAndRoundTrips() {
        val key = ArtistFiles.key("Juanes")
        val name = ArtistFiles.name(key, "f73bafb613dd228b")
        assertEquals("$key.f73bafb613dd228b.json", name)
        assertEquals(key to "f73bafb613dd228b", ArtistFiles.parse(name!!))
    }

    @Test
    fun rejectsUnsafeOrMalformedNames() {
        val key = ArtistFiles.key("Juanes")
        assertNull(ArtistFiles.name("../etc", "abc"))
        assertNull(ArtistFiles.name(key, "no/hex"))
        assertNull(ArtistFiles.name(key, ""))
        assertNull(ArtistFiles.parse("$key.f73bafb613dd228b.json.tmp"))
        assertNull(ArtistFiles.parse("$key.json"))
        assertNull(ArtistFiles.parse("Juanes.abc.json"))
        assertNull(ArtistFiles.parse("notes.txt"))
    }
}
