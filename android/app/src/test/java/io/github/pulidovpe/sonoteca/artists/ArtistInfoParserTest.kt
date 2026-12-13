package io.github.pulidovpe.sonoteca.artists

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Respuesta generada por el servidor real (sync/artist_info.py): si el formato cambia, esta prueba lo detecta. */
class ArtistInfoParserTest {
    private val payload = """{"name": "Juanes", "bio": "Juan Esteban Aristizábal Vásquez, conocido como Juanes, es un cantautor colombiano.", "bio_source": "wikipedia", "bio_url": "https://es.wikipedia.org/wiki/Juanes", "bio_lang": "es", "rev": "dfd5350d992d31f3"}"""

    @Test
    fun readsTheBiographyWithItsSource() {
        val info = ArtistInfoParser.parse(payload)!!
        assertEquals("Juanes", info.name)
        assertEquals("Juan Esteban Aristizábal Vásquez, conocido como Juanes, es un cantautor colombiano.", info.bio)
        assertEquals("wikipedia", info.source)
        assertEquals("https://es.wikipedia.org/wiki/Juanes", info.url)
        assertEquals("es", info.lang)
        assertEquals(16, info.rev.length)
    }

    @Test
    fun returnsNullWithoutBiographyOrRevisionOrWithGarbage() {
        assertNull(ArtistInfoParser.parse("""{"name": "X", "rev": "abc"}"""))
        assertNull(ArtistInfoParser.parse("""{"name": "X", "bio": "   ", "rev": "abc"}"""))
        assertNull(ArtistInfoParser.parse("""{"name": "X", "bio": "texto"}"""))
        assertNull(ArtistInfoParser.parse("esto no es json"))
        assertNull(ArtistInfoParser.parse(""))
    }

    @Test
    fun toleratesMissingOptionalFields() {
        val info = ArtistInfoParser.parse("""{"bio": "Un texto.", "rev": "abc", "bio_source": null}""")
        assertNotNull(info)
        assertEquals("", info!!.name)
        assertEquals("", info.source)
        assertEquals("", info.url)
        assertEquals("", info.lang)
    }
}
