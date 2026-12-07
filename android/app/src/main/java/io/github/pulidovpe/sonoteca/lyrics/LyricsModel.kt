package io.github.pulidovpe.sonoteca.lyrics

import org.json.JSONException
import org.json.JSONObject

/** Una línea de la letra. `timeMs` es el instante en que empieza, o -1 si la letra no está sincronizada. */
data class LyricLine(val timeMs: Long, val text: String)

/** Una traducción, alineada línea por línea con `Lyrics.lines` (mismo número de líneas). */
data class LyricTranslation(val lang: String, val provider: String, val lines: List<String>)

data class Lyrics(
    val synced: Boolean,
    val language: String,
    /** Huella de la letra y sus traducciones: la misma que el manifiesto anuncia como `lyrics_rev`. */
    val rev: String,
    val lines: List<LyricLine>,
    val translations: List<LyricTranslation>,
)

/**
 * Lee la respuesta de `GET /v1/tracks/{uuid}/lyrics` (docs/SYNC.md, «Letras y traducciones»). El servidor ya manda las líneas
 * armadas y las traducciones alineadas: aquí no se interpreta ningún LRC.
 */
object LyricsParser {
    /** `null` si el JSON no es válido o viene de un servidor anterior a 1.0.29 (sin `lines` ni `rev`). */
    fun parse(json: String): Lyrics? {
        try {
            val root = JSONObject(json)
            if (root.isNull("lines") || root.isNull("rev")) return null
            val linesJson = root.getJSONArray("lines")
            val lines = List(linesJson.length()) { i ->
                val line = linesJson.getJSONObject(i)
                LyricLine(line.getLong("t"), if (line.isNull("text")) "" else line.getString("text"))
            }
            val translations = mutableListOf<LyricTranslation>()
            val translationsJson = root.optJSONArray("translations")
            if (translationsJson != null) {
                for (i in 0 until translationsJson.length()) {
                    val item = translationsJson.getJSONObject(i)
                    val array = item.getJSONArray("lines")
                    val translated = List(array.length()) { j -> if (array.isNull(j)) "" else array.getString(j) }
                    // una traducción que no encaja línea a línea no se usa (el servidor ya las filtra; esto es una defensa)
                    if (translated.size == lines.size) {
                        translations.add(
                            LyricTranslation(
                                lang = if (item.isNull("lang")) "" else item.getString("lang"),
                                provider = if (item.isNull("provider")) "" else item.getString("provider"),
                                lines = translated,
                            ),
                        )
                    }
                }
            }
            return Lyrics(
                synced = !root.isNull("synced") && root.getBoolean("synced"),
                language = if (root.isNull("language")) "" else root.getString("language"),
                rev = root.getString("rev"),
                lines = lines,
                translations = translations,
            )
        } catch (e: JSONException) {
            return null
        }
    }
}
