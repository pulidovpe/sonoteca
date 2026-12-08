package io.github.pulidovpe.sonoteca.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LibraryKeysTest {
    @Test
    fun anArtistKeyIsTheAlbumArtistName() {
        assertEquals("Juanes", LibraryKeys.artist("Juanes"))
        assertEquals("", LibraryKeys.artist(""))
    }

    @Test
    fun albumKeysDifferByArtistAndByAlbum() {
        assertEquals(LibraryKeys.album("Juanes", "MTV Unplugged"), LibraryKeys.album("Juanes", "MTV Unplugged"))
        assertNotEquals(LibraryKeys.album("Juanes", "MTV Unplugged"), LibraryKeys.album("Juanes", "La Vida"))
        assertNotEquals(LibraryKeys.album("Juanes", "Exitos"), LibraryKeys.album("Mana", "Exitos"))
        // un álbum sin título no se confunde con el artista
        assertNotEquals(LibraryKeys.album("Juanes", ""), LibraryKeys.artist("Juanes"))
    }
}
