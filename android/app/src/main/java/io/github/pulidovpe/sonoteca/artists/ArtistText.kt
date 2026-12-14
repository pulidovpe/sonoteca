package io.github.pulidovpe.sonoteca.artists

/** Textos de la ficha de un artista (lógica pura, sin Android: se prueba en la JVM). */
object ArtistText {
    /** A partir de cuántos caracteres una biografía se muestra plegada, con «Leer más». */
    const val LONG_BIO_CHARS = 280

    fun isLong(bio: String): Boolean = bio.length > LONG_BIO_CHARS

    /** «Wikipedia (es)», o solo «Wikipedia» sin idioma; `null` si no se conoce la fuente. */
    fun sourceLabel(source: String, lang: String): String? {
        val trimmed = source.trim()
        if (trimmed.isEmpty()) return null
        val name = if (trimmed.equals("wikipedia", ignoreCase = true)) "Wikipedia" else trimmed.replaceFirstChar { it.uppercase() }
        val language = lang.trim()
        return if (language.isEmpty()) name else "$name ($language)"
    }
}
