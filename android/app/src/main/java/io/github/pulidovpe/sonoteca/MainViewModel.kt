package io.github.pulidovpe.sonoteca

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pulidovpe.sonoteca.db.AppDatabase
import io.github.pulidovpe.sonoteca.download.DownloadPlan
import io.github.pulidovpe.sonoteca.download.DownloadProgress
import io.github.pulidovpe.sonoteca.artists.ArtistInfo
import io.github.pulidovpe.sonoteca.download.SyncText
import io.github.pulidovpe.sonoteca.lyrics.Lyrics
import io.github.pulidovpe.sonoteca.net.SyncHttpException
import io.github.pulidovpe.sonoteca.cover.CoverLoader
import io.github.pulidovpe.sonoteca.db.CoverSample
import io.github.pulidovpe.sonoteca.db.PlayableTrack
import io.github.pulidovpe.sonoteca.playback.PlayerController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PairingStore(app)
    private val repository = SyncRepository(app, AppDatabase.get(app), store)

    /** Miniaturas de portadas de álbumes y artistas (se piden al escritorio al verse y se guardan en el teléfono). */
    val covers = CoverLoader(app, store)

    private val uiPrefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /** Lista (false) o cuadrícula (true) en Biblioteca y Descargado; se recuerda entre sesiones. */
    val gridView = MutableStateFlow(uiPrefs.getBoolean(KEY_GRID, false))

    fun setGridView(on: Boolean) {
        gridView.value = on
        uiPrefs.edit().putBoolean(KEY_GRID, on).apply()
    }

    /** Álbumes de una lista para su collage de portadas. */
    suspend fun playlistCovers(uuid: String): List<CoverSample> = repository.playlistCoverSamples(uuid)

    val pairing = MutableStateFlow(store.load())
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    /** Resumen de la última sincronización (huellas pendientes, archivos ausentes, vídeos…): se ve solo en la pestaña Escritorio. */
    val syncReport = MutableStateFlow<String?>(null)

    /** Archivos que Android no deja borrar a esta instalación: la pantalla pide permiso al sistema y avisa del resultado. */
    val deleteRequest = MutableStateFlow<DeleteRequest?>(null)

    /** Selección pendiente de confirmar (resumen antes de descargar) y progreso de la descarga en curso. */
    val plan = MutableStateFlow<DownloadPlan?>(null)
    val progress = MutableStateFlow<DownloadProgress?>(null)
    val deleteAsk = MutableStateFlow<DeleteAsk?>(null)
    private var planSelection: Selection? = null
    private var downloadJob: Job? = null

    val artists = repository.artists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val trackCount = repository.trackCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val playlistCount = repository.playlistCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val albums = repository.albums.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playlistRows = repository.playlistRows.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Reproductor local (fase 4a): toca lo descargado en el teléfono, sin servidor ni cable. */
    val player = PlayerController(app)
    val playerState = player.state
    val playable = repository.playable.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Reproducciones anotadas en el teléfono que aún no se han subido al escritorio. */
    val pendingPlays = repository.pendingPlays.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        player.connect()
        uploadPlaysQuietly()
    }

    /** Al abrir la app, si el escritorio está al alcance, sube las reproducciones pendientes sin molestar; si no, se reintenta luego. */
    private fun uploadPlaysQuietly() {
        val current = pairing.value ?: return
        viewModelScope.launch {
            try {
                repository.uploadPlays(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // sin escritorio al alcance (sin cable ni Wi-Fi): es lo normal; las reproducciones siguen guardadas
            }
        }
    }

    /** Toca la lista «Descargado» entera empezando por la pista `index`. */
    fun playFromList(index: Int) {
        val list = playable.value
        if (index in list.indices) player.play(list, index)
    }

    /** La ficha (biografía) guardada de un artista de álbum, o `null` si no la hay. */
    suspend fun artistInfoFor(name: String): ArtistInfo? = repository.artistInfoFor(name)

    /** La letra (con sus traducciones) guardada de una pista descargada, o `null` si no tiene. */
    suspend fun lyricsFor(uuid: String): Lyrics? = repository.lyricsFor(uuid)

    /** Saca de la cola del reproductor lo que ya no está descargado (borrado, o archivo que ya no existe). */
    private suspend fun purgeQueue() {
        try {
            player.removeTracksNotIn(repository.downloadedUuids())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // la cola se queda como está
        }
    }

    /** Resultado del diálogo del sistema para borrar archivos que no son de esta instalación. */
    fun onDeleteRequestResult(granted: Boolean) {
        val request = deleteRequest.value ?: return
        deleteRequest.value = null
        viewModelScope.launch {
            if (granted) {
                repository.forgetDownloads(request.uuids)
                purgeQueue()
                notifyBriefly(SyncText.deleted(request.uuids.size, 0))
            } else {
                message.value = SyncText.deleteCancelled(request.uuids.size)
            }
        }
    }

    /** Toca `tracks` (p. ej. las canciones de un artista o álbum) empezando por la pista `index`. */
    fun playTracks(tracks: List<PlayableTrack>, index: Int) {
        if (index in tracks.indices) player.play(tracks, index)
    }

    /** Toca lo ya descargado de la selección del diálogo (artista, álbum o lista). */
    fun playSelection() {
        val selection = planSelection ?: return
        plan.value = null
        viewModelScope.launch {
            try {
                val tracks = repository.playableOf(selection)
                if (tracks.isEmpty()) message.value = "No hay pistas descargadas de «${selection.label}»." else player.play(tracks, 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = friendly(e)
            }
        }
    }

    private var fadeJob: Job? = null

    /** Aviso breve: se oculta solo a los 4 s (los errores y los resúmenes largos se quedan hasta «Cerrar»). */
    private fun notifyBriefly(text: String) {
        fadeJob?.cancel()
        message.value = text
        fadeJob = viewModelScope.launch {
            delay(BRIEF_MESSAGE_MS)
            if (message.value == text) message.value = null
        }
    }

    /** Desde la pestaña «Descargado»: una pista a continuación de la que suena, o al final de la cola. */
    fun queueTrack(index: Int, next: Boolean) {
        val track = playable.value.getOrNull(index) ?: return
        if (next) player.playNext(listOf(track)) else player.addToEnd(listOf(track))
        notifyBriefly(if (next) "«${track.title}» sonará a continuación." else "«${track.title}» se agregó al final de la cola.")
    }

    /** Lo ya descargado de la selección del diálogo, a continuación o al final de la cola. */
    fun queueSelection(next: Boolean) {
        val selection = planSelection ?: return
        plan.value = null
        viewModelScope.launch {
            try {
                val tracks = repository.playableOf(selection)
                if (tracks.isEmpty()) {
                    notifyBriefly("No hay pistas descargadas de «${selection.label}».")
                } else {
                    if (next) player.playNext(tracks) else player.addToEnd(tracks)
                    notifyBriefly(SyncText.queued(tracks.size, selection.label, next))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = friendly(e)
            }
        }
    }

    override fun onCleared() {
        player.release()
    }

    fun pair(url: String, deviceName: String) = launchBusy {
        val paired = repository.pair(url, deviceName)
        pairing.value = paired
        val head = "Emparejado con ${paired.host}:${paired.port}."
        // El catálogo guardado puede ser de otro escritorio (otros UUID): se renueva al emparejar para que las descargas no den «pista desconocida».
        try {
            syncReport.value = repository.sync(paired)
            purgeQueue()
            notifyBriefly(head)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "$head No se pudo sincronizar el catálogo: ${friendly(e)} Pulsa «Sincronizar catálogo» para reintentar."
        }
    }

    fun sync() {
        val current = pairing.value ?: return
        launchBusy {
            syncReport.value = repository.sync(current)
            purgeQueue()
            notifyBriefly("Catálogo sincronizado.")
            null
        }
    }

    fun choose(selection: Selection) {
        if (busy.value) return
        viewModelScope.launch {
            try {
                planSelection = selection
                plan.value = repository.plan(selection)
                purgeQueue()   // el plan olvida las descargas fantasma: que no queden en la cola
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = friendly(e)
            }
        }
    }

    fun dismissPlan() {
        plan.value = null
    }

    /** Pasa del resumen a la confirmación de borrado (solo si hay algo descargado de esa selección). */
    fun askDelete() {
        val current = plan.value ?: return
        val selection = planSelection ?: return
        if (current.onPhone <= 0) return
        plan.value = null
        deleteAsk.value = DeleteAsk(selection, current.onPhone)
    }

    fun dismissDelete() {
        deleteAsk.value = null
    }

    fun confirmDelete() {
        val ask = deleteAsk.value ?: return
        deleteAsk.value = null
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            try {
                val outcome = repository.deleteDownloads(ask.selection)
                purgeQueue()
                var failed = outcome.failed
                var firstError = outcome.firstError
                if (outcome.blocked.isNotEmpty()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        // el sistema los borra si la persona lo permite (diálogo de Android); el resultado llega a onDeleteRequestResult
                        deleteRequest.value = DeleteRequest(outcome.blocked.map { Uri.parse(it.uri) }, outcome.blocked.map { it.uuid })
                    } else {
                        failed += outcome.blocked.size
                        if (firstError == null) firstError = "el archivo no es de esta instalación; bórralo desde la app Archivos"
                    }
                }
                if (outcome.deleted > 0 || failed > 0 || outcome.blocked.isEmpty()) {
                    message.value = SyncText.deleted(outcome.deleted, failed, firstError)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = friendly(e)
            } finally {
                busy.value = false
            }
        }
    }

    fun startDownload() {
        val chosen = plan.value ?: return
        val paired = pairing.value ?: return
        if (busy.value) return
        plan.value = null
        downloadJob = viewModelScope.launch {
            busy.value = true
            try {
                message.value = repository.download(paired, chosen) { progress.value = it }.text()
            } catch (e: CancellationException) {
                message.value = "Descarga cancelada. Lo ya descargado se conserva y puedes reanudar."
                throw e
            } catch (e: Exception) {
                message.value = friendly(e)
            } finally {
                progress.value = null
                busy.value = false
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    fun unpair() {
        repository.unpair()
        pairing.value = null
        syncReport.value = null
        message.value = "Emparejamiento olvidado. Se conservan el catálogo y lo descargado; el catálogo se renueva al emparejar de nuevo."
    }

    fun dismissMessage() {
        message.value = null
    }

    /** Ejecuta `block` marcando «ocupado». Lo que devuelve es el aviso que se queda hasta «Cerrar» (errores…); `null` = ya avisó el propio bloque. */
    private fun launchBusy(block: suspend () -> String?) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            val text = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                friendly(e)
            } finally {
                busy.value = false
            }
            if (text != null) message.value = text
        }
    }

    private fun friendly(e: Exception): String = when (e) {
        is SyncHttpException -> when (e.status) {
            401 -> "El escritorio no reconoce este móvil. Vuelve a emparejar."
            403 -> "Código de emparejamiento incorrecto o caducado. Genera uno nuevo (Intro en el escritorio)."
            else -> "El escritorio respondió: ${e.message}"
        }
        is SSLException -> "El certificado del escritorio no es el que se fijó al emparejar. Pasa si el servidor usa otra " +
            "carpeta de datos, se borró su carpeta «sync» o es otro equipo. Si es tu escritorio: pulsa «Olvidar» y " +
            "empareja de nuevo con la URL que muestra ahora el servidor. Detalle: ${e.message}"
        is ConnectException -> "No se pudo conectar. ¿Está corriendo `sonoteca sync-serve`? " +
            "Por USB, ¿ejecutaste `adb reverse`? Por Wi-Fi, ¿están en la misma red?"
        is SocketTimeoutException -> "El escritorio tardó demasiado en responder."
        is UnknownHostException -> "No se encuentra el equipo ${(e.message ?: "")}. Revisa la dirección."
        is IOException -> "Se cortó la conexión con el escritorio. Mira la consola de `sonoteca sync-serve`: " +
            "si hubo un error interno, ahí está la traza. Detalle: ${e.message}"
        is IllegalArgumentException -> e.message ?: "Datos inválidos."
        else -> "Error inesperado: ${e.javaClass.simpleName}: ${e.message}"
    }
}

private const val KEY_GRID = "grid"

/** Cuánto dura un aviso breve (p. ej. «sonará a continuación») antes de ocultarse solo. */
private const val BRIEF_MESSAGE_MS = 4_000L

/** Archivos de `Music/Sonoteca` que hay que borrar con el permiso del sistema (`uris`) y las pistas a las que corresponden (`uuids`). */
class DeleteRequest(val uris: List<Uri>, val uuids: List<String>)
