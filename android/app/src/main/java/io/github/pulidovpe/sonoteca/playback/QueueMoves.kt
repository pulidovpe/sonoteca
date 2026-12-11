package io.github.pulidovpe.sonoteca.playback

/**
 * Movimientos de la cola de reproducción (lógica pura, sin Android: se prueba en la JVM).
 * Las posiciones son índices de la cola; `to` es el índice que tendrá la pista DESPUÉS de moverla (como `Player.moveMediaItem`).
 */
object QueueMoves {
    /** A dónde mover la pista `from` para que suene justo después de la actual; `null` si ya lo está o si es la que suena. */
    fun playNextTarget(from: Int, current: Int, size: Int): Int? {
        if (from !in 0 until size || current !in 0 until size || from == current) return null
        val to = if (from > current) current + 1 else current
        return if (to == from) null else to
    }

    /** A dónde mover la pista `from` para dejarla al final; `null` si ya es la última. */
    fun endTarget(from: Int, size: Int): Int? = if (from !in 0 until size || from == size - 1) null else size - 1

    /**
     * Posiciones (de mayor a menor, para poder quitarlas una a una sin que se muevan las demás) de las pistas de la cola que ya
     * no están en `keep`: p. ej. las que se borraron del teléfono.
     */
    fun indicesNotIn(queue: List<String>, keep: Set<String>): List<Int> = queue.indices.filter { queue[it] !in keep }.sortedDescending()

    /** Copia de la lista con el elemento de `from` puesto en `to`; fuera de rango o sin cambio, devuelve la misma lista. */
    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }
}
