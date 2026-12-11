package io.github.pulidovpe.sonoteca.lyrics

/**
 * Nombre de los archivos de letras: `<uuid>.<revisión>.json`. Llevar la revisión en el nombre permite saber qué hay guardado
 * con solo listar la carpeta (sin leer ni interpretar cada archivo), y rechaza nombres raros (nada de rutas).
 */
object LyricsFiles {
    private val UUID = Regex("^[0-9a-fA-F-]{8,64}$")
    private val REV = Regex("^[0-9a-fA-F]{1,32}$")

    fun name(uuid: String, rev: String): String? = if (UUID.matches(uuid) && REV.matches(rev)) "$uuid.$rev.json" else null

    /** `(uuid, revisión)` de un nombre de archivo, o `null` si no es un archivo de letra válido (p. ej. un `.tmp`). */
    fun parse(fileName: String): Pair<String, String>? {
        if (!fileName.endsWith(".json")) return null
        val parts = fileName.removeSuffix(".json").split(".")
        if (parts.size != 2) return null
        return if (UUID.matches(parts[0]) && REV.matches(parts[1])) parts[0] to parts[1] else null
    }
}
