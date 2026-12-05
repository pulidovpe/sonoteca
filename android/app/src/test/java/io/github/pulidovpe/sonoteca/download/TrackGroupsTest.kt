package io.github.pulidovpe.sonoteca.download

import io.github.pulidovpe.sonoteca.db.PlayableTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackGroupsTest {
    private fun t(uuid: String, albumArtist: String, album: String, disc: Int = 1, no: Int = 1, title: String = uuid) =
        PlayableTrack(uuid, title, albumArtist, albumArtist, album, no, disc, 180.0, "content://media/$uuid")

    private val all = listOf(
        t("a1", "Juanes", "Mi Sangre", no = 2),
        t("a2", "Juanes", "Mi Sangre", no = 1),
        t("b1", "Juanes", "La Vida", no = 1),
        t("c1", "Mana", "Mi Sangre", no = 1), // mismo título de álbum, otro artista
        t("d1", "Juanes", "mi sangre (deluxe)", no = 1),
    )

    @Test
    fun anArtistHasOnlyItsOwnTracks() {
        assertEquals(setOf("a1", "a2", "b1", "d1"), TrackGroups.ofArtist(all, "Juanes").map { it.uuid }.toSet())
        assertEquals(emptyList<PlayableTrack>(), TrackGroups.ofArtist(all, "Nadie"))
    }

    @Test
    fun anAlbumIsToldApartByItsArtist() {
        assertEquals(setOf("a1", "a2"), TrackGroups.ofAlbum(all, "Juanes", "Mi Sangre").map { it.uuid }.toSet())
        assertEquals(listOf("c1"), TrackGroups.ofAlbum(all, "Mana", "Mi Sangre").map { it.uuid })
    }

    @Test
    fun anAlbumIsOrderedByDiscThenTrackNumber() {
        val album = listOf(t("x", "A", "B", disc = 2, no = 1), t("y", "A", "B", disc = 1, no = 2), t("z", "A", "B", disc = 1, no = 1))
        assertEquals(listOf("z", "y", "x"), TrackGroups.sortedForAlbum(album).map { it.uuid })
    }

    @Test
    fun groupingByAlbumSortsAlbumsIgnoringCaseAndKeepsTheTrackOrder() {
        val groups = TrackGroups.groupByAlbum(TrackGroups.ofArtist(all, "Juanes"))
        assertEquals(listOf("La Vida", "Mi Sangre", "mi sangre (deluxe)"), groups.map { it.first })
        assertEquals(listOf("a2", "a1"), groups.first { it.first == "Mi Sangre" }.second.map { it.uuid })
    }
}
