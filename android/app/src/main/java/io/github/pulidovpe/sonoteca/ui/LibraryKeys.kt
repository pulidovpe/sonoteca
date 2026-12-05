package io.github.pulidovpe.sonoteca.ui

/**
 * Claves de las filas de Artistas y Álbumes. Las usan a la vez el listado (para pintarlas) y el menú ⋮ de una pista
 * («Ir al artista», «Ir al álbum»), así que viven en un solo sitio para que no se desajusten.
 */
object LibraryKeys {
    /** Los artistas se agrupan por «artista del álbum». */
    fun artist(albumArtist: String): String = albumArtist

    fun album(albumArtist: String, album: String): String = albumArtist + "||" + album
}
