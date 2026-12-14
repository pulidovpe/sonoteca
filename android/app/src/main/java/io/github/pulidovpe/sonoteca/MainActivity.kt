package io.github.pulidovpe.sonoteca

import android.Manifest
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.pulidovpe.sonoteca.db.AlbumRow
import io.github.pulidovpe.sonoteca.db.ArtistRow
import io.github.pulidovpe.sonoteca.db.PlayableTrack
import io.github.pulidovpe.sonoteca.db.PlaylistRow
import io.github.pulidovpe.sonoteca.download.DownloadPlan
import io.github.pulidovpe.sonoteca.download.DownloadProgress
import io.github.pulidovpe.sonoteca.download.SyncText
import io.github.pulidovpe.sonoteca.download.formatBytes
import io.github.pulidovpe.sonoteca.playback.PlaybackModes
import io.github.pulidovpe.sonoteca.playback.PlaybackQueue
import io.github.pulidovpe.sonoteca.playback.PlayerUi
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.pulidovpe.sonoteca.ui.Neon
import io.github.pulidovpe.sonoteca.ui.NeonIcons
import io.github.pulidovpe.sonoteca.ui.PathIcon
import io.github.pulidovpe.sonoteca.ui.SonotecaTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.ui.text.style.TextOverflow
import io.github.pulidovpe.sonoteca.cover.CoverKeys
import io.github.pulidovpe.sonoteca.cover.CoverLoader
import io.github.pulidovpe.sonoteca.ui.CoverThumb
import androidx.compose.foundation.layout.aspectRatio
import io.github.pulidovpe.sonoteca.db.CoverSample
import io.github.pulidovpe.sonoteca.ui.PlaylistCollage
import io.github.pulidovpe.sonoteca.ui.MiniPlayerBar
import io.github.pulidovpe.sonoteca.ui.NowPlayingSheet
import io.github.pulidovpe.sonoteca.ui.PlayerCover
import io.github.pulidovpe.sonoteca.artists.ArtistInfo
import io.github.pulidovpe.sonoteca.ui.ArtistHeader
import io.github.pulidovpe.sonoteca.ui.LibraryKeys
import io.github.pulidovpe.sonoteca.ui.ViewIcons
import io.github.pulidovpe.sonoteca.ui.VerifiedBadge
import androidx.activity.compose.BackHandler
import io.github.pulidovpe.sonoteca.download.TrackGroups
import io.github.pulidovpe.sonoteca.playback.QueueItem
import io.github.pulidovpe.sonoteca.playback.QueueMoves
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import io.github.pulidovpe.sonoteca.download.DownloadState

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    // Android 13+: sin este permiso la reproducción funciona, pero no se ve la notificación con los controles.
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Leer audio: sin este permiso Android oculta los archivos de Music/Sonoteca que dejó una instalación anterior (sin dueño).
    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun askAudioPermission() {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) audioPermission.launch(permission)
    }

    // Diálogo del sistema «¿Permitir que Sonoteca borre estos archivos?», para los que no son de esta instalación.
    private val deleteLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onDeleteRequestResult(result.resultCode == RESULT_OK)
    }

    private fun launchDeleteRequest(request: DeleteRequest) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            viewModel.onDeleteRequestResult(false)
            return
        }
        try {
            val sender = MediaStore.createDeleteRequest(contentResolver, request.uris).intentSender
            deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
        } catch (e: Exception) {
            viewModel.onDeleteRequestResult(false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // tema «Neón» siempre oscuro: barras del sistema transparentes con iconos claros
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            SonotecaTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SonotecaApp(viewModel, onBeforePlay = this::askNotificationPermission, onDeleteRequest = this::launchDeleteRequest)
                }
            }
        }
        askAudioPermission()
    }
}

