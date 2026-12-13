package io.github.pulidovpe.sonoteca.artists

/**
 * Lo que se sabe de la ficha de un artista con música descargada. `sampleUuid`: una pista descargada suya (con ella se pide la ficha).
 * `rev`: la huella que el manifiesto anuncia (`null` = no tiene biografía). `known`: `false` si no se sabe qué anuncia el manifiesto
 * (p. ej. justo después de descargar, sin haber sincronizado).
 */
data class ArtistWant(val sampleUuid: String, val rev: String?, val known: Boolean)

/** Resultado de ponerse al día con las fichas: cuántas se guardaron y de cuántas no se pudo bajar. */
data class ArtistResult(val saved: Int = 0, val failed: Int = 0)

/** Qué fichas hay que bajar y cuáles borrar (lógica pura, sin Android: se prueba en la JVM). Las claves son `ArtistFiles.key(nombre)`. */
object ArtistPlan {
    /**
     * Artistas cuya ficha hay que (volver a) bajar. Si el manifiesto dice que no tienen biografía, ninguna. Si dice la huella, solo
     * cuando no coincide con la guardada (biografía nueva o cambiada). Si no se sabe (`known = false`), solo las que aún no están guardadas.
     */
    fun toFetch(wanted: Map<String, ArtistWant>, stored: Map<String, String>): List<String> =
        wanted.filter { (key, want) ->
            when {
                want.known && want.rev == null -> false
                want.known -> stored[key] != want.rev
                else -> key !in stored
            }
        }.keys.sorted()

    /**
     * Fichas guardadas que sobran: las de artistas que ya no tienen música descargada (`downloaded`) y las de artistas cuya biografía
     * el escritorio quitó (el manifiesto sabe de ellos y no anuncia huella).
     */
    fun toDelete(downloaded: Set<String>, wanted: Map<String, ArtistWant>, stored: Map<String, String>): List<String> =
        stored.keys.filter { key ->
            val want = wanted[key]
            key !in downloaded || (want != null && want.known && want.rev == null)
        }.sorted()
}
