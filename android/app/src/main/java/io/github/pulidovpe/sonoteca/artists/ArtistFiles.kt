package io.github.pulidovpe.sonoteca.artists

import io.github.pulidovpe.sonoteca.cover.CoverKeys

/**
 * Nombre de los archivos de fichas de artista: `<clave>.<revisión>.json`, con la clave = SHA-1 del nombre del artista de álbum (el
 * mismo con el que ya se guardan sus imágenes). La revisión va en el nombre para saber qué hay guardado sin leer los archivos, y el
 * nombre del artista nunca llega al sistema de archivos (nada de rutas ni caracteres raros).
 */
object ArtistFiles {
    private val KEY = Regex("^[0-9a-f]{40}$")
    private val REV = Regex("^[0-9a-fA-F]{1,32}$")

    fun key(artistName: String): String = CoverKeys.artist(artistName).removePrefix("ar-")

    fun name(key: String, rev: String): String? = if (KEY.matches(key) && REV.matches(rev)) "$key.$rev.json" else null

    /** `(clave, revisión)` de un nombre de archivo, o `null` si no es una ficha válida (p. ej. un `.tmp`). */
    fun parse(fileName: String): Pair<String, String>? {
        if (!fileName.endsWith(".json")) return null
        val parts = fileName.removeSuffix(".json").split(".")
        if (parts.size != 2) return null
        return if (KEY.matches(parts[0]) && REV.matches(parts[1])) parts[0] to parts[1] else null
    }
}
