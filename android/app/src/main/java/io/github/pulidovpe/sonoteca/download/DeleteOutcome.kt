package io.github.pulidovpe.sonoteca.download

/** Una descarga que Android no deja borrar a esta instalación (el archivo no es suyo): hay que pedir permiso al sistema. */
data class BlockedFile(val uuid: String, val uri: String)

/**
 * Resultado de borrar lo descargado de una selección. `blocked`: los que necesitan el permiso del sistema (no cuentan como
 * fallos todavía); `failed`, los que fallaron por otra causa, con el motivo del primero en `firstError`.
 */
data class DeleteOutcome(val deleted: Int, val failed: Int, val blocked: List<BlockedFile>, val firstError: String?)
