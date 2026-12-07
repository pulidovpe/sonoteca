package io.github.pulidovpe.sonoteca.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsFilesTest {
    private val uuid = "61993f2e-6ba5-48ee-be6d-f1033091439d"

    @Test
    fun theNameCarriesTheUuidAndTheRevisionAndRoundTrips() {
        val name = LyricsFiles.name(uuid, "f73bafb613dd228b")
        assertEquals("$uuid.f73bafb613dd228b.json", name)
        assertEquals(uuid to "f73bafb613dd228b", LyricsFiles.parse(name!!))
    }

    @Test
    fun rejectsUnsafeOrMalformedNames() {
        assertNull(LyricsFiles.name("../etc/passwd", "abc"))
        assertNull(LyricsFiles.name(uuid, "no/hex"))
        assertNull(LyricsFiles.name(uuid, ""))
        assertNull(LyricsFiles.parse("$uuid.f73bafb613dd228b.json.tmp")) // el temporal no cuenta
        assertNull(LyricsFiles.parse("$uuid.json"))
        assertNull(LyricsFiles.parse("a.b.c.json"))
        assertNull(LyricsFiles.parse("..%2f.abc.json"))
        assertNull(LyricsFiles.parse("notes.txt"))
    }
}
