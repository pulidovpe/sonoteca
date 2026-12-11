package io.github.pulidovpe.sonoteca.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pulidovpe.sonoteca.cover.CoverKeys
import io.github.pulidovpe.sonoteca.cover.CoverLoader
import io.github.pulidovpe.sonoteca.lyrics.Lyrics
import io.github.pulidovpe.sonoteca.lyrics.LyricsLookup
import io.github.pulidovpe.sonoteca.playback.PlaybackModes
import io.github.pulidovpe.sonoteca.playback.PlaybackQueue
import io.github.pulidovpe.sonoteca.playback.PlayerUi
import io.github.pulidovpe.sonoteca.playback.QueueItem

/** Portada de la pista de la cola (la de su álbum; sin imagen, la «cajita» de color plano). */
@Composable
fun PlayerCover(covers: CoverLoader, item: QueueItem?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    if (item == null) {
        // nada suena: la «cajita» de color plano (sin pedir ninguna imagen)
        Box(modifier = modifier.clip(shape).background(Neon.placeholder))
    } else {
        CoverThumb(
            covers,
            CoverKeys.forTrack(item.albumArtist, item.album, item.uuid),
            item.uuid,
            artist = false,
            modifier = modifier,
            shape = shape,
        )
    }
}

@Composable
private fun PlayPauseButton(isPlaying: Boolean, size: Dp, iconSize: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(Neon.playGradient)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = if (isPlaying) "Pausar" else "Reproducir" },
        contentAlignment = Alignment.Center,
    ) {
        PathIcon(if (isPlaying) NeonIcons.PAUSE else NeonIcons.PLAY, size = iconSize, tint = Neon.textOnAccent)
    }
}

/**
 * Mini reproductor delgado (una fila): portada, título y artista, siguiente, reproducir/pausar y una línea fina de progreso.
 * Está SIEMPRE visible: sin nada en la cola muestra «Nada suena» y los controles apagados. Tocarlo (si suena algo) abre el reproductor ampliado.
 */
@Composable
fun MiniPlayerBar(
    state: PlayerUi,
    covers: CoverLoader,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
) {
    val duration = state.durationMs.coerceAtLeast(1L)
    val fraction = (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val error = state.error
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(enabled = state.hasItem, onClick = onOpen),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlayerCover(covers, state.current, modifier = Modifier.size(44.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (state.hasItem) state.title.ifEmpty { "(sin título)" } else "Nada suena",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!state.hasItem) {
                        Text("Elige una pista", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else if (error != null) {
                        Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else if (state.artist.isNotEmpty()) {
                        Text(state.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onNext, enabled = state.hasNext) { PathIcon(NeonIcons.NEXT, description = "Siguiente") }
                PlayPauseButton(state.isPlaying, size = 40.dp, iconSize = 22.dp, enabled = state.hasItem, onClick = onToggle)
            }
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(2.dp))
        }
    }
}

/**
 * Reproductor ampliado (hoja a pantalla completa): arriba el espacio de la portada, con el conmutador «Portada / Letras»
 * (las letras aún no existen en el móvil: «Letras» queda desactivado), y debajo título, progreso y controles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: PlayerUi,
    covers: CoverLoader,
    onDismiss: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onQueue: () -> Unit,
    loadLyrics: suspend (String) -> Lyrics?,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1L)
    val error = state.error
    // La letra (y sus traducciones) de la pista que suena, desde el archivo guardado en el teléfono. Se pide por pista: sin letra, «Letras» queda desactivado.
    val uuid = state.current?.uuid
    var lyrics by remember(uuid) { mutableStateOf<Lyrics?>(null) }
    LaunchedEffect(uuid) { lyrics = if (uuid == null) null else loadLyrics(uuid) }
    var showLyricsTab by rememberSaveable { mutableStateOf(false) }
    val shownLyrics = lyrics
    val lyricsVisible = showLyricsTab && shownLyrics != null
    // la traducción elegida se recuerda de una pista a otra
    var translationOn by rememberSaveable { mutableStateOf(true) }
    var translationLang by rememberSaveable { mutableStateOf("") }
    val pickedTranslation = if (shownLyrics != null) LyricsLookup.pickTranslation(shownLyrics.translations, translationOn, translationLang) else null
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !lyricsVisible, onClick = { showLyricsTab = false }, label = { Text("Portada") })
                FilterChip(selected = lyricsVisible, onClick = { showLyricsTab = true }, enabled = shownLyrics != null, label = { Text("Letras") })
            }
            if (lyricsVisible && shownLyrics != null) {
                if (shownLyrics.translations.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        shownLyrics.translations.forEach { translation ->
                            val selected = pickedTranslation?.lang == translation.lang
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (selected) {
                                        translationOn = false
                                    } else {
                                        translationOn = true
                                        translationLang = translation.lang
                                    }
                                },
                                label = { Text("Traducción · ${translation.lang}", maxLines = 1) },
                            )
                        }
                    }
                }
                LyricsView(
                    lyrics = shownLyrics,
                    translation = pickedTranslation,
                    positionMs = state.positionMs,
                    onSeek = onSeek,
                    modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().height(340.dp),
                )
            } else {
                PlayerCover(
                    covers,
                    state.current,
                    modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f),
                    shape = RoundedCornerShape(16.dp),
                )
            }
            Text(
                state.title.ifEmpty { "(sin título)" },
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.artist.isNotEmpty()) {
                Text(state.artist, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            Slider(
                value = dragging ?: state.positionMs.coerceIn(0L, duration).toFloat(),
                onValueChange = { dragging = it },
                onValueChangeFinished = {
                    dragging?.let { onSeek(it.toLong()) }
                    dragging = null
                },
                valueRange = 0f..duration.toFloat(),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(PlaybackQueue.formatTime((dragging ?: state.positionMs.toFloat()).toLong()), style = MaterialTheme.typography.bodySmall)
                Text(PlaybackQueue.formatTime(state.durationMs), style = MaterialTheme.typography.bodySmall)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious) { PathIcon(NeonIcons.PREV, description = "Anterior") }
                PlayPauseButton(state.isPlaying, size = 64.dp, iconSize = 32.dp, onClick = onToggle)
                IconButton(onClick = onNext, enabled = state.hasNext) { PathIcon(NeonIcons.NEXT, description = "Siguiente") }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = state.shuffle, onClick = onShuffle, label = { Text("Aleatorio", maxLines = 1) })
                FilterChip(
                    selected = state.repeatMode != PlaybackModes.REPEAT_OFF,
                    onClick = onRepeat,
                    label = { Text(PlaybackModes.repeatLabel(state.repeatMode), maxLines = 1) },
                )
                AssistChip(onClick = onQueue, label = { Text("Cola (${state.queue.size})", maxLines = 1) })
            }
        }
    }
}
