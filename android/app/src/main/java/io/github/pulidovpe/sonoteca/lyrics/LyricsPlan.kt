package io.github.pulidovpe.sonoteca.lyrics

/** Lo que el escritorio anuncia de la letra de una pista: si la tiene y su revisión (`null` = el servidor no la manda). */
data class LyricsWant(val hasLyrics: Boolean, val rev: String?)

/** Resultado de ponerse al día con las letras: cuántas se guardaron y de cuántas no se pudo bajar la letra. */
data class LyricsResult(val saved: Int = 0, val failed: Int = 0)

/** Qué letras hay que bajar y cuáles borrar (lógica pura, sin Android: se prueba en la JVM). */
object LyricsPlan {
    /**
     * Pistas cuya letra hay que (volver a) bajar. `wanted`: las pistas descargadas que aparecen en el manifiesto; `stored`: la
     * revisión que ya hay en el teléfono. Con revisión: se baja si no coincide (letra nueva, o traducida después de bajarla).
     * Sin revisión (servidor antiguo): solo si aún no hay letra guardada.
     */
    fun toFetch(wanted: Map<String, LyricsWant>, stored: Map<String, String>): List<String> =
        wanted.filter { (uuid, want) ->
            when {
                !want.hasLyrics -> false
                want.rev != null -> stored[uuid] != want.rev
                else -> uuid !in stored
            }
        }.keys.sorted()

    /**
     * Letras guardadas que sobran: las de pistas que ya no están descargadas y las de pistas cuya letra el escritorio quitó.
     * Una pista descargada que ya no aparece en el manifiesto conserva su letra (su audio sigue en el teléfono).
     */
    fun toDelete(downloaded: Set<String>, wanted: Map<String, LyricsWant>, stored: Map<String, String>): List<String> =
        stored.keys.filter { uuid -> uuid !in downloaded || wanted[uuid]?.hasLyrics == false }.sorted()
}