/** Logo y nombre de la app, arriba de todas las pantallas. */
@Composable
private fun BrandHeader() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painter = painterResource(R.drawable.sonoteca_logo), contentDescription = "Logo de Sonoteca", modifier = Modifier.size(36.dp))
        Text("Sonoteca", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

/** Destinos de la barra de navegación inferior (iconos del escritorio). */
private enum class Dest(val label: String, val icon: String) {
    Library("Biblioteca", NeonIcons.ALBUM),
    Downloaded("Descargado", NeonIcons.HEADPHONES),
    Desktop("Escritorio", NeonIcons.DISPLAY),
}

@Composable
fun SonotecaApp(viewModel: MainViewModel, onBeforePlay: () -> Unit, onDeleteRequest: (DeleteRequest) -> Unit) {
    val pairing by viewModel.pairing.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    val syncReport by viewModel.syncReport.collectAsState()
    val deleteRequest by viewModel.deleteRequest.collectAsState()
    LaunchedEffect(deleteRequest) { deleteRequest?.let(onDeleteRequest) }
    val artists by viewModel.artists.collectAsState()
    val tracks by viewModel.trackCount.collectAsState()
    val playlists by viewModel.playlistCount.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val playlistRows by viewModel.playlistRows.collectAsState()
    val deleteAsk by viewModel.deleteAsk.collectAsState()
    val plan by viewModel.plan.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val playable by viewModel.playable.collectAsState()
    val pendingPlays by viewModel.pendingPlays.collectAsState()
    val gridView by viewModel.gridView.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    var showPair by rememberSaveable { mutableStateOf(false) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    // sub-pestaña de Descargado: 0 pistas, 1 artistas, 2 álbumes, 3 listas, 4 cola (la cola del reproductor)
    var downloadedSub by rememberSaveable { mutableStateOf(0) }
    // vista de canciones de un artista (1) o de un álbum (2) abierta desde el menú ⋮ de una pista; 0 = ninguna
    var detailKind by rememberSaveable { mutableStateOf(0) }
    var detailArtist by rememberSaveable { mutableStateOf("") }
    var detailAlbum by rememberSaveable { mutableStateOf("") }
    // si la cola se vacía, no debe quedar pendiente abrir el reproductor la próxima vez que suene algo
    LaunchedEffect(playerState.hasItem) {
        if (!playerState.hasItem) showPlayer = false
    }

    val hasCatalog = pairing != null || tracks > 0
    var dest by rememberSaveable { mutableStateOf(Dest.Library) }

    Scaffold(
        bottomBar = {
            Column {
                // el mini reproductor está siempre visible (también sin nada sonando), delante de la cola
                MiniPlayerBar(
                    state = playerState,
                    covers = viewModel.covers,
                    onToggle = viewModel.player::togglePlay,
                    onNext = viewModel.player::next,
                    onOpen = { showPlayer = true },
                )
                if (!hasCatalog) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                if (hasCatalog) {
                    HorizontalDivider()
                    NavigationBar {
                        Dest.entries.forEach { item ->
                            NavigationBarItem(
                                selected = dest == item,
                                onClick = { dest = item },
                                icon = { PathIcon(item.icon) },
                                label = { Text(item.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BrandHeader()
            message?.let { text ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(text)
                        TextButton(onClick = viewModel::dismissMessage) { Text("Cerrar") }
                    }
                }
            }
            progress?.let { DownloadCard(it, onCancel = viewModel::cancelDownload) }
            val current = pairing
            if (!hasCatalog) {
                // instalación nueva: aún no hay catálogo, solo se puede emparejar
                PairScreen(busy = busy, onPair = viewModel::pair)
            } else {
                // con catálogo se usa la biblioteca aunque no haya emparejamiento: lo descargado se reproduce sin servidor
                when (dest) {
                    Dest.Library -> LibraryTab(
                        covers = viewModel.covers,
                        loadSamples = viewModel::playlistCovers,
                        grid = gridView,
                        onGrid = viewModel::setGridView,
                        artists = artists,
                        albums = albums,
                        playlistRows = playlistRows,
                        busy = busy,
                        onSelect = viewModel::choose,
                    )
                    Dest.Downloaded -> DownloadedTab(
                        tab = downloadedSub,
                        onTab = {
                            downloadedSub = it
                            detailKind = 0
                        },
                        playerState = playerState,
                        onJump = viewModel.player::jumpTo,
                        onRemove = viewModel.player::removeAt,
                        onClear = viewModel.player::clearQueue,
                        onMove = viewModel.player::moveItem,
                        onPlayAfter = viewModel.player::playAfterCurrent,
                        onMoveToEnd = viewModel.player::moveToEnd,
                        detailKind = detailKind,
                        detailArtist = detailArtist,
                        detailAlbum = detailAlbum,
                        onShow = { kind, artist, album ->
                            downloadedSub = kind
                            detailKind = kind
                            detailArtist = artist
                            detailAlbum = album
                        },
                        onCloseDetail = { detailKind = 0 },
                        onPlayTracks = { list, index ->
                            onBeforePlay()
                            viewModel.playTracks(list, index)
                        },
                        loadArtistInfo = viewModel::artistInfoFor,
                        covers = viewModel.covers,
                        loadSamples = viewModel::playlistCovers,
                        grid = gridView,
                        onGrid = viewModel::setGridView,
                        artists = artists,
                        albums = albums,
                        playlistRows = playlistRows,
                        busy = busy,
                        onSelect = viewModel::choose,
                        playable = playable,
                        onPlay = { index ->
                            onBeforePlay()
                            viewModel.playFromList(index)
                        },
                        onQueueTrack = { index, next ->
                            onBeforePlay()
                            viewModel.queueTrack(index, next)
                        },
                    )
                    Dest.Desktop -> DesktopTab(
                        server = current?.let { "${it.host}:${it.port}" },
                        pendingPlays = pendingPlays,
                        report = syncReport,
                        tracks = tracks,
                        playlists = playlists,
                        artists = artists.size,
                        albums = albums.size,
                        busy = busy,
                        onSync = viewModel::sync,
                        onUnpair = viewModel::unpair,
                        onPairRequest = { showPair = true },
                    )
                }
            }
        }
    }
    if (showPlayer && playerState.hasItem) {
        NowPlayingSheet(
            state = playerState,
            covers = viewModel.covers,
            onDismiss = { showPlayer = false },
            onToggle = viewModel.player::togglePlay,
            onPrevious = viewModel.player::previous,
            onNext = viewModel.player::next,
            onSeek = viewModel.player::seekTo,
            onShuffle = viewModel.player::toggleShuffle,
            onRepeat = viewModel.player::cycleRepeat,
            // la cola es la sub-pestaña «Cola» de Descargado: el reproductor se minimiza y se ve la cola
            onQueue = {
                showPlayer = false
                dest = Dest.Downloaded
                downloadedSub = QUEUE_TAB
            },
            loadLyrics = viewModel::lyricsFor,
        )
    }
    plan?.let { chosen ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPlan,
            title = { Text(chosen.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(planText(chosen))
                    if (chosen.onPhone > 0) {
                        TextButton(
                            onClick = {
                                onBeforePlay()
                                viewModel.playSelection()
                            },
                        ) { Text("Reproducir las ${chosen.onPhone} descargadas") }
                        TextButton(
                            onClick = {
                                onBeforePlay()
                                viewModel.queueSelection(next = true)
                            },
                        ) { Text("Reproducir a continuación") }
                        TextButton(
                            onClick = {
                                onBeforePlay()
                                viewModel.queueSelection(next = false)
                            },
                        ) { Text("Agregar al final de la cola") }
                        TextButton(onClick = viewModel::askDelete) { Text("Borrar ${chosen.onPhone} descargadas del teléfono") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::startDownload, enabled = chosen.pending.isNotEmpty() && chosen.fits && pairing != null) {
                    Text("Descargar")
                }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissPlan) { Text("Cancelar") } },
        )
    }
    if (showPair && pairing == null) {
        AlertDialog(
            onDismissRequest = { showPair = false },
            title = { Text("Emparejar con el escritorio") },
            text = { PairScreen(busy = busy, onPair = viewModel::pair) },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showPair = false }) { Text("Cerrar") } },
        )
    }
    deleteAsk?.let { ask ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            title = { Text("¿Borrar del teléfono?") },
            text = {
                Text(SyncText.confirmDelete(ask.count, ask.selection.label))
            },
            confirmButton = { TextButton(onClick = viewModel::confirmDelete) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = viewModel::dismissDelete) { Text("Cancelar") } },
        )
    }
}

private fun planText(plan: DownloadPlan): String = SyncText.plan(
    totalTracks = plan.totalTracks,
    pendingCount = plan.pending.size,
    pendingBytesText = formatBytes(plan.pendingBytes),
    replacing = plan.replacing,
    freeBytesText = formatBytes(plan.freeBytes),
    fits = plan.fits,
    notReady = plan.notReady,
    unavailable = plan.unavailable,
)

@Composable
private fun DownloadCard(progress: DownloadProgress, onCancel: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val position = (progress.doneTracks + 1).coerceAtMost(progress.totalTracks)
            Text("Descargando $position de ${progress.totalTracks}: ${progress.currentTitle}")
            LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
            Text("${formatBytes(progress.bytesDone)} de ${formatBytes(progress.bytesTotal)}")
            TextButton(onClick = onCancel) { Text("Cancelar") }
        }
    }
}

