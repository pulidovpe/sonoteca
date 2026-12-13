package io.github.pulidovpe.sonoteca.download

/**
 * Textos con cantidades (resumen de sincronizar, plan de descarga, borrado…), con el singular bien dicho:
 * «1 pista», «Falta 1 de 12 pistas», «no se puede descargar». Lógica pura, sin Android: se prueba en la JVM.
 */
object SyncText {
    /** «1 pista» o «N pistas» (también «0 pistas»). */
    fun count(n: Int, one: String, many: String): String = if (n == 1) "1 $one" else "$n $many"

    /** `one` si `n` es 1; si no, `many`. */
    fun pick(n: Int, one: String, many: String): String = if (n == 1) one else many

    /** Resumen tras sincronizar el catálogo. */
    fun syncSummary(tracks: Int, playlists: Int, pendingHash: Int, missingFiles: Int, videoTracks: Int): String = buildString {
        append("${count(tracks, "pista", "pistas")} y ${count(playlists, "lista", "listas")} sincronizadas.")
        if (pendingHash > 0) {
            append(" El escritorio aún calcula la huella de ${count(pendingHash, "archivo", "archivos")}: ")
            append(pick(pendingHash, "esa pista ya se ve, pero no se puede", "esas pistas ya se ven, pero no se pueden"))
            append(" descargar todavía; sincroniza otra vez en unos segundos.")
        }
        if (missingFiles > 0) {
            append(" ${pick(missingFiles, "1 pista está", "$missingFiles pistas están")} en la biblioteca del escritorio pero su archivo no está en su disco ")
            append("(¿disco externo desconectado o archivos movidos?): ${pick(missingFiles, "no se puede", "no se pueden")} descargar.")
        }
        if (videoTracks > 0) {
            append(" ${pick(videoTracks, "El vídeo del escritorio no se sincroniza", "Los $videoTracks vídeos del escritorio no se sincronizan")} (solo audio).")
        }
    }

    /** Lo que se le dice a la persona antes de descargar una selección. */
    fun plan(
        totalTracks: Int,
        pendingCount: Int,
        pendingBytesText: String,
        replacing: Int,
        freeBytesText: String,
        fits: Boolean,
        notReady: Int,
        unavailable: Int,
    ): String = when {
        pendingCount == 0 && notReady == 0 && unavailable == 0 ->
            pick(totalTracks, "La pista ya está descargada.", "Las $totalTracks pistas ya están descargadas.")
        pendingCount == 0 -> buildString {
            append("No hay nada que descargar ahora.")
            if (notReady > 0) {
                append(" ${pick(notReady, "1 pista aún no está lista", "$notReady pistas aún no están listas")} en el escritorio ")
                append("(recalcula su huella): sincroniza otra vez en unos segundos.")
            }
            if (unavailable > 0) {
                append(" ${pick(unavailable, "1 pista no está", "$unavailable pistas no están")} en el disco del escritorio ")
                append("(¿disco externo desconectado o archivos movidos?).")
            }
        }
        else -> buildString {
            append("${pick(pendingCount, "Falta", "Faltan")} $pendingCount de ${count(totalTracks, "pista", "pistas")} ($pendingBytesText).")
            if (replacing > 0) {
                append(" $replacing ${pick(replacing, "cambió en el escritorio y se bajará", "cambiaron en el escritorio y se bajarán")} de nuevo.")
            }
            append("\nEspacio libre en el teléfono: $freeBytesText.")
            if (!fits) append("\nNo hay espacio suficiente (se deja un margen de 200 MB).")
            append("\n${pick(pendingCount, "Se guardará", "Se guardarán")} en Música/Sonoteca.")
            if (notReady > 0) {
                append("\n${pick(notReady, "1 pista más aún no está lista", "$notReady pistas más aún no están listas")} en el escritorio: ")
                append("sincroniza otra vez en unos segundos.")
            }
            if (unavailable > 0) {
                append("\n${pick(unavailable, "1 pista más no está", "$unavailable pistas más no están")} en el disco del escritorio y ")
                append("${pick(unavailable, "no se puede", "no se pueden")} descargar.")
            }
        }
    }

