package io.github.pulidovpe.sonoteca.cover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.pulidovpe.sonoteca.PairingStore
import io.github.pulidovpe.sonoteca.net.SyncApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Miniaturas de portadas de álbumes y de imágenes de artistas. Se piden al escritorio SOLO cuando se ven, se reducen a 320 px
 * (recorte cuadrado) y se guardan en `files/covers`, así que después se ven sin conexión. Si el escritorio no tiene imagen, se
 * recuerda 24 h (`.none`) y la interfaz enseña la «cajita» de color plano, como el escritorio. Sin emparejamiento solo se usa lo guardado.
 */
class CoverLoader(context: Context, private val store: PairingStore) {
    private val dir = File(context.filesDir, "covers").apply { mkdirs() }
    private val memory = object : LruCache<String, ImageBitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val gate = Semaphore(PARALLEL_DOWNLOADS)

    /** Lo que ya está en memoria (para que una fila que reaparece al desplazar no parpadee). */
    fun cached(key: String): ImageBitmap? = memory.get(key)

    /** `null` = no hay imagen (o no se pudo conseguir ahora: sin escritorio al alcance). `sampleUuid` es una pista del álbum/artista. */
    suspend fun load(key: String, sampleUuid: String, artist: Boolean, maxPx: Int = THUMB_PX, square: Boolean = true): ImageBitmap? =
        withContext(Dispatchers.IO) {
            memory.get(key) ?: fromDisk(key) ?: fromServer(key, sampleUuid, artist, maxPx, square)
        }

    private fun fromDisk(key: String): ImageBitmap? {
        val file = File(dir, "$key.jpg")
        if (!file.isFile) return null
        val image = BitmapFactory.decodeFile(file.path)?.asImageBitmap()
        if (image == null) file.delete() else memory.put(key, image)   // archivo dañado: se vuelve a pedir
        return image
    }

    private suspend fun fromServer(key: String, sampleUuid: String, artist: Boolean, maxPx: Int, square: Boolean): ImageBitmap? {
        val marker = File(dir, "$key.none")
        if (marker.isFile && !CoverKeys.markerExpired(System.currentTimeMillis() - marker.lastModified())) return null
        val pairing = store.load() ?: return null
        return gate.withPermit {
            fromDisk(key) ?: try {   // otra petición pudo bajarla mientras esperaba su turno
                val bytes = SyncApi(pairing.host, pairing.port, pairing.fingerprint, pairing.token).image(sampleUuid, artist)
                if (bytes == null) {
                    marker.writeText("")   // el escritorio no tiene imagen: no se vuelve a preguntar hasta que caduque
                    null
                } else {
                    saveImage(bytes, File(dir, "$key.jpg"), maxPx, square)
                    marker.delete()
                    fromDisk(key)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null   // sin escritorio al alcance o imagen ilegible: no se guarda nada y se reintenta la próxima vez
            }
        }
    }

    /**
     * Decodifica reducida, escala para que el lado mayor no pase de `maxPx` y guarda como JPEG (escritura atómica). Con `square`
     * (miniaturas) recorta antes al cuadrado centrado; sin él (la foto grande del artista) conserva las proporciones.
     */
    private fun saveImage(bytes: ByteArray, target: File, maxPx: Int, square: Boolean) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("imagen no válida")
        val options = BitmapFactory.Options().apply { inSampleSize = CoverKeys.sampleSize(bounds.outWidth, bounds.outHeight, maxPx) }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: throw IOException("imagen ilegible")
        val cropped = if (square) {
            val side = minOf(decoded.width, decoded.height)
            Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
        } else {
            decoded
        }
        val longest = maxOf(cropped.width, cropped.height)
        val scaled = if (longest > maxPx) {
            val factor = maxPx.toFloat() / longest
            Bitmap.createScaledBitmap(cropped, (cropped.width * factor).toInt().coerceAtLeast(1), (cropped.height * factor).toInt().coerceAtLeast(1), true)
        } else {
            cropped
        }
        val temp = File(target.parentFile, target.name + ".tmp")
        temp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        if (!temp.renameTo(target)) {
            temp.delete()
            throw IOException("no se pudo guardar la imagen")
        }
    }

    companion object {
        /** Lado de las miniaturas (recortadas al cuadrado). */
        const val THUMB_PX = 320

        /** Lado mayor de la foto grande de un artista (sin recortar). */
        const val LARGE_PX = 1000

        private const val JPEG_QUALITY = 85
        private const val MEMORY_BYTES = 24 * 1024 * 1024
        private const val PARALLEL_DOWNLOADS = 4
    }
}
