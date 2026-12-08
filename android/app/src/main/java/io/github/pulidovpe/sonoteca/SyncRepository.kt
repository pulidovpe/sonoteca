package io.github.pulidovpe.sonoteca

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import io.github.pulidovpe.sonoteca.db.AppDatabase
import io.github.pulidovpe.sonoteca.db.CoverSample
import io.github.pulidovpe.sonoteca.db.PlayableTrack
import io.github.pulidovpe.sonoteca.db.PlaylistEntity
import io.github.pulidovpe.sonoteca.db.PlaylistTrackEntity
import io.github.pulidovpe.sonoteca.db.TrackEntity
import io.github.pulidovpe.sonoteca.db.TrackHashRow
import io.github.pulidovpe.sonoteca.download.DownloadPlan
import io.github.pulidovpe.sonoteca.download.DownloadProgress
import io.github.pulidovpe.sonoteca.download.DownloadSummary
import io.github.pulidovpe.sonoteca.download.SyncText
import io.github.pulidovpe.sonoteca.lyrics.Lyrics
import io.github.pulidovpe.sonoteca.lyrics.LyricsParser
import io.github.pulidovpe.sonoteca.lyrics.LyricsPlan
import io.github.pulidovpe.sonoteca.lyrics.LyricsResult
import io.github.pulidovpe.sonoteca.lyrics.LyricsStore
import io.github.pulidovpe.sonoteca.lyrics.LyricsWant
import io.github.pulidovpe.sonoteca.download.TrackDownloader
import io.github.pulidovpe.sonoteca.download.buildPlan
import io.github.pulidovpe.sonoteca.net.Manifest
import io.github.pulidovpe.sonoteca.net.PairingInfo
import io.github.pulidovpe.sonoteca.net.PlayEvent
import io.github.pulidovpe.sonoteca.net.SyncApi
import io.github.pulidovpe.sonoteca.net.SyncHttpException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SyncRepository(private val context: Context, private val db: AppDatabase, private val store: PairingStore) {
    // Pistas cuyo archivo no está en el disco del escritorio (lo dice el manifiesto en cada sincronización). Se guardan aparte, en
    // preferencias, para no tocar el esquema de la base de datos.
    private val catalogPrefs = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)

    // Letras y traducciones de lo descargado (archivos en files/lyrics; sin Room).
    private val lyricsStore = LyricsStore(context)

    private fun unavailableUuids(): Set<String> = catalogPrefs.getStringSet(KEY_UNAVAILABLE, emptySet()) ?: emptySet()

    // Pistas cuya huella el escritorio aún está recalculando (el manifiesto las trae sin huella): no se ofrecen para descargar.
    private fun waitingUuids(): Set<String> = catalogPrefs.getStringSet(KEY_WAITING, emptySet()) ?: emptySet()

    val artists = db.library().artists()
    val trackCount = db.library().trackCount()
    val playlistCount = db.library().playlistCount()
    val albums = db.library().albums()
    val playlistRows = db.library().playlistRows()
    val playable = db.library().playableAll()
    val pendingPlays = db.library().pendingPlayCount()

    /** Empareja con el escritorio usando la URL de `sonoteca sync-serve`. Devuelve el emparejamiento guardado. */
    suspend fun pair(rawUrl: String, deviceName: String): Pairing = withContext(Dispatchers.IO) {
        val info = PairingInfo.parse(rawUrl)
            ?: throw IllegalArgumentException("La URL de emparejamiento no es válida. Debe empezar por sonoteca-sync://pair?")
        val name = deviceName.trim().ifEmpty { Build.MODEL }
        val result = SyncApi(info.host, info.port, info.fingerprint).pair(store.deviceId(), name, info.code)
        Pairing(info.host, info.port, info.fingerprint, result.token).also { store.save(it) }
    }

    /** Descarga el manifiesto y lo aplica a la base local. Devuelve un resumen para mostrar. */
    suspend fun sync(pairing: Pairing): String = withContext(Dispatchers.IO) {
        // primero se suben las reproducciones anotadas sin conexión; si falla, no impide sincronizar el catálogo (quedan guardadas)
        val uploaded = try {
            uploadPlays(pairing)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val manifest = SyncApi(pairing.host, pairing.port, pairing.fingerprint, pairing.token).manifest()
        // si el escritorio aún no tiene la huella de una pista que ya conocemos (la reescribió), se conserva la anterior:
        // así lo descargado sigue contando como descargado hasta que llegue la nueva
        val known = db.library().trackHashes().associateBy { it.uuid }
        db.library().applyManifest(
            tracks = manifest.tracks.map { track -> track.toEntity().let { keepKnownHash(it, known[it.uuid]) } },
            playlists = manifest.playlists.map { PlaylistEntity(it.uuid, it.name, it.updatedAt) },
            links = manifest.playlists.flatMap { playlist ->
                playlist.tracks.mapIndexed { index, trackUuid -> PlaylistTrackEntity(playlist.uuid, index, trackUuid) }
            },
            // con `complete` el manifiesto trae todas las pistas, así que lo que falta ya no existe; un servidor antiguo solo es fiable sin pendientes
            allowDeletes = manifest.complete || manifest.pendingHash == 0,
        )
        catalogPrefs.edit()
            .putStringSet(KEY_UNAVAILABLE, manifest.tracks.filter { !it.available }.map { it.uuid }.toSet())
            .putStringSet(KEY_WAITING, manifest.tracks.filter { it.available && it.hash.isEmpty() }.map { it.uuid }.toSet())
            .apply()
        // las letras (y sus traducciones) de lo ya descargado: se bajan las nuevas o las que cambiaron en el escritorio
        val downloaded = db.library().downloadedHashes().map { it.trackUuid }.toSet()
        val wanted = manifest.tracks.filter { it.uuid in downloaded }.associate { it.uuid to LyricsWant(it.hasLyrics, it.lyricsRev) }
        val lyrics = updateLyricsSafely(pairing, downloaded, wanted)
        val lyricsOnPhone = try {
            lyricsStore.revs().size
        } catch (e: Exception) {
            0
        }
        summary(manifest) + SyncText.lyricsLine(lyrics.saved, lyrics.failed) + SyncText.lyricsStored(lyricsOnPhone) + when {
            uploaded == null -> " No se pudieron subir las reproducciones: se reintentará."
            uploaded > 0 -> " ${SyncText.playsUploaded(uploaded)}"
            else -> ""
        }
    }

    /** La letra guardada de una pista (leída fuera del hilo principal); `null` si no hay o no se puede leer. */
    suspend fun lyricsFor(uuid: String): Lyrics? = withContext(Dispatchers.IO) {
        try {
            lyricsStore.read(uuid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Pone al día las letras guardadas; nunca hace fallar la sincronización ni la descarga (se reintenta la próxima vez). */
    private fun updateLyricsSafely(pairing: Pairing, downloaded: Set<String>, wanted: Map<String, LyricsWant>): LyricsResult =
        try {
            updateLyrics(pairing, downloaded, wanted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LyricsResult(failed = 1)
        }

    private fun updateLyrics(pairing: Pairing, downloaded: Set<String>, wanted: Map<String, LyricsWant>): LyricsResult {
        val stored = lyricsStore.revs()
        LyricsPlan.toDelete(downloaded, wanted, stored).forEach { lyricsStore.delete(it) }
        val pending = LyricsPlan.toFetch(wanted, stored)
        if (pending.isEmpty()) return LyricsResult()
        val api = SyncApi(pairing.host, pairing.port, pairing.fingerprint, pairing.token)
        var saved = 0
        var failed = 0
        for ((position, uuid) in pending.withIndex()) {
            try {
                val json = api.lyrics(uuid) ?: continue   // 404: la letra ya no existe en el escritorio
                val lyrics = LyricsParser.parse(json)
                if (lyrics != null && lyricsStore.save(uuid, lyrics.rev, json)) saved++ else failed++
            } catch (e: CancellationException) {
                throw e
            } catch (e: SyncHttpException) {
                failed++
            } catch (e: IOException) {
                failed += pending.size - position   // sin conexión: no insistir con el resto
                break
            }
        }
        return LyricsResult(saved, failed)
    }

    /**
     * Sube al escritorio las reproducciones anotadas en el teléfono (en lotes) y las borra al recibir el 200. Devuelve cuántas envió.
     * Si falla, lanza y NO borra nada: se reintenta la próxima vez (el escritorio ignora las repetidas).
     */
    suspend fun uploadPlays(pairing: Pairing): Int = withContext(Dispatchers.IO) {
        val api = SyncApi(pairing.host, pairing.port, pairing.fingerprint, pairing.token)
        var sent = 0
        while (true) {
            val batch = db.library().pendingPlays(PLAY_BATCH)
            if (batch.isEmpty()) break
            api.plays(batch.map { PlayEvent(it.eventId, it.trackUuid, it.playedAt) })
            db.library().deletePlays(batch.map { it.eventId })
            sent += batch.size
        }
        sent
    }

    private suspend fun tracksFor(selection: Selection): List<TrackEntity> = when (selection) {
        is Selection.Artist -> db.library().tracksOfArtist(selection.name)
        is Selection.Album -> db.library().tracksOfAlbum(selection.artist, selection.album)
        is Selection.Playlist -> db.library().tracksOfPlaylist(selection.uuid)
    }

    suspend fun playlistCoverSamples(uuid: String): List<CoverSample> = db.library().playlistCoverSamples(uuid)

    /** Las pistas YA descargadas de una selección, listas para reproducir (en orden de álbum; las listas, en su orden). */
    suspend fun playableOf(selection: Selection): List<PlayableTrack> = withContext(Dispatchers.IO) {
        val dao = db.library()
        when (selection) {
            is Selection.Artist -> dao.playableOfArtist(selection.name)
            is Selection.Album -> dao.playableOfAlbum(selection.artist, selection.album)
            is Selection.Playlist -> dao.playableOfPlaylist(selection.uuid)
        }
    }

    /** Qué falta por descargar de una selección (artista, álbum o lista) y cuánto espacio libre hay. */
    suspend fun plan(selection: Selection): DownloadPlan = withContext(Dispatchers.IO) {
        val have = db.library().downloadedHashes().associate { it.trackUuid to it.hash }
        buildPlan(selection.label, tracksFor(selection), have, freeBytes(), unavailableUuids(), waitingUuids())
    }

    /**
     * Borra del teléfono lo descargado de una selección: la entrada de MediaStore y el registro. No toca el escritorio ni el catálogo.
     * Devuelve (borradas, fallidas). Si la entrada ya no existe, cuenta como borrada.
     */
    suspend fun deleteDownloads(selection: Selection): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val dao = db.library()
        var deleted = 0
        var failed = 0
        for (track in tracksFor(selection)) {
            val download = dao.downloadFor(track.uuid) ?: continue
            try {
                context.contentResolver.delete(Uri.parse(download.uri), null, null)
                dao.deleteDownload(track.uuid)
                deleted++
            } catch (e: Exception) {
                failed++
            }
        }
        deleted to failed
    }

    suspend fun download(pairing: Pairing, plan: DownloadPlan, onProgress: (DownloadProgress) -> Unit): DownloadSummary {
        val summary = TrackDownloader(context, db).run(pairing, plan, onProgress)
        // las letras de lo recién descargado (si falla no importa: se reintenta al sincronizar)
        val lyrics = withContext(Dispatchers.IO) {
            val downloaded = db.library().downloadedHashes().map { it.trackUuid }.toSet()
            val wanted = db.library().downloadedWithLyrics().associateWith { LyricsWant(hasLyrics = true, rev = null) }
            updateLyricsSafely(pairing, downloaded, wanted)
        }
        return summary.copy(lyricsSaved = lyrics.saved, lyricsFailed = lyrics.failed)
    }

    @Suppress("DEPRECATION")   // el almacenamiento principal; no hay una API más simple para el espacio libre
    private fun freeBytes(): Long = StatFs(Environment.getExternalStorageDirectory().path).availableBytes

    fun unpair() = store.clear()

    private fun summary(m: Manifest): String =
        SyncText.syncSummary(m.tracks.size, m.playlists.size, m.pendingHash, m.missingFiles, m.videoTracks)

    private fun io.github.pulidovpe.sonoteca.net.ManifestTrack.toEntity() = TrackEntity(
        uuid = uuid, hash = hash, size = size, format = format, title = title, artist = artist,
        albumArtist = albumArtist.ifEmpty { artist }, album = album, trackNo = trackNo, discNo = discNo,
        year = year, duration = duration, genre = genre, hasCover = hasCover, hasLyrics = hasLyrics,
    )
}

private const val PLAY_BATCH = 500   // reproducciones por petición (y por consulta de borrado)

/**
 * Si el escritorio aún no tiene la huella de una pista (la reescribió y la recalcula), se conservan la huella y el tamaño que el catálogo
 * ya conocía: así lo descargado sigue contando como descargado hasta que llegue la nueva. Una pista nueva sin huella queda con `hash` vacío.
 */
internal fun keepKnownHash(entity: TrackEntity, before: TrackHashRow?): TrackEntity =
    if (entity.hash.isEmpty() && before != null) entity.copy(hash = before.hash, size = before.size) else entity

private const val KEY_UNAVAILABLE = "unavailable"
private const val KEY_WAITING = "waiting"
