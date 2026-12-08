package io.github.pulidovpe.sonoteca.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.pulidovpe.sonoteca.lyrics.LyricTranslation
import io.github.pulidovpe.sonoteca.lyrics.Lyrics
import io.github.pulidovpe.sonoteca.lyrics.LyricsLookup

/**
 * La letra de la pista que suena. Si está sincronizada, la línea que suena va resaltada y la lista se desplaza sola cuando cambia
 * de línea (si la persona se desplaza a mano, se vuelve a colocar en la siguiente línea); tocar una línea lleva la canción a ese
 * punto. Con traducción, cada línea lleva debajo la suya, en letra más pequeña y apagada.
 */
@Composable
fun LyricsView(
    lyrics: Lyrics,
    translation: LyricTranslation?,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = if (lyrics.synced) LyricsLookup.currentIndex(lyrics.lines, positionMs) else -1
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) listState.animateScrollToItem((current - 2).coerceAtLeast(0))
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val isCurrent = index == current
            val canSeek = lyrics.synced && line.timeMs >= 0
            Column(
                modifier = Modifier.fillMaxWidth().then(if (canSeek) Modifier.clickable { onSeek(line.timeMs) } else Modifier),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    line.text.ifEmpty { "♪" },
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                )
                val translated = translation?.lines?.getOrNull(index).orEmpty()
                if (translated.isNotEmpty()) {
                    Text(
                        translated,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
