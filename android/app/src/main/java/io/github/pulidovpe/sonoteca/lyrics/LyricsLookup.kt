package io.github.pulidovpe.sonoteca.lyrics

/** Qué línea suena y qué traducción se ve (lógica pura, sin Android: se prueba en la JVM). */
object LyricsLookup {
    /**
     * Índice de la línea que suena en `positionMs`: la última cuyo inicio ya pasó. `-1` si aún no empezó la primera línea o si la
     * letra no está sincronizada (sin tiempos). Las líneas vienen ordenadas por tiempo, como las arma el escritorio.
     */
    fun currentIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty() || lines.first().timeMs < 0) return -1
        var low = 0
        var high = lines.size - 1
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }

    /** La traducción a mostrar: la del idioma elegido si existe y, si no, la primera; ninguna si está desactivada o no hay. */
    fun pickTranslation(translations: List<LyricTranslation>, enabled: Boolean, preferredLang: String): LyricTranslation? =
        if (!enabled) null else translations.firstOrNull { it.lang == preferredLang } ?: translations.firstOrNull()
}
