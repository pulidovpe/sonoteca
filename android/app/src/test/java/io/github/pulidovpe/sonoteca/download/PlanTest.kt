package io.github.pulidovpe.sonoteca.download

import io.github.pulidovpe.sonoteca.db.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTest {
    private fun track(uuid: String, hash: String, size: Long) = TrackEntity(
        uuid = uuid, hash = hash, size = size, format = "mp3", title = uuid, artist = "A", albumArtist = "A", album = "X",
        trackNo = 1, discNo = 0, year = 0, duration = 1.0, genre = "", hasCover = false, hasLyrics = false,
    )

    private val tracks = listOf(track("u1", "h1", 100), track("u2", "h2", 200), track("u3", "h3", 300))

    @Test
    fun onlyMissingOrChangedTracksArePending() {
        val plan = buildPlan("A", tracks, mapOf("u1" to "h1", "u2" to "viejo"), freeBytes = 10_000_000_000L)
        assertEquals(listOf("u2", "u3"), plan.pending.map { it.uuid })
        assertEquals(1, plan.replacing)          // u2 estaba descargada pero cambió
        assertEquals(1, plan.alreadyDone)
        assertEquals(500L, plan.pendingBytes)
        assertEquals(3, plan.totalTracks)
        assertEquals(2, plan.onPhone)            // u1 (al día) y u2 (desactualizada) están en el teléfono; u3 no
    }

    @Test
    fun nothingPendingWhenEverythingMatches() {
        val plan = buildPlan("A", tracks, tracks.associate { it.uuid to it.hash }, freeBytes = 0)
        assertTrue(plan.pending.isEmpty())
        assertEquals(3, plan.alreadyDone)
        assertEquals(0L, plan.pendingBytes)
    }

    @Test
    fun onPhoneCountsEveryDownloadedTrackOfTheSelectionOnly() {
        val plan = buildPlan("A", tracks.take(2), mapOf("u1" to "h1", "u3" to "h3", "otra" to "x"), freeBytes = 0)
        assertEquals(1, plan.onPhone)            // u3 y «otra» no pertenecen a la selección
        assertEquals(0, buildPlan("A", tracks, emptyMap(), freeBytes = 0).onPhone)
    }

    @Test
    fun spaceCheckKeepsTheSafetyMargin() {
        val enough = buildPlan("A", tracks, emptyMap(), freeBytes = 600 + FREE_SPACE_MARGIN_BYTES)
        assertTrue(enough.fits)
        val tight = buildPlan("A", tracks, emptyMap(), freeBytes = 599 + FREE_SPACE_MARGIN_BYTES)
        assertFalse(tight.fits)
    }

    @Test
    fun bytesAreFormattedForHumans() {
        assertEquals("0 KB", formatBytes(0))
        assertEquals("512 KB", formatBytes(512L * 1024))
        assertEquals("5 MB", formatBytes(5L * 1024 * 1024))
        assertEquals("1.5 GB", formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("90.5 GB", formatBytes((90.46 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun tracksWithoutAHashYetAreNotDownloadedButAreCounted() {
        val list = listOf(track("u1", "h1", 100), track("u2", "", 0), track("u3", "h3", 300))
        val plan = buildPlan("A", list, mapOf("u1" to "h1"), freeBytes = 10_000_000_000L)
        assertEquals(listOf("u3"), plan.pending.map { it.uuid })
        assertEquals(1, plan.notReady)
        assertEquals(1, plan.alreadyDone)          // u1; u2 aún no está lista y u3 falta
        assertEquals(300L, plan.pendingBytes)
    }

    @Test
    fun tracksWhoseFileIsGoneFromTheDesktopAreNotOfferedForDownload() {
        val list = listOf(track("u1", "h1", 100), track("u2", "h2", 200), track("u3", "h3", 300), track("u4", "", 0))
        val plan = buildPlan("A", list, mapOf("u1" to "h1"), freeBytes = 10_000_000_000L, unavailable = setOf("u2", "u4"))
        assertEquals(listOf("u3"), plan.pending.map { it.uuid })
        assertEquals(2, plan.unavailable)
        assertEquals(0, plan.notReady)              // u4 está ausente: no cuenta además como «sin huella»
        assertEquals(1, plan.alreadyDone)           // solo u1
        assertEquals(300L, plan.pendingBytes)
    }

    @Test
    fun anUnavailableTrackThatIsAlreadyOnThePhoneKeepsCountingAsOnPhone() {
        val list = listOf(track("u1", "h1", 100))
        val plan = buildPlan("A", list, mapOf("u1" to "h1"), freeBytes = 10_000_000_000L, unavailable = setOf("u1"))
        assertEquals(1, plan.onPhone)               // se puede seguir reproduciendo y borrando
        assertEquals(0, plan.pending.size)
    }

    @Test
    fun aTrackWhoseHashTheDesktopIsRecalculatingIsNotOfferedEvenIfTheOldHashIsKnown() {
        val list = listOf(track("u1", "h1", 100), track("u2", "h2viejo", 200), track("u3", "h3", 300))
        val plan = buildPlan("A", list, mapOf("u1" to "h1"), freeBytes = 10_000_000_000L, waiting = setOf("u2"))
        assertEquals(listOf("u3"), plan.pending.map { it.uuid })     // u2 se bajaría con la huella vieja y daría «el archivo cambió»
        assertEquals(1, plan.notReady)
        assertEquals(1, plan.alreadyDone)
    }

    @Test
    fun aDownloadedTrackThatIsWaitingForANewHashStaysDone() {
        val plan = buildPlan("A", listOf(track("u1", "h1", 100)), mapOf("u1" to "h1"), freeBytes = 10_000_000_000L, waiting = setOf("u1"))
        assertEquals(0, plan.notReady)
        assertEquals(1, plan.alreadyDone)
        assertEquals(1, plan.onPhone)
    }
}
