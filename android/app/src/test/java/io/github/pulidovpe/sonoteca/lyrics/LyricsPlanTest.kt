package io.github.pulidovpe.sonoteca.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsPlanTest {
    private fun want(rev: String?, has: Boolean = true) = LyricsWant(has, rev)

    @Test
    fun fetchesNewLyricsAndChangedRevisionsAndSkipsWhatIsUpToDate() {
        val wanted = mapOf("a" to want("r1"), "b" to want("r2"), "c" to want("r3"), "d" to want(null, has = false))
        val stored = mapOf("b" to "r2", "c" to "vieja")
        assertEquals(listOf("a", "c"), LyricsPlan.toFetch(wanted, stored)) // a: nueva; c: cambió (p. ej. se tradujo); b al día; d sin letra
    }

    @Test
    fun anOldServerWithoutRevisionOnlyFetchesWhatIsMissing() {
        val wanted = mapOf("a" to want(null), "b" to want(null))
        assertEquals(listOf("a"), LyricsPlan.toFetch(wanted, mapOf("b" to "x")))
    }

    @Test
    fun nothingToFetchWhenEverythingIsCurrent() {
        assertEquals(emptyList<String>(), LyricsPlan.toFetch(mapOf("a" to want("r1")), mapOf("a" to "r1")))
        assertEquals(emptyList<String>(), LyricsPlan.toFetch(emptyMap(), mapOf("a" to "r1")))
    }

    @Test
    fun deletesLyricsOfTracksNoLongerDownloadedOrWhoseLyricsWereRemoved() {
        val stored = mapOf("gone" to "r", "kept" to "r", "removed" to "r", "notInManifest" to "r")
        val downloaded = setOf("kept", "removed", "notInManifest")
        val wanted = mapOf("kept" to want("r"), "removed" to want(null, has = false))
        // gone: ya no está descargada; removed: el escritorio quitó la letra; notInManifest: su audio sigue en el teléfono, se conserva
        assertEquals(listOf("gone", "removed"), LyricsPlan.toDelete(downloaded, wanted, stored))
    }

    @Test
    fun anAbsentTrackInTheWantedMapIsNeverDeletedIfItIsStillDownloaded() {
        assertEquals(emptyList<String>(), LyricsPlan.toDelete(setOf("a"), emptyMap(), mapOf("a" to "r")))
    }
}
