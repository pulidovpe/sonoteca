package io.github.pulidovpe.sonoteca.net

import io.github.pulidovpe.sonoteca.download.RemoteFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection

private const val MAX_IMAGE_BYTES = 12L * 1024 * 1024   // una portada más grande que esto no se descarga

/** Error devuelto por el servidor (código HTTP + mensaje del escritorio). */
class SyncHttpException(val status: Int, message: String) : IOException(message)

data class PairResult(val token: String, val fingerprint: String)

/** Una reproducción para subir (docs/SYNC.md, «Estadísticas»). */
data class PlayEvent(val id: String, val trackUuid: String, val playedAt: String)

/** Respuesta del escritorio: nuevas, repetidas (ya contadas) y cuántas no se pudieron aplicar (pista desconocida o evento inválido). */
data class PlaysResult(val accepted: Int, val duplicates: Int, val unknown: Int, val invalid: Int)

/**
 * Cliente del protocolo de docs/SYNC.md. Bloqueante: llamar siempre fuera del hilo principal.
 * La confianza se decide SOLO por la huella del certificado (no hay validación de nombre de host: por USB el host es
 * `localhost` y por Wi-Fi una IP).
 */
class SyncApi(
    private val host: String,
    private val port: Int,
    private val fingerprint: String,
    private val token: String? = null,
) {
    fun pair(deviceId: String, deviceName: String, code: String): PairResult {
        val body = JSONObject().put("code", code).put("device_id", deviceId).put("device_name", deviceName)
        val response = JSONObject(request("POST", "/v1/pair", body))
        return PairResult(response.getString("token"), response.getString("fingerprint"))
    }

    /** Sube un lote de reproducciones (idempotente por id: reenviar no cuenta dos veces). */
    fun plays(events: List<PlayEvent>): PlaysResult {
        val list = JSONArray()
        events.forEach { list.put(JSONObject().put("id", it.id).put("track_uuid", it.trackUuid).put("played_at", it.playedAt)) }
        val response = JSONObject(request("POST", "/v1/plays", JSONObject().put("events", list)))
        return PlaysResult(
            accepted = response.optInt("accepted"),
            duplicates = response.optInt("duplicates"),
            unknown = response.optJSONArray("unknown")?.length() ?: 0,
            invalid = response.optJSONArray("invalid")?.length() ?: 0,
        )
    }

    /**
     * Imagen para miniaturas: la portada del álbum de la pista o, con `artist = true`, la imagen del artista de álbum
     * (su foto o la portada de uno de sus álbumes, como en el escritorio). `null` si el escritorio no tiene ninguna.
     */
    fun image(trackUuid: String, artist: Boolean): ByteArray? {
        val connection = open("GET", "/v1/tracks/$trackUuid/" + if (artist) "artist" else "cover")
        connection.setRequestProperty("Accept-Encoding", "identity")
        try {
            val status = connection.responseCode
            if (status == 404) return null
            if (status !in 200..299) {
                val text = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw SyncHttpException(status, errorMessage(text, status))
            }
            if (connection.contentLengthLong > MAX_IMAGE_BYTES) return null
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    fun manifest(): Manifest = parseManifest(request("GET", "/v1/manifest", null))

    /** La ficha (biografía) del artista de álbum de la pista tal como la manda el servidor (JSON, docs/SYNC.md); `null` si no tiene (404). */
    fun artistInfo(trackUuid: String): String? =
        try {
            request("GET", "/v1/tracks/$trackUuid/artist-info", null)
        } catch (e: SyncHttpException) {
            if (e.status == 404) null else throw e
        }

    /** La letra de la pista tal como la manda el servidor (JSON, docs/SYNC.md); `null` si no tiene letra (404). */
    fun lyrics(trackUuid: String): String? =
        try {
            request("GET", "/v1/tracks/$trackUuid/lyrics", null)
        } catch (e: SyncHttpException) {
            if (e.status == 404) null else throw e
        }

    /** Abre el audio de una pista (desde `offset` si > 0). Quien la use debe cerrar el `RemoteFile`. */
    fun openFile(uuid: String, offset: Long): RemoteFile {
        val connection = open("GET", "/v1/tracks/$uuid/file")
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val text = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw SyncHttpException(status, errorMessage(text, status))
            }
            return RemoteFile(
                status = status,
                contentRange = connection.getHeaderField("Content-Range"),
                hash = connection.getHeaderField("X-Sonoteca-Hash"),
                body = connection.inputStream,
                onClose = { connection.disconnect() },
            )
        } catch (e: IOException) {
            connection.disconnect()
            throw e
        }
    }

    private fun open(method: String, path: String): HttpsURLConnection {
        val url = URI("https", null, host, port, path, null, null).toURL()
        val connection = url.openConnection() as HttpsURLConnection
        connection.sslSocketFactory = PinnedTls.socketFactory(fingerprint)
        connection.hostnameVerifier = HostnameVerifier { _, _ -> true }   // ver nota de la clase
        connection.requestMethod = method
        connection.connectTimeout = 10_000
        connection.readTimeout = 60_000
        token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
        return connection
    }

    private fun request(method: String, path: String, body: JSONObject?): String {
        val connection = open(method, path)
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw SyncHttpException(status, errorMessage(text, status))
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun errorMessage(text: String, status: Int): String =
        try {
            JSONObject(text).optString("error", "Error HTTP $status")
        } catch (e: Exception) {
            "Error HTTP $status"
        }
}
