package io.github.pulidovpe.sonoteca.artists

import android.content.Context
import java.io.File

/**
 * Las fichas bajadas, en `files/artist-info/<clave>.<revisión>.json` (el JSON tal como lo manda el servidor). No usa Room: sin migración.
 * Se escribe a un `.tmp` y se renombra, para no dejar nunca un archivo a medias.
 */
class ArtistInfoStore(context: Context) {
    private val dir = File(context.filesDir, "artist-info")

    private fun files(): List<File> = dir.listFiles().orEmpty().toList()

    /** `clave` -> revisión guardada (sale de los nombres de archivo, sin leerlos). */
    fun revs(): Map<String, String> = files().mapNotNull { ArtistFiles.parse(it.name) }.toMap()

    /** Guarda la ficha y borra cualquier revisión anterior del mismo artista. `false` si no se pudo. */
    fun save(key: String, rev: String, json: String): Boolean {
        val name = ArtistFiles.name(key, rev) ?: return false
        dir.mkdirs()
        val target = File(dir, name)
        val temp = File(dir, "$name.tmp")
        temp.writeText(json, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            temp.delete()
            return false
        }
        files().filter { it != target && ArtistFiles.parse(it.name)?.first == key }.forEach { it.delete() }
        return true
    }

    fun delete(key: String) {
        files().filter { ArtistFiles.parse(it.name)?.first == key }.forEach { it.delete() }
    }

    /** La ficha guardada de un artista (por el nombre del artista de álbum), o `null` si no hay o no se puede leer. */
    fun read(artistName: String): ArtistInfo? {
        val key = ArtistFiles.key(artistName)
        val file = files().firstOrNull { ArtistFiles.parse(it.name)?.first == key } ?: return null
        return ArtistInfoParser.parse(file.readText(Charsets.UTF_8))
    }
}
