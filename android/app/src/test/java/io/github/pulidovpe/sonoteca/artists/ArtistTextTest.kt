package io.github.pulidovpe.sonoteca.artists

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistTextTest {
    @Test
    fun onlyLongBiographiesAreFolded() {
        assertFalse(ArtistText.isLong("a".repeat(ArtistText.LONG_BIO_CHARS)))
        assertTrue(ArtistText.isLong("a".repeat(ArtistText.LONG_BIO_CHARS + 1)))
        assertFalse(ArtistText.isLong(""))
    }

    @Test
    fun theSourceLabelNamesWikipediaAndTheLanguage() {
        assertEquals("Wikipedia (es)", ArtistText.sourceLabel("wikipedia", "es"))
        assertEquals("Wikipedia (en)", ArtistText.sourceLabel(" Wikipedia ", " en "))
        assertEquals("Wikipedia", ArtistText.sourceLabel("WIKIPEDIA", ""))
        assertEquals("Lastfm (es)", ArtistText.sourceLabel("lastfm", "es"))
        assertNull(ArtistText.sourceLabel("", "es"))
        assertNull(ArtistText.sourceLabel("   ", ""))
    }
}