@Composable
private fun PairScreen(busy: Boolean, onPair: (String, String) -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(Build.MODEL) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("En el escritorio ejecuta «sonoteca sync-serve» y pega aquí la URL que muestra (Wi-Fi o USB).")
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("URL de emparejamiento") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nombre de este móvil") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(onClick = { onPair(url, name) }, enabled = !busy && url.isNotBlank()) {
            Text(if (busy) "Emparejando…" else "Emparejar")
        }
    }
}

/** Una fila de la biblioteca (artista, álbum o lista), con su portada, que se ve igual en lista y en cuadrícula. */
private class LibraryItem(
    val key: String,
    val title: String,
    val subtitle: String?,
    val right: String,
    val onClick: () -> Unit,
    val cover: @Composable (Modifier) -> Unit,
    /** Todas sus pistas están descargadas: se ve en color y con la marca verde. */
    val complete: Boolean = false,
)

/** Selector Lista / Cuadrícula como dos iconos pequeños (se recuerda entre sesiones). */
@Composable
private fun ViewModeIcons(grid: Boolean, onGrid: (Boolean) -> Unit) {
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.onSurfaceVariant
    Row {
        IconButton(onClick = { onGrid(false) }) { PathIcon(NeonIcons.LIST, tint = if (!grid) on else off, description = "Ver como lista") }
        IconButton(onClick = { onGrid(true) }) { PathIcon(ViewIcons.GRID, tint = if (grid) on else off, description = "Ver como cuadrícula") }
    }
}

