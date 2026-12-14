package io.github.pulidovpe.sonoteca.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.pulidovpe.sonoteca.artists.ArtistInfo
import io.github.pulidovpe.sonoteca.artists.ArtistText
import io.github.pulidovpe.sonoteca.cover.CoverKeys
import io.github.pulidovpe.sonoteca.cover.CoverLoader

/**
 * Cabecera de la vista de un artista: su foto grande (o, si el escritorio no tiene foto, la portada de un álbum suyo, como en el
 * resto de la app) y su biografía, plegada con «Leer más» si es larga, con la fuente y su enlace. La biografía sale del archivo
 * guardado en el teléfono: si el escritorio no la tenía, dice «Sin biografía».
 */
@Composable
fun ArtistHeader(
    name: String,
    sampleUuid: String,
    covers: CoverLoader,
    loadInfo: suspend (String) -> ArtistInfo?,
    modifier: Modifier = Modifier,
) {
    var info by remember(name) { mutableStateOf<ArtistInfo?>(null) }
    var loaded by remember(name) { mutableStateOf(false) }
    LaunchedEffect(name) {
        info = loadInfo(name)
        loaded = true
    }
    var expanded by rememberSaveable(name) { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CoverThumb(
            covers,
            CoverKeys.large(CoverKeys.artist(name)),
            sampleUuid,
            artist = true,
            modifier = Modifier.fillMaxWidth().height(220.dp),
            shape = RoundedCornerShape(16.dp),
            maxPx = CoverLoader.LARGE_PX,
            square = false,
        )
        val shown = info
        if (shown != null) {
            val long = ArtistText.isLong(shown.bio)
            Text(
                shown.bio,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded || !long) Int.MAX_VALUE else COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
            )
            if (long) {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Leer menos" else "Leer más") }
            }
            val label = ArtistText.sourceLabel(shown.source, shown.lang)
            if (label != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fuente: $label", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (shown.url.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                try {
                                    uriHandler.openUri(shown.url)
                                } catch (e: Exception) {
                                    // sin navegador a mano: no pasa nada
                                }
                            },
                        ) { Text("Abrir") }
                    }
                }
            }
        } else if (loaded) {
            Text("Sin biografía.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val COLLAPSED_LINES = 5
