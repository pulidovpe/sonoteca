package io.github.pulidovpe.sonoteca.download

import io.github.pulidovpe.sonoteca.db.PlayableTrack

/**
 * Las canciones de un artista o de un álbum (vista «Ir al artista» / «Ir al álbum»). Lógica pura, sin Android.
 * «Artista» es el artista del álbum, que es por el que se agrupa la pestaña Artistas.
 */
object TrackGroups {
    fun ofArtist(all: List<PlayableTrack>, albumArtist: String): List<PlayableTrack> = all.filter { it.albumArtist == albumArtist }

    fun ofAlbum(all: List<PlayableTrack>, albumArtist: String, album: String): List<PlayableTrack> =
        all.filter { it.albumArtist == albumArtist && it.album == album }

    /** Orden dentro de un álbum: disco, número de pista y título. */
    fun sortedForAlbum(tracks: List<PlayableTrack>): List<PlayableTrack> =
        tracks.sortedWith(compareBy({ it.discNo }, { it.trackNo }, { it.title.lowercase() }))

    /** Agrupadas por álbum (por orden alfabético, sin distinguir mayúsculas), y cada grupo en su orden de disco y pista. */
    fun groupByAlbum(tracks: List<PlayableTrack>): List<Pair<String, List<PlayableTrack>>> =
        tracks.groupBy { it.album }.toList().sortedBy { it.first.lowercase() }.map { (album, list) -> album to sortedForAlbum(list) }
}