/** Pestañas de igual ancho y con poco relleno (la seleccionada, rellena). */
@Composable
private fun SubTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        val tabPadding = PaddingValues(horizontal = 2.dp)
        titles.forEachIndexed { index, title ->
            if (selected == index) {
                Button(onClick = { onSelect(index) }, modifier = Modifier.weight(1f), contentPadding = tabPadding) {
                    Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            } else {
                TextButton(onClick = { onSelect(index) }, modifier = Modifier.weight(1f), contentPadding = tabPadding) {
                    Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Las filas de Artistas (kind 0), Álbumes (1) o Listas (2). Con `onlyDownloaded`, solo las que ya tienen alguna pista en el teléfono.
 * En color lo que está completo; en gris lo que aún falta por descargar (también si está a medias).
 */
private fun libraryEntries(
    kind: Int,
    onlyDownloaded: Boolean,
    artists: List<ArtistRow>,
    albums: List<AlbumRow>,
    playlistRows: List<PlaylistRow>,
    covers: CoverLoader,
    loadSamples: suspend (String) -> List<CoverSample>,
    onSelect: (Selection) -> Unit,
): List<LibraryItem> = when (kind) {
    0 -> artists.filter { !onlyDownloaded || DownloadState.hasAny(it.downloaded) }.map { artist ->
        LibraryItem(
            key = LibraryKeys.artist(artist.name),
            title = artist.name.ifEmpty { "(sin artista)" },
            subtitle = null,
            right = "${artist.downloaded}/${artist.tracks}",
            complete = DownloadState.isComplete(artist.tracks, artist.downloaded),
            onClick = { onSelect(Selection.Artist(artist.name)) },
            cover = { modifier ->
                CoverThumb(
                    covers, CoverKeys.artist(artist.name), artist.sampleUuid, artist = true, modifier = modifier,
                    colored = DownloadState.isComplete(artist.tracks, artist.downloaded),
                )
            },
        )
    }
    1 -> albums.filter { !onlyDownloaded || DownloadState.hasAny(it.downloaded) }.map { album ->
        LibraryItem(
            key = LibraryKeys.album(album.artist, album.album),
            title = album.album.ifEmpty { "(sin álbum)" },
            subtitle = album.artist.ifEmpty { "(sin artista)" },
            right = "${album.downloaded}/${album.tracks}",
            complete = DownloadState.isComplete(album.tracks, album.downloaded),
            onClick = { onSelect(Selection.Album(album.artist, album.album)) },
            cover = { modifier ->
                CoverThumb(
                    covers, CoverKeys.album(album.artist, album.album), album.sampleUuid, artist = false, modifier = modifier,
                    colored = DownloadState.isComplete(album.tracks, album.downloaded),
                )
            },
        )
    }
    else -> playlistRows.filter { !onlyDownloaded || DownloadState.hasAny(it.downloaded) }.map { list ->
        LibraryItem(
            key = list.uuid,
            title = list.name,
            subtitle = null,
            right = "${list.downloaded}/${list.tracks}",
            complete = DownloadState.isComplete(list.tracks, list.downloaded),
            onClick = { onSelect(Selection.Playlist(list.uuid, list.name)) },
            cover = { modifier ->
                PlaylistCollage(covers, list.uuid, loadSamples, modifier = modifier, colored = DownloadState.isComplete(list.tracks, list.downloaded))
            },
        )
    }
}

/** Esas filas en lista o en cuadrícula de 3 columnas; si no hay ninguna, un mensaje. */
@Composable
private fun LibraryEntries(entries: List<LibraryItem>, grid: Boolean, busy: Boolean, emptyText: String, modifier: Modifier = Modifier) {
    if (entries.isEmpty()) {
        Text(emptyText, modifier = modifier.padding(vertical = 12.dp))
    } else if (grid) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            gridItems(entries, key = { it.key }) { entry -> GridCell(entry, enabled = !busy) }
        }
    } else {
        LazyColumn(modifier = modifier) {
            items(entries, key = { it.key }) { entry ->
                SelectableRow(
                    title = entry.title,
                    subtitle = entry.subtitle,
                    right = entry.right,
                    enabled = !busy,
                    onClick = entry.onClick,
                    leading = { entry.cover(Modifier.size(48.dp)) },
                    complete = entry.complete,
                )
            }
        }
    }
}

@Composable
private fun LibraryTab(
    covers: CoverLoader,
    loadSamples: suspend (String) -> List<CoverSample>,
    grid: Boolean,
    onGrid: (Boolean) -> Unit,
    artists: List<ArtistRow>,
    albums: List<AlbumRow>,
    playlistRows: List<PlaylistRow>,
    busy: Boolean,
    onSelect: (Selection) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val entries = remember(tab, artists, albums, playlistRows) {
        libraryEntries(tab, false, artists, albums, playlistRows, covers, loadSamples, onSelect)
    }
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Biblioteca", style = MaterialTheme.typography.headlineSmall)
            ViewModeIcons(grid = grid, onGrid = onGrid)
        }
        SubTabs(listOf("Artistas", "Álbumes", "Listas"), tab) { tab = it }
        HorizontalDivider()
        LibraryEntries(entries, grid, busy, emptyText = "La biblioteca está vacía: sincroniza con el escritorio.", modifier = Modifier.weight(1f))
    }
}

