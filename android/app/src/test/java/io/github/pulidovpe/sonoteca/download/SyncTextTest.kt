package io.github.pulidovpe.sonoteca.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncTextTest {
    @Test
    fun countsUseTheSingularOnlyForOne() {
        assertEquals("1 pista", SyncText.count(1, "pista", "pistas"))
        assertEquals("0 pistas", SyncText.count(0, "pista", "pistas"))
        assertEquals("2 pistas", SyncText.count(2, "pista", "pistas"))
    }

    @Test
    fun theSyncSummaryAgreesWithOneItem() {
        val one = SyncText.syncSummary(tracks = 1, playlists = 1, pendingHash = 1, missingFiles = 1, videoTracks = 1)
        assertTrue(one.startsWith("1 pista y 1 lista sincronizadas."))
        assertTrue(one.contains("huella de 1 archivo: esa pista ya se ve, pero no se puede descargar todavía"))
        assertTrue(one.contains("1 pista está en la biblioteca del escritorio"))
        assertTrue(one.contains("no se puede descargar."))
        assertTrue(one.contains("El vídeo del escritorio no se sincroniza (solo audio)."))
        assertFalse(one.contains("1 pistas"))
    }

    @Test
    fun theSyncSummaryKeepsThePluralWordingForMany() {
        val many = SyncText.syncSummary(tracks = 1743, playlists = 16, pendingHash = 159, missingFiles = 3, videoTracks = 2)
        assertTrue(many.startsWith("1743 pistas y 16 listas sincronizadas."))
        assertTrue(many.contains("huella de 159 archivos: esas pistas ya se ven, pero no se pueden descargar todavía"))
        assertTrue(many.contains("3 pistas están en la biblioteca del escritorio"))
        assertTrue(many.contains("no se pueden descargar."))
        assertTrue(many.contains("Los 2 vídeos del escritorio no se sincronizan (solo audio)."))
    }

    @Test
    fun theSyncSummaryOmitsWhatDoesNotApply() {
        assertEquals("5 pistas y 2 listas sincronizadas.", SyncText.syncSummary(5, 2, 0, 0, 0))
    }

    @Test
    fun thePlanAgreesWithOneItemAndKeepsThePluralForMany() {
        assertEquals("La pista ya está descargada.", SyncText.plan(1, 0, "0 B", 0, "1 GB", true, 0, 0))
        assertEquals("Las 12 pistas ya están descargadas.", SyncText.plan(12, 0, "0 B", 0, "1 GB", true, 0, 0))
        val one = SyncText.plan(12, 1, "4 MB", 1, "1 GB", true, 1, 1)
        assertTrue(one.startsWith("Falta 1 de 12 pistas (4 MB). 1 cambió en el escritorio y se bajará de nuevo."))
        assertTrue(one.contains("Se guardará en Música/Sonoteca."))
        assertTrue(one.contains("1 pista más aún no está lista"))
        assertTrue(one.contains("1 pista más no está en el disco del escritorio y no se puede descargar."))
        val many = SyncText.plan(12, 5, "20 MB", 2, "1 GB", false, 3, 2)
        assertTrue(many.startsWith("Faltan 5 de 12 pistas (20 MB). 2 cambiaron en el escritorio y se bajarán de nuevo."))
        assertTrue(many.contains("No hay espacio suficiente"))
        assertTrue(many.contains("Se guardarán en Música/Sonoteca."))
        assertTrue(many.contains("3 pistas más aún no están listas"))
        assertTrue(many.contains("2 pistas más no están en el disco del escritorio y no se pueden descargar."))
    }

    @Test
    fun thePlanWithNothingToDownloadExplainsWhy() {
        val text = SyncText.plan(10, 0, "0 B", 0, "1 GB", true, 1, 2)
        assertEquals(
            "No hay nada que descargar ahora. 1 pista aún no está lista en el escritorio (recalcula su huella): sincroniza otra vez en unos segundos. " +
                "2 pistas no están en el disco del escritorio (¿disco externo desconectado o archivos movidos?).",
            text,
        )
    }

    @Test
    fun theLyricsLineSaysOnlyWhatHappened() {
        assertEquals("", SyncText.lyricsLine(0, 0))
        assertEquals(" Se guardó la letra de 1 pista.", SyncText.lyricsLine(1, 0))
        assertEquals(" Se guardaron las letras de 12 pistas.", SyncText.lyricsLine(12, 0))
        assertEquals(" No se pudo bajar la letra de 1 pista: se reintentará al sincronizar.", SyncText.lyricsLine(0, 1))
        assertEquals(
            " Se guardaron las letras de 3 pistas. No se pudo bajar la letra de 2 pistas: se reintentará al sincronizar.",
            SyncText.lyricsLine(3, 2),
        )
    }

    @Test
    fun theArtistInfoLinesSayOnlyWhatHappened() {
        assertEquals("", SyncText.artistInfoLine(0, 0))
        assertEquals(" Se guardó la ficha de 1 artista.", SyncText.artistInfoLine(1, 0))
        assertEquals(" Se guardaron las fichas de 9 artistas.", SyncText.artistInfoLine(9, 0))
        assertEquals(" No se pudo bajar la ficha de 1 artista: se reintentará al sincronizar.", SyncText.artistInfoLine(0, 1))
        assertEquals("", SyncText.artistInfoStored(0))
        assertEquals(" Fichas de artistas en el teléfono: 12.", SyncText.artistInfoStored(12))
    }

    @Test
    fun theStoredLyricsCountIsOnlyShownWhenThereAreSome() {
        assertEquals("", SyncText.lyricsStored(0))
        assertEquals(" Letras en el teléfono: 1.", SyncText.lyricsStored(1))
        assertEquals(" Letras en el teléfono: 204.", SyncText.lyricsStored(204))
    }

    @Test
    fun deleteMessagesExplainTheReasonAndThePermissionCase() {
        assertEquals("Borrada 1 pista del teléfono. No se pudo borrar 1: disco lleno", SyncText.deleted(1, 1, "disco lleno"))
        assertEquals("Borradas 0 pistas del teléfono. No se pudieron borrar 3.", SyncText.deleted(0, 3, null))
        assertEquals("No se borró 1 pista: Android pidió tu permiso para borrar archivos de una instalación anterior y no se concedió.", SyncText.deleteCancelled(1))
        assertTrue(SyncText.deleteCancelled(4).startsWith("No se borraron 4 pistas:"))
        assertEquals("", SyncText.forgotten(0))
        assertEquals(" Se quitó 1 descarga cuyo archivo ya no estaba en el teléfono.", SyncText.forgotten(1))
        assertEquals(" Se quitaron 8 descargas cuyo archivo ya no estaba en el teléfono.", SyncText.forgotten(8))
    }

    @Test
    fun playsMessagesAgreeInNumber() {
        assertEquals("Subida 1 reproducción al escritorio.", SyncText.playsUploaded(1))
        assertEquals("Subidas 15 reproducciones al escritorio.", SyncText.playsUploaded(15))
        assertEquals("1 reproducción por subir al escritorio (se envía al conectar).", SyncText.playsPending(1))
        assertEquals("3 reproducciones por subir al escritorio (se envían al conectar).", SyncText.playsPending(3))
    }

    @Test
    fun downloadDeleteAndQueueMessagesAgreeInNumber() {
        assertEquals("Descargada 1 pista (3 MB).", SyncText.downloaded(1, "3 MB", 0, null))
        assertEquals("Descargadas 4 pistas (9 MB). Fallaron 2: sin red", SyncText.downloaded(4, "9 MB", 2, "sin red"))
        assertEquals("Descargadas 0 pistas (0 B). Falló 1: sin red", SyncText.downloaded(0, "0 B", 1, "sin red"))
        assertEquals("Borrada 1 pista del teléfono.", SyncText.deleted(1, 0))
        assertEquals("Borradas 3 pistas del teléfono. No se pudo borrar 1.", SyncText.deleted(3, 1))
        assertEquals("Borradas 3 pistas del teléfono. No se pudieron borrar 2.", SyncText.deleted(3, 2))
        assertEquals("Se borrará 1 pista de «Juanes» de Música/Sonoteca. Tu escritorio y tu catálogo no se tocan.", SyncText.confirmDelete(1, "Juanes"))
        assertEquals("Se borrarán 9 pistas de «Juanes» de Música/Sonoteca. Tu escritorio y tu catálogo no se tocan.", SyncText.confirmDelete(9, "Juanes"))
        assertEquals("1 pista de «Mix» sonará a continuación.", SyncText.queued(1, "Mix", true))
        assertEquals("8 pistas de «Mix» sonarán a continuación.", SyncText.queued(8, "Mix", true))
        assertEquals("1 pista de «Mix» se agregó al final de la cola.", SyncText.queued(1, "Mix", false))
        assertEquals("8 pistas de «Mix» se agregaron al final de la cola.", SyncText.queued(8, "Mix", false))
    }
}
