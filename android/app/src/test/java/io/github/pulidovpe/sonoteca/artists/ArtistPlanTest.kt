package io.github.pulidovpe.sonoteca.artists

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistPlanTest {
    private fun known(rev: String?) = ArtistWant("u", rev, known = true)
    private val unknown = ArtistWant("u", null, known = false)

    @Test
    fun fetchesNewOrChangedBiographiesAndSkipsTheRest() {
        val wanted = mapOf("a" to known("r1"), "b" to known("r2"), "c" to known("r3"), "d" to known(null))
        val stored = mapOf("b" to "r2", "c" to "vieja")
        assertEquals(listOf("a", "c"), ArtistPlan.toFetch(wanted, stored)) // a: nueva; c: cambió; b al día; d sin biografía
    }

    @Test
    fun withoutTheManifestOnlyTheMissingOnesAreFetched() {
        val wanted = mapOf("a" to unknown, "b" to unknown)
        assertEquals(listOf("a"), ArtistPlan.toFetch(wanted, mapOf("b" to "x")))
    }

    @Test
    fun nothingToFetchWhenEverythingIsCurrent() {
        assertEquals(emptyList<String>(), ArtistPlan.toFetch(mapOf("a" to known("r1")), mapOf("a" to "r1")))
        assertEquals(emptyList<String>(), ArtistPlan.toFetch(emptyMap(), mapOf("a" to "r1")))
    }

    @Test
    fun deletesCardsOfArtistsNoLongerDownloadedOrWhoseBiographyWasRemoved() {
        val stored = mapOf("gone" to "r", "kept" to "r", "removed" to "r", "unknownNow" to "r")
        val downloaded = setOf("kept", "removed", "unknownNow")
        val wanted = mapOf("kept" to known("r"), "removed" to known(null), "unknownNow" to unknown)
        // gone: ya no tiene música descargada; removed: el escritorio quitó la biografía; unknownNow: no se sabe, se conserva
        assertEquals(listOf("gone", "removed"), ArtistPlan.toDelete(downloaded, wanted, stored))
    }

    @Test
    fun aDownloadedArtistMissingFromTheWantedMapIsKept() {
        assertEquals(emptyList<String>(), ArtistPlan.toDelete(setOf("a"), emptyMap(), mapOf("a" to "r")))
    }
}