/** Celda de la cuadrícula (3 columnas): la portada cuadrada, el nombre debajo y cuántas pistas están en el teléfono. */
@Composable
private fun GridCell(entry: LibraryItem, enabled: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled) { entry.onClick() },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            entry.cover(Modifier.fillMaxWidth().aspectRatio(1f))
            if (entry.complete) VerifiedBadge(modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(entry.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (entry.subtitle != null) Text(entry.subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(entry.right, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Lo descargado en el teléfono, por Pistas, Artistas, Álbumes o Listas (solo lo que ya tiene alguna pista descargada). Tocar un artista,
 * álbum o lista abre el mismo resumen que en Biblioteca (reproducir, cola, descargar lo que falta, borrar).
 */
@Composable
private fun DownloadedTab(
    tab: Int,
    onTab: (Int) -> Unit,
    playerState: PlayerUi,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onPlayAfter: (Int) -> Unit,
    onMoveToEnd: (Int) -> Unit,
    detailKind: Int,
    detailArtist: String,
    detailAlbum: String,
    onShow: (Int, String, String) -> Unit,
    onCloseDetail: () -> Unit,
    onPlayTracks: (List<PlayableTrack>, Int) -> Unit,
    loadArtistInfo: suspend (String) -> ArtistInfo?,
    covers: CoverLoader,
    loadSamples: suspend (String) -> List<CoverSample>,
    grid: Boolean,
    onGrid: (Boolean) -> Unit,
    artists: List<ArtistRow>,
    albums: List<AlbumRow>,
    playlistRows: List<PlaylistRow>,
    busy: Boolean,
    onSelect: (Selection) -> Unit,
    playable: List<PlayableTrack>,
    onPlay: (Int) -> Unit,
    onQueueTrack: (Int, Boolean) -> Unit,
) {
    // tab: 0 = pistas, 1 = artistas, 2 = álbumes, 3 = listas, 4 = cola del reproductor
    val nowPlayingUuid = playerState.current?.uuid
    val isPlaying = playerState.isPlaying
    val entries = remember(tab, artists, albums, playlistRows) {
        if (tab == 0 || tab == QUEUE_TAB) emptyList<LibraryItem>() else libraryEntries(tab - 1, true, artists, albums, playlistRows, covers, loadSamples, onSelect)
    }
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Descargado", style = MaterialTheme.typography.headlineSmall)
            if (tab != QUEUE_TAB) ViewModeIcons(grid = grid, onGrid = onGrid)
        }
        Text(
            when (tab) {
                0 -> "${SyncText.count(playable.size, "pista", "pistas")} en el teléfono"
                1 -> "${SyncText.count(entries.size, "artista", "artistas")} con música en el teléfono"
                2 -> "${SyncText.count(entries.size, "álbum", "álbumes")} con música en el teléfono"
                3 -> "${SyncText.count(entries.size, "lista", "listas")} con música en el teléfono"
                else -> "${SyncText.count(playerState.queue.size, "pista", "pistas")} en la cola"
            },
            style = MaterialTheme.typography.bodySmall,
        )
        SubTabs(listOf("Pistas", "Artistas", "Álbumes", "Listas", "Cola"), tab, onTab)
        HorizontalDivider()
        if (tab == QUEUE_TAB) {
            QueueList(playerState, covers, onJump, onRemove, onClear, onMove, onPlayAfter, onMoveToEnd, onShow, modifier = Modifier.weight(1f))
        } else if ((tab == 1 && detailKind == 1) || (tab == 2 && detailKind == 2)) {
            // «Ir al artista» / «Ir al álbum»: solo las canciones descargadas de ese artista o álbum
            val shown = if (detailKind == 1) TrackGroups.ofArtist(playable, detailArtist) else TrackGroups.ofAlbum(playable, detailArtist, detailAlbum)
            // la vista de un ARTISTA lleva arriba su foto grande y su biografía; la de un álbum, no
            val artistHeader: (@Composable () -> Unit)? = if (detailKind == 1) {
                { ArtistHeader(detailArtist, shown.firstOrNull()?.uuid.orEmpty(), covers, loadArtistInfo) }
            } else {
                null
            }
            TrackGroupView(
                title = if (detailKind == 1) detailArtist.ifEmpty { "(sin artista)" } else detailAlbum.ifEmpty { "(sin álbum)" },
                subtitle = (if (detailKind == 1) "" else detailArtist.ifEmpty { "(sin artista)" } + " · ") + SyncText.pick(shown.size, "1 canción descargada", "${shown.size} canciones descargadas"),
                tracks = shown,
                byAlbum = detailKind == 1,
                playable = playable,
                covers = covers,
                onBack = onCloseDetail,
                onPlayTracks = onPlayTracks,
                onQueueTrack = onQueueTrack,
                onShow = onShow,
                nowPlayingUuid = nowPlayingUuid,
                isPlaying = isPlaying,
                header = artistHeader,
                modifier = Modifier.weight(1f),
            )
        } else if (tab != 0) {
            val none = when (tab) {
                1 -> "Aún no hay artistas con música descargada."
                2 -> "Aún no hay álbumes con música descargada."
                else -> "Aún no hay listas con música descargada."
            }
            LibraryEntries(entries, grid, busy, emptyText = none, modifier = Modifier.weight(1f))
        } else if (playable.isEmpty()) {
            Text(
                "Aún no has descargado música. En Biblioteca elige un artista, álbum o lista y pulsa «Descargar».",
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else if (grid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                gridItemsIndexed(playable, key = { _, track -> track.uuid }) { index, track ->
                    DownloadedGridCell(
                        track = track,
                        covers = covers,
                        onPlay = { onPlay(index) },
                        onQueueNext = { onQueueTrack(index, true) },
                        onQueueEnd = { onQueueTrack(index, false) },
                        onGoArtist = { onShow(1, track.albumArtist, "") },
                        onGoAlbum = { onShow(2, track.albumArtist, track.album) },
                        nowPlaying = track.uuid == nowPlayingUuid,
                        isPlaying = isPlaying,
                    )
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(playable, key = { _, track -> track.uuid }) { index, track ->
                    DownloadedRow(
                        track = track,
                        covers = covers,
                        onPlay = { onPlay(index) },
                        onQueueNext = { onQueueTrack(index, true) },
                        onQueueEnd = { onQueueTrack(index, false) },
                        onGoArtist = { onShow(1, track.albumArtist, "") },
                        onGoAlbum = { onShow(2, track.albumArtist, track.album) },
                        nowPlaying = track.uuid == nowPlayingUuid,
                        isPlaying = isPlaying,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopTab(
    server: String?,
    pendingPlays: Int,
    report: String?,
    tracks: Int,
    playlists: Int,
    artists: Int,
    albums: Int,
    busy: Boolean,
    onSync: () -> Unit,
    onUnpair: () -> Unit,
    onPairRequest: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Escritorio", style = MaterialTheme.typography.headlineSmall)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (server != null) "Emparejado con $server" else "Sin emparejar: lo descargado se reproduce igual, sin servidor.")
                Text(
                    "${SyncText.count(tracks, "pista", "pistas")} · ${SyncText.count(playlists, "lista", "listas")} · ${SyncText.count(artists, "artista", "artistas")} · ${SyncText.count(albums, "álbum", "álbumes")}",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (report == null) Text("Los vídeos del escritorio no se sincronizan: solo audio.", style = MaterialTheme.typography.bodySmall)
                if (pendingPlays > 0) {
                    Text(SyncText.playsPending(pendingPlays), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (report != null) {
            // el resumen de la última sincronización vive aquí (no en el aviso de arriba): se renueva al sincronizar y no se guarda al cerrar la app
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Última sincronización", style = MaterialTheme.typography.titleSmall)
                    Text(report, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (server != null) {
                Button(onClick = onSync, enabled = !busy) { Text(if (busy) "Sincronizando…" else "Sincronizar catálogo") }
                TextButton(onClick = onUnpair, enabled = !busy) { Text("Olvidar") }
            } else {
                Button(onClick = onPairRequest, enabled = !busy) { Text("Emparejar") }
            }
        }
    }
}

@Composable
private fun SelectableRow(
    title: String,
    subtitle: String?,
    right: String,
    enabled: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    complete: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { onClick() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f)) {
            Text(title)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (complete) VerifiedBadge(size = 18.dp)
            Text(right)
        }
    }
}

/**
 * El título de una pista en una lista. La que está sonando se nota: título en el color de acento y en negrita, con un
 * pequeño ▶ (suena) o ❚❚ (en pausa) delante, como en la cola.
 */
@Composable
private fun NowPlayingTitle(title: String, nowPlaying: Boolean, isPlaying: Boolean, maxLines: Int, style: TextStyle) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (nowPlaying) {
            PathIcon(if (isPlaying) NeonIcons.PLAY else NeonIcons.PAUSE, size = 14.dp, tint = MaterialTheme.colorScheme.primary)
        }
        Text(
            title,
            style = style,
            color = if (nowPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (nowPlaying) FontWeight.Bold else FontWeight.Normal,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = if (nowPlaying) 4.dp else 0.dp),
        )
    }
}

/** Menú ⋮ de una pista descargada: ponerla a continuación o al final de la cola, o ir a su artista o a su álbum. */
@Composable
private fun TrackMenu(onQueueNext: () -> Unit, onQueueEnd: () -> Unit, onGoArtist: () -> Unit, onGoAlbum: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(36.dp)) { Text("⋮") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Reproducir a continuación") }, onClick = { menu = false; onQueueNext() })
            DropdownMenuItem(text = { Text("Agregar al final de la cola") }, onClick = { menu = false; onQueueEnd() })
            DropdownMenuItem(text = { Text("Ir al artista") }, onClick = { menu = false; onGoArtist() })
            DropdownMenuItem(text = { Text("Ir al álbum") }, onClick = { menu = false; onGoAlbum() })
        }
    }
}

/** Una pista de la pestaña «Descargado» en lista: la portada de su álbum, tocar la reproduce; el menú ⋮ la pone en la cola. */
@Composable
private fun DownloadedRow(
    track: PlayableTrack,
    covers: CoverLoader,
    onPlay: () -> Unit,
    onQueueNext: () -> Unit,
    onQueueEnd: () -> Unit,
    onGoArtist: () -> Unit,
    onGoAlbum: () -> Unit,
    nowPlaying: Boolean = false,
    isPlaying: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoverThumb(covers, CoverKeys.album(track.albumArtist, track.album), track.uuid, artist = false, modifier = Modifier.size(48.dp))
        Column(modifier = Modifier.weight(1f).clickable { onPlay() }.padding(vertical = 4.dp)) {
            NowPlayingTitle(track.title.ifEmpty { "(sin título)" }, nowPlaying, isPlaying, maxLines = 1, style = MaterialTheme.typography.bodyLarge)
            Text(
                (track.artist.ifEmpty { track.albumArtist }).ifEmpty { "(sin artista)" } + " · " + track.album.ifEmpty { "(sin álbum)" },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(PlaybackQueue.formatTime((track.duration * 1000).toLong()))
        TrackMenu(onQueueNext, onQueueEnd, onGoArtist, onGoAlbum)
    }
}

/** Una pista descargada en cuadrícula: la portada de su álbum, el título y el artista debajo, y el menú ⋮. */
@Composable
private fun DownloadedGridCell(
    track: PlayableTrack,
    covers: CoverLoader,
    onPlay: () -> Unit,
    onQueueNext: () -> Unit,
    onQueueEnd: () -> Unit,
    onGoArtist: () -> Unit,
    onGoAlbum: () -> Unit,
    nowPlaying: Boolean = false,
    isPlaying: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CoverThumb(
            covers, CoverKeys.album(track.albumArtist, track.album), track.uuid, artist = false,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { onPlay() },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).clickable { onPlay() }) {
                NowPlayingTitle(track.title.ifEmpty { "(sin título)" }, nowPlaying, isPlaying, maxLines = 2, style = MaterialTheme.typography.bodySmall)
                Text(
                    (track.artist.ifEmpty { track.albumArtist }).ifEmpty { "(sin artista)" },
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TrackMenu(onQueueNext, onQueueEnd, onGoArtist, onGoAlbum)
        }
    }
}

/**
 * Las canciones descargadas de un artista (agrupadas por álbum) o de un álbum, con «Atrás» para volver a la lista.
 * Tocar una canción reproduce estas canciones, en este orden, desde ella.
 */
@Composable
private fun TrackGroupView(
    title: String,
    subtitle: String,
    tracks: List<PlayableTrack>,
    byAlbum: Boolean,
    playable: List<PlayableTrack>,
    covers: CoverLoader,
    onBack: () -> Unit,
    onPlayTracks: (List<PlayableTrack>, Int) -> Unit,
    onQueueTrack: (Int, Boolean) -> Unit,
    onShow: (Int, String, String) -> Unit,
    nowPlayingUuid: String?,
    isPlaying: Boolean,
    header: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val groups = remember(tracks, byAlbum) {
        if (byAlbum) TrackGroups.groupByAlbum(tracks) else listOf("" to TrackGroups.sortedForAlbum(tracks))
    }
    val ordered = remember(groups) { groups.flatMap { it.second } }
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack) { Text("‹ Atrás") }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (ordered.isEmpty()) {
            Text("Ya no hay canciones descargadas aquí.", modifier = Modifier.padding(vertical = 12.dp))
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                if (header != null) item(key = "header") { header() }
                groups.forEach { (album, list) ->
                    if (byAlbum) {
                        item(key = "album-$album") {
                            Text(
                                album.ifEmpty { "(sin álbum)" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            )
                        }
                    }
                    items(list, key = { it.uuid }) { track ->
                        val globalIndex = playable.indexOfFirst { it.uuid == track.uuid }
                        DownloadedRow(
                            track = track,
                            covers = covers,
                            onPlay = { onPlayTracks(ordered, ordered.indexOfFirst { it.uuid == track.uuid }) },
                            onQueueNext = { if (globalIndex >= 0) onQueueTrack(globalIndex, true) },
                            onQueueEnd = { if (globalIndex >= 0) onQueueTrack(globalIndex, false) },
                            onGoArtist = { onShow(1, track.albumArtist, "") },
                            onGoAlbum = { onShow(2, track.albumArtist, track.album) },
                            nowPlaying = track.uuid == nowPlayingUuid,
                            isPlaying = isPlaying,
                        )
                    }
                }
            }
        }
    }
}

/** Una fila de la cola: `id` es su índice en la cola REAL (no cambia mientras se arrastra) y sirve de clave estable. */
private data class QueueRow(val id: Int, val item: QueueItem)

/** Menú ⋮ de una pista de la cola: moverla, quitarla o ir a su artista o a su álbum. */
@Composable
private fun QueueRowMenu(
    canPlayAfter: Boolean,
    canMoveToEnd: Boolean,
    canRemove: Boolean,
    onPlayAfter: () -> Unit,
    onMoveToEnd: () -> Unit,
    onRemove: () -> Unit,
    onGoArtist: () -> Unit,
    onGoAlbum: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(36.dp)) { Text("⋮") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Reproducir a continuación") }, enabled = canPlayAfter, onClick = { menu = false; onPlayAfter() })
            DropdownMenuItem(text = { Text("Mover al final") }, enabled = canMoveToEnd, onClick = { menu = false; onMoveToEnd() })
            DropdownMenuItem(text = { Text("Quitar de la cola") }, enabled = canRemove, onClick = { menu = false; onRemove() })
            DropdownMenuItem(text = { Text("Ir al artista") }, onClick = { menu = false; onGoArtist() })
            DropdownMenuItem(text = { Text("Ir al álbum") }, onClick = { menu = false; onGoAlbum() })
        }
    }
}

/**
 * La cola del reproductor (Descargado ▸ Cola): tocar una pista salta a ella; **mantener pulsada una fila y arrastrar** la reordena;
 * el menú ⋮ ofrece «Reproducir a continuación», «Mover al final», «Quitar de la cola» (no la que suena), «Ir al artista» e «Ir al álbum»;
 * «Vaciar» deja solo la que suena.
 *
 * Mientras se arrastra solo se reordena una copia local; al soltar se envía UN movimiento al reproductor.
 */
@Composable
private fun QueueList(
    state: PlayerUi,
    covers: CoverLoader,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onPlayAfter: (Int) -> Unit,
    onMoveToEnd: (Int) -> Unit,
    onShow: (Int, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentIndex.coerceAtLeast(0))
    val latestQueue by rememberUpdatedState(state.queue)
    var rows by remember(state.queue) { mutableStateOf(state.queue.mapIndexed { index, item -> QueueRow(index, item) }) }
    var draggingId by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Reproduciendo (${state.queue.size})", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClear, enabled = state.queue.size > 1) { Text("Vaciar") }
        }
        if (state.queue.isEmpty()) {
            Text("La cola está vacía. Reproduce una pista desde «Pistas».", modifier = Modifier.padding(vertical = 12.dp))
        } else {
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(rows, key = { it.id }) { row ->
                    val dragging = row.id == draggingId
                    val isCurrent = row.id == state.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                            .then(if (dragging) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest) else Modifier)
                            .pointerInput(row.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingId = row.id
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        val infos = listState.layoutInfo.visibleItemsInfo
                                        val me = infos.firstOrNull { it.key == row.id }
                                        if (me != null) {
                                            val center = me.offset + me.size / 2f + dragOffset
                                            val target = infos.firstOrNull { it.key != row.id && center >= it.offset && center <= it.offset + it.size }
                                            if (target != null) {
                                                val from = rows.indexOfFirst { it.id == row.id }
                                                val to = rows.indexOfFirst { it.id == target.key }
                                                if (from >= 0 && to >= 0) {
                                                    rows = QueueMoves.move(rows, from, to)
                                                    dragOffset -= (target.offset - me.offset)
                                                }
                                            }
                                            // cerca de un borde, la lista se desplaza (solo mientras se mueve el dedo)
                                            val top = me.offset + dragOffset
                                            val bottom = top + me.size
                                            if (top < 0f) listState.dispatchRawDelta(-EDGE_SCROLL_PX)
                                            else if (bottom > listState.layoutInfo.viewportEndOffset) listState.dispatchRawDelta(EDGE_SCROLL_PX)
                                        }
                                    },
                                    onDragEnd = {
                                        val finalPosition = rows.indexOfFirst { it.id == row.id }
                                        if (finalPosition >= 0 && finalPosition != row.id) onMove(row.id, finalPosition)
                                        draggingId = null
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        rows = latestQueue.mapIndexed { index, item -> QueueRow(index, item) }
                                        draggingId = null
                                        dragOffset = 0f
                                    },
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayerCover(covers, row.item, modifier = Modifier.size(40.dp))
                        Column(modifier = Modifier.weight(1f).clickable { onJump(row.id) }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                            Text(
                                row.item.title.ifEmpty { "(sin título)" },
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                            )
                            if (row.item.artist.isNotEmpty()) Text(row.item.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        QueueRowMenu(
                            canPlayAfter = QueueMoves.playNextTarget(row.id, state.currentIndex, state.queue.size) != null,
                            canMoveToEnd = QueueMoves.endTarget(row.id, state.queue.size) != null,
                            canRemove = !isCurrent,
                            onPlayAfter = { onPlayAfter(row.id) },
                            onMoveToEnd = { onMoveToEnd(row.id) },
                            onRemove = { onRemove(row.id) },
                            onGoArtist = { onShow(1, row.item.albumArtist, "") },
                            onGoAlbum = { onShow(2, row.item.albumArtist, row.item.album) },
                        )
                    }
                }
            }
        }
    }
}

/** Cuánto se desplaza la lista (en píxeles) por cada movimiento del dedo cerca del borde mientras se arrastra una pista. */
private const val EDGE_SCROLL_PX = 24f

/** Índice de la sub-pestaña «Cola» en Descargado. */
private const val QUEUE_TAB = 4
