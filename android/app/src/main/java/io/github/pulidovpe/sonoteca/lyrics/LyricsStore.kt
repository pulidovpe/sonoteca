package io.github.pulidovpe.sonoteca.lyrics

import android.content.Context
import java.io.File

/**
 * Las letras bajadas, en `files/lyrics/<uuid>.<revisión>.json` (el JSON tal como lo manda el servidor). No usa Room: así no hay
 * migración de la base de datos. Se escribe a un `.tmp` y se renombra, para no dejar nunca un archivo a medias.
 */
class LyricsStore(context: Context) {
    private val dir = File(context.filesDir, "lyrics")

    private fun files(): List<File> = dir.listFiles().orEmpty().toList()

    /** `uuid` -> revisión guardada (sale de los nombres de archivo, sin leerlos). */
    fun revs(): Map<String, String> = files().mapNotNull { LyricsFiles.parse(it.name) }.toMap()

    /** Guarda la letra y borra cualquier revisión anterior de la misma pista. `false` si no se pudo. */
    fun save(uuid: String, rev: String, json: String): Boolean {
        val name = LyricsFiles.name(uuid, rev) ?: return false
        dir.mkdirs()
        val target = File(dir, name)
        val temp = File(dir, "$name.tmp")
        temp.writeText(json, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            temp.delete()
            return false
        }
        files().filter { it != target && LyricsFiles.parse(it.name)?.first == uuid }.forEach { it.delete() }
        return true
    }

    fun delete(uuid: String) {
        files().filter { LyricsFiles.parse(it.name)?.first == uuid }.forEach { it.delete() }
    }

    /** La letra guardada de una pista, o `null` si no hay o no se puede leer. */
    fun read(uuid: String): Lyrics? {
        val file = files().firstOrNull { LyricsFiles.parse(it.name)?.first == uuid } ?: return null
        return LyricsParser.parse(file.readText(Charsets.UTF_8))
    }
}
