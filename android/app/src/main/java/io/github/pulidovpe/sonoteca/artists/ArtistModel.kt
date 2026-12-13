package io.github.pulidovpe.sonoteca.artists

import org.json.JSONException
import org.json.JSONObject

/**
 * La ficha de un artista: su biografía y de dónde salió. `source`, `url` y `lang` pueden venir vacíos; quien la muestre debe citar la
 * fuente (los textos de Wikipedia son CC BY-SA).
 */
data class ArtistInfo(val name: String, val bio: String, val source: String, val url: String, val lang: String, val rev: String)

/** Lee la respuesta de `GET /v1/tracks/{uuid}/artist-info` (docs/SYNC.md, «Ficha del artista»). */
object ArtistInfoParser {
    /** `null` si el JSON no es válido o no trae biografía ni `rev`. */
    fun parse(json: String): ArtistInfo? {
        try {
            val root = JSONObject(json)
            if (root.isNull("bio") || root.isNull("rev")) return null
            val bio = root.getString("bio").trim()
            if (bio.isEmpty()) return null
            return ArtistInfo(
                name = text(root, "name"),
                bio = bio,
                source = text(root, "bio_source"),
                url = text(root, "bio_url"),
                lang = text(root, "bio_lang"),
                rev = root.getString("rev"),
            )
        } catch (e: JSONException) {
            return null
        }
    }

    private fun text(root: JSONObject, key: String): String = if (root.isNull(key)) "" else root.getString(key)
}