    /** Resultado de una descarga. */
    fun downloaded(ok: Int, bytesText: String, failed: Int, firstError: String?): String {
        val base = "${pick(ok, "Descargada 1 pista", "Descargadas $ok pistas")} ($bytesText)."
        return if (failed > 0) "$base ${pick(failed, "Falló 1", "Fallaron $failed")}: $firstError" else base
    }

    /** Resultado de borrar lo descargado; con el motivo del primer fallo si se conoce. */
    fun deleted(deleted: Int, failed: Int, firstError: String? = null): String =
        "${pick(deleted, "Borrada 1 pista", "Borradas $deleted pistas")} del teléfono." +
            if (failed > 0) {
                " ${pick(failed, "No se pudo borrar 1", "No se pudieron borrar $failed")}" + if (firstError != null) ": $firstError" else "."
            } else {
                ""
            }

    /** Android pidió permiso para borrar archivos que no son de esta instalación y la persona no lo concedió. */
    fun deleteCancelled(count: Int): String =
        "No se ${pick(count, "borró 1 pista", "borraron $count pistas")}: Android pidió tu permiso para borrar archivos de una instalación anterior y no se concedió."

    /** Descargas anotadas cuyo archivo ya no estaba en el teléfono (p. ej. borrado desde el gestor de archivos): se olvidan. */
    fun forgotten(n: Int): String =
        if (n > 0) " ${pick(n, "Se quitó 1 descarga cuyo archivo ya no estaba", "Se quitaron $n descargas cuyo archivo ya no estaba")} en el teléfono." else ""

    /** Pregunta de confirmación antes de borrar. */
    fun confirmDelete(count: Int, label: String): String =
        "${pick(count, "Se borrará 1 pista", "Se borrarán $count pistas")} de «$label» de Música/Sonoteca. Tu escritorio y tu catálogo no se tocan."

    /** Frase sobre las letras bajadas al sincronizar; vacía si no hubo novedades. */
    fun lyricsLine(saved: Int, failed: Int): String = buildString {
        if (saved > 0) append(" ${pick(saved, "Se guardó la letra de 1 pista.", "Se guardaron las letras de $saved pistas.")}")
        if (failed > 0) append(" No se pudo bajar la letra de ${count(failed, "pista", "pistas")}: se reintentará al sincronizar.")
    }

    /** Frase sobre las fichas de artista bajadas; vacía si no hubo novedades. */
    fun artistInfoLine(saved: Int, failed: Int): String = buildString {
        if (saved > 0) append(" ${pick(saved, "Se guardó la ficha de 1 artista.", "Se guardaron las fichas de $saved artistas.")}")
        if (failed > 0) append(" No se pudo bajar la ficha de ${count(failed, "artista", "artistas")}: se reintentará al sincronizar.")
    }

    /** Cuántas fichas de artista hay guardadas en el teléfono; vacía si ninguna. */
    fun artistInfoStored(n: Int): String = if (n > 0) " Fichas de artistas en el teléfono: $n." else ""

    /** Cuántas letras hay guardadas en el teléfono tras sincronizar; vacía si ninguna. */
    fun lyricsStored(n: Int): String = if (n > 0) " Letras en el teléfono: $n." else ""

    /** Reproducciones subidas al escritorio al sincronizar. */
    fun playsUploaded(n: Int): String = pick(n, "Subida 1 reproducción al escritorio.", "Subidas $n reproducciones al escritorio.")

    /** Reproducciones del teléfono que aún no se han enviado. */
    fun playsPending(n: Int): String =
        "${count(n, "reproducción", "reproducciones")} por subir al escritorio (se ${pick(n, "envía", "envían")} al conectar)."

    /** Aviso al poner varias pistas a continuación o al final de la cola. */
    fun queued(count: Int, label: String, next: Boolean): String =
        "${count(count, "pista", "pistas")} de «$label» " + if (next) {
            pick(count, "sonará a continuación.", "sonarán a continuación.")
        } else {
            pick(count, "se agregó al final de la cola.", "se agregaron al final de la cola.")
        }
}
