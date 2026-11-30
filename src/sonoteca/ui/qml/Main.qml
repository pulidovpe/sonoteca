import QtQuick
import QtQuick.Controls
import QtQuick.Layouts
import QtMultimedia
import "."

ApplicationWindow {
    id: win
    width: 1280
    height: 800
    minimumWidth: 900
    minimumHeight: 560
    visible: true
    title: "Sonoteca"
    readonly property int sidebarWidth: 72   // barra lateral de iconos
    color: Theme.bg

    menuBar: AppMenuBar {
        visible: !win.miniMode
        AppMenu {
            title: "Archivo"
            AppMenuItem { action: actScan }
            AppMenuItem { action: actFolders }
            AppMenuItem { action: actNewPlaylist }
            AppMenuItem { action: actEditCurrent }
            AppMenuItem { action: actInternet }
            AppMenuItem { action: actServers }
            AppMenuItem { action: actHarvest }
            AppMenuSeparator { }
            AppMenuItem { action: actExport }
            AppMenuItem { action: actImport }
            AppMenuItem { action: actReset }
            AppMenuItem { action: actRestore }
            AppMenuSeparator { }
            AppMenuItem { action: actQuit }
        }
        AppMenu {
            title: "Ver"
            AppMenuItem { action: actHome }
            AppMenuItem { action: actAlbums }
            AppMenuItem { action: actArtists }
            AppMenuItem { action: actReview }
            AppMenuItem { action: actPlaylists }
            AppMenuItem { action: actQueue }
            AppMenuItem { action: actLyrics }
            AppMenuSeparator { }
            AppMenuItem { action: actBack }
            AppMenuItem { action: actForward }
            AppMenuItem { action: actSearch }
        }
        AppMenu {
            title: "Reproducción"
            AppMenuItem { action: actPlay }
            AppMenuItem { action: actPrev }
            AppMenuItem { action: actNext }
            AppMenuSeparator { }
            AppMenuItem { action: actNewList }
            AppMenuItem { action: actClearList }
            AppMenuSeparator { }
            AppMenuItem { action: actShuffle }
            AppMenuItem { action: actRepeat }
            AppMenuSeparator { }
            AppMenuItem { action: actVolUp }
            AppMenuItem { action: actVolDown }
            AppMenuSeparator { }
            AppMenuItem { action: actMini }
        }
        AppMenu {
            title: "Ayuda"
            AppMenuItem { action: actAbout }
        }
    }

    Action { id: actEditCurrent; text: "Editar tags de la pista actual\u2026"; shortcut: "Ctrl+E"; enabled: player.hasTrack && player.currentId > 0; onTriggered: win.editTags([player.currentId]) }
    Action { id: actMini; text: "Mini reproductor"; shortcut: "Ctrl+Shift+M"; onTriggered: win.toggleMini() }
    Action { id: actServers; text: "Servidores de letras y portadas\u2026"; onTriggered: serversDialog.openDialog() }
    Action { id: actHarvest; text: "Descargar portadas e informaci\u00f3n\u2026"; onTriggered: harvestDialog.offer(true) }
    Action { id: actExport; text: "Exportar biblioteca\u2026"; onTriggered: transfer.exportLibrary() }
    Action { id: actImport; text: "Importar biblioteca\u2026"; onTriggered: transfer.importLibrary() }
    Action { id: actReset; text: "Empezar desde cero\u2026"; onTriggered: transfer.resetLibrary() }
    Action { id: actRestore; text: "Restaurar copia anterior\u2026"; onTriggered: transfer.restoreBackup() }
    Action { id: actInternet; text: "Internet\u2026"; onTriggered: win.openInternetSettings() }
    Action { id: actQuit; text: "Salir"; shortcut: "Ctrl+Q"; onTriggered: Qt.quit() }
    Action { id: actScan; text: "Buscar m\u00fasica\u2026"; shortcut: "Ctrl+Shift+O"; onTriggered: scanDialog.openDialog(false) }
    Action { id: actFolders; text: "Carpetas de la biblioteca\u2026"; onTriggered: foldersDialog.openDialog() }
    Action { id: actHome; text: "Inicio"; shortcut: "Ctrl+0"; onTriggered: win.showSection("home") }
    Action { id: actBack; text: "Atr\u00e1s"; shortcut: "Alt+Left"; enabled: win.canBack; onTriggered: win.back() }
    Shortcut { sequence: "Ctrl+["; enabled: win.canBack; onActivated: win.back() }
    Action { id: actForward; text: "Adelante"; shortcut: "Alt+Right"; enabled: win.canForward; onTriggered: win.forward() }
    Shortcut { sequence: "Ctrl+]"; enabled: win.canForward; onActivated: win.forward() }
    Action { id: actAlbums; text: "Álbumes"; shortcut: "Ctrl+1"; onTriggered: win.showSection("albums") }
    Action { id: actArtists; text: "Artistas"; shortcut: "Ctrl+2"; onTriggered: win.showSection("artists") }
    Action { id: actReview; text: "Por revisar"; shortcut: "Ctrl+3"; onTriggered: win.showSection("review") }
    Action { id: actPlaylists; text: "Listas de reproducci\u00f3n"; shortcut: "Ctrl+5"; onTriggered: win.showSection("playlists") }
    Action { id: actNewPlaylist; text: "Nueva lista de reproducci\u00f3n\u2026"; shortcut: "Ctrl+N"; onTriggered: win.newPlaylist() }
    Action { id: actLyrics; text: "Letra"; shortcut: "Ctrl+6"; onTriggered: win.toggleLyrics() }
    Action { id: actQueue; text: "Reproduciendo"; shortcut: "Ctrl+4"; onTriggered: win.toggleQueue() }
    Action { id: actNewList; text: "Nueva lista temporal"; onTriggered: player.newTemporaryList() }
    Action { id: actClearList; text: "Vaciar la lista actual"; enabled: player.queueLength > (player.hasTrack ? 1 : 0); onTriggered: player.clearQueue() }
    Action { id: actSearch; text: "Buscar"; shortcut: "Ctrl+F"; onTriggered: { searchField.forceActiveFocus(); searchField.selectAll() } }
    Action { id: actPlay; text: player.playing ? "Pausar" : "Reproducir"; shortcut: "Space"; enabled: player.hasTrack; onTriggered: player.toggle() }
    Action { id: actPrev; text: "Anterior"; shortcut: "Ctrl+Left"; enabled: player.hasTrack; onTriggered: player.previous() }
    Action { id: actNext; text: "Siguiente"; shortcut: "Ctrl+Right"; enabled: player.hasTrack; onTriggered: player.next() }
    Action { id: actShuffle; text: "Aleatorio: " + (player.shuffle ? "sí" : "no"); onTriggered: player.toggleShuffle() }
    Action {
        id: actRepeat
        text: "Repetir: " + (player.repeatMode === "all" ? "todo" : player.repeatMode === "one" ? "una" : "no")
        onTriggered: player.cycleRepeat()
    }
    Action { id: actVolUp; text: "Subir volumen"; shortcut: "Ctrl+Up"; onTriggered: player.setVolume(player.volume + 0.1) }
    Action { id: actVolDown; text: "Bajar volumen"; shortcut: "Ctrl+Down"; onTriggered: player.setVolume(player.volume - 0.1) }
    Action { id: actAbout; text: "Acerca de Sonoteca"; onTriggered: { win.aboutInfo = library.about(); aboutDialog.open() } }

    property var aboutInfo: ({})
    Popup {
        id: aboutDialog
        modal: true
        focus: true
        anchors.centerIn: Overlay.overlay
        width: 460
        padding: 24
        background: Rectangle { color: Theme.panel; radius: 12; border.color: Theme.border; border.width: 1 }
        Overlay.modal: Rectangle { color: Theme.scrim }
        enter: Transition { NumberAnimation { property: "opacity"; from: 0; to: 1; duration: 160 } }
        exit: Transition { NumberAnimation { property: "opacity"; from: 1; to: 0; duration: 120 } }
        contentItem: Column {
            spacing: 10
            Text { text: "Sonoteca"; color: Theme.accent; font.pixelSize: 26; font.weight: Font.Bold }
            Text { text: "Versión " + (win.aboutInfo.version || ""); color: Theme.text; font.pixelSize: 14 }
            Text {
                width: parent.width
                text: "Reproductor y organizador de música local. Funciona sin conexión."
                color: Theme.textDim
                font.pixelSize: 13
                wrapMode: Text.WordWrap
            }
            Text {
                width: parent.width
                text: "Licencia " + (win.aboutInfo.license || "") + " \u00b7 " + (win.aboutInfo.copyright || "")
                color: Theme.textDim
                font.pixelSize: 12
                wrapMode: Text.WordWrap
            }
            Row {
                spacing: 6
                Text { text: "Repositorio:"; color: Theme.textDim; font.pixelSize: 12 }
                LinkText {
                    text: win.aboutInfo.repoUrl || ""
                    baseColor: Theme.text
                    font.pixelSize: 12
                    onClicked: Qt.openUrlExternally(win.aboutInfo.repoUrl)
                }
            }
            Row {
                spacing: 6
                Text { text: "Contacto:"; color: Theme.textDim; font.pixelSize: 12 }
                LinkText {
                    text: win.aboutInfo.contactEmail || ""
                    baseColor: Theme.text
                    font.pixelSize: 12
                    onClicked: Qt.openUrlExternally("mailto:" + win.aboutInfo.contactEmail)
                }
            }
            Text { width: parent.width; text: "Base de datos: " + (win.aboutInfo.dbPath || ""); color: Theme.textDim; font.pixelSize: 11; wrapMode: Text.WrapAnywhere }
            Text { width: parent.width; text: "Copias de respaldo de tags: " + (win.aboutInfo.backupsDir || ""); color: Theme.textDim; font.pixelSize: 11; wrapMode: Text.WrapAnywhere }
            Text { width: parent.width; text: "Portadas guardadas: " + (win.aboutInfo.coversDir || ""); color: Theme.textDim; font.pixelSize: 11; wrapMode: Text.WrapAnywhere }
            Text { width: parent.width; text: "Caché de portadas: " + (win.aboutInfo.cacheDir || ""); color: Theme.textDim; font.pixelSize: 11; wrapMode: Text.WrapAnywhere }
            Chip { label: "Cerrar"; active: true; onClicked: aboutDialog.close() }
        }
    }

    property string section: "home"
    property bool firstRunPrompt: true   // con la biblioteca vacía, ofrece buscar la música al abrir
    Component.onCompleted: {
        if (firstRunPrompt && library.stats().tracks === 0) scanDialog.openDialog(true)
        migrationNotice.showIfNeeded()
    }
    property bool searching: false
    property bool videoOpen: false
    property var stats: (Theme.dataRevision, library.stats())

    function cleanup() {   // quita lo que quedó sin canciones o sin archivo
        var r = library.cleanup()
        if (r.removed > 0 || r.pruned > 0) Theme.dataRevision++
    }
    // ---- Navegación con historial (atrás / adelante, como en un navegador) ----
    property var navHistory: [{ t: "section", sec: "home" }]
    property int navIndex: 0
    readonly property bool canBack: navIndex > 0
    readonly property bool canForward: navIndex < navHistory.length - 1

    // El estado de la página que se abandona (década, posición…) se guarda en su entrada del historial
    function saveState() {
        var item = stack.currentItem
        if (item && item.saveState && navIndex >= 0 && navIndex < navHistory.length) navHistory[navIndex].state = item.saveState()
    }
    function sameLoc(a, b) {
        if (!a || !b) return false
        var x = {}, y = {}, k
        for (k in a) if (k !== "state") x[k] = a[k]
        for (k in b) if (k !== "state") y[k] = b[k]
        return JSON.stringify(x) === JSON.stringify(y)
    }
    function go(loc) {
        saveState()
        if (sameLoc(navHistory[navIndex], loc)) { render(loc); return }
        var h = navHistory.slice(0, navIndex + 1)   // lo que había "adelante" se descarta
        h.push(loc)
        if (h.length > 60) h = h.slice(h.length - 60)
        navHistory = h
        navIndex = h.length - 1
        render(loc)
    }
    function replaceCurrent(loc) {
        var h = navHistory.slice()
        h[navIndex] = loc
        navHistory = h
        render(loc)
    }
    function valid(loc) {   // un álbum o lista que ya no existe se salta al navegar
        if (loc.t === "album") return !!library.album(loc.id).id
        if (loc.t === "playlist") return !!playlists.info(loc.id).id
        return true
    }
    function step(dir) {
        var i = navIndex + dir
        while (i >= 0 && i < navHistory.length && !valid(navHistory[i])) i += dir
        if (i < 0 || i >= navHistory.length) return
        saveState()
        navIndex = i
        render(navHistory[i])
    }
    function back() { step(-1) }
    function forward() { step(1) }
    function render(loc) {
        searching = (loc.t === "search")
        if (loc.t === "section") {
            if (loc.sec === "queue" || loc.sec === "lyrics") { showQueue(); return }   // (entradas antiguas del historial)
            if (loc.sec === "albums" || loc.sec === "artists" || loc.sec === "review") cleanup()
            section = loc.sec
            searchField.text = ""
            if (loc.sec === "home") stack.replace(null, homeComp)
            else if (loc.sec === "albums") stack.replace(null, albumsComp, { restore: loc.state || null })
            else if (loc.sec === "artists") stack.replace(null, artistsComp, { restore: loc.state || null })
            else if (loc.sec === "playlists") stack.replace(null, playlistsComp)
            else stack.replace(null, reviewComp)
            return
        }
        if (loc.t === "search") {
            stack.replace(null, searchComp, { query: loc.q })
            if (searchField.text.trim() !== loc.q) searchField.text = loc.q
            return
        }
        if (loc.from) section = loc.from
        if (loc.t === "album") stack.replace(null, albumComp, { albumId: loc.id })
        else if (loc.t === "artist") stack.replace(null, albumsComp, { artistId: loc.id, heading: loc.name, restore: loc.state || null })
        else if (loc.t === "playlist") stack.replace(null, playlistComp, { playlistId: loc.id })
        else if (loc.t === "lyrics") stack.replace(null, lyricsComp, { followPlayer: false, trackId: loc.trackId })
    }
    // Panel derecho: SIEMPRE presente. Muestra «Reproduciendo»; «Letra» lo reemplaza y, al quitar la letra, vuelve la lista.
    // El icono «Reproduciendo» lo vuelve a mostrar y, si ya está a la vista, lo oculta (para ganar espacio) o lo muestra.
    property string rightMode: "queue"        // qué contenido toca: queue | lyrics
    property bool rightCollapsed: false       // plegado a petición del usuario
    readonly property bool lyricsPanelShown: !rightCollapsed && rightMode === "lyrics"
    readonly property bool queuePanelShown: !rightCollapsed && rightMode === "queue"
    readonly property var queuePage: queueLoader.item   // la lista del panel (acciones y pruebas)
    // Mini reproductor: la ventana principal se encoge a una ventana pequeña, siempre visible, con la portada y los botones.
    // Al volver se restauran el tamaño, la posición y el estado (maximizada) anteriores.
    property bool miniMode: false
    property var fullGeometry: null
    readonly property int miniWidth: 264
    readonly property int miniHeight: 236          // 72 % de los 328 originales: portada cuadrada (con el título encima) + fila de botones
    // En Wayland la app no puede fijar posición ni «siempre encima», y cambiar `flags` recrea la ventana: el compositor
    // decide su tamaño y ignora el que se fijó justo antes (0.14.15, Fedora/GNOME: quedaba grande hasta hacer doble clic en la
    // barra). Por eso allí no se tocan los flags y el tamaño se aplica cuando la ventana ya está en estado normal, y se repite
    // una vez más poco después.
    // Windows (0.14.17): con `flags` reasignado a Qt.Window a secas el mini salió sin barra de título (no se podía mover). Se piden
    // explícitamente los mismos botones que tiene una ventana normal; el mini solo se diferencia por «siempre encima».
    readonly property int normalFlags: Qt.Window | Qt.WindowTitleHint | Qt.WindowSystemMenuHint | Qt.WindowMinMaxButtonsHint | Qt.WindowCloseButtonHint
    readonly property int miniFlags: Qt.Window | Qt.WindowTitleHint | Qt.WindowSystemMenuHint | Qt.WindowMinimizeButtonHint | Qt.WindowCloseButtonHint | Qt.WindowStaysOnTopHint
    readonly property bool isWayland: String(Qt.platform.pluginName).indexOf("wayland") === 0
    function applyMiniSize() {
        win.minimumWidth = miniWidth
        win.minimumHeight = miniHeight
        win.maximumWidth = miniWidth
        win.maximumHeight = miniHeight
        win.width = miniWidth
        win.height = miniHeight
    }
    function enterMini() {
        if (miniMode) return
        fullGeometry = { x: win.x, y: win.y, w: win.width, h: win.height, visibility: win.visibility,
                         minW: win.minimumWidth, minH: win.minimumHeight }
        miniMode = true
        if (!isWayland) win.flags = miniFlags
        if (win.visibility !== Window.Windowed) {
            miniPending = true                 // se encoge al terminar de salir de maximizada/pantalla completa
            win.visibility = Window.Windowed
            miniFallback.restart()
        } else {
            applyMiniSize()
            miniSettle.restart()
        }
    }
    property bool miniPending: false
    function finishPendingMini() {
        if (!miniPending || !miniMode) { miniPending = false; return }
        miniPending = false
        miniFallback.stop()
        applyMiniSize()
        miniSettle.restart()
    }
    Timer { id: miniFallback; interval: 400; onTriggered: win.finishPendingMini() }   // por si no llega el cambio de estado
    Timer { id: miniSettle; interval: 150; onTriggered: { if (win.miniMode) win.applyMiniSize() } }
    Connections {
        target: win
        function onVisibilityChanged() { if (win.visibility === Window.Windowed) win.finishPendingMini() }
    }
    function exitMini() {
        if (!miniMode) return
        var g = fullGeometry
        miniMode = false
        miniPending = false
        miniFallback.stop()
        miniSettle.stop()
        // Primero se quitan los límites del mini y después se cambian los flags: Windows decide si el botón maximizar existe
        // al aplicar los flags, y con el tamaño aún fijo (mínimo = máximo) lo dejaba deshabilitado (0.14.18).
        win.maximumWidth = 16777215
        win.maximumHeight = 16777215
        win.minimumWidth = g ? g.minW : 900
        win.minimumHeight = g ? g.minH : 560
        if (!isWayland) win.flags = normalFlags
        if (g) {
            win.width = g.w
            win.height = g.h
            win.x = g.x
            win.y = g.y
            if (g.visibility === Window.Maximized) win.visibility = Window.Maximized
        }
    }
    function toggleMini() { if (miniMode) exitMini(); else if (player.hasTrack) enterMini() }
    // Doble clic en una canción (álbum, búsqueda, artista, Inicio): se conserva la lista de reproducción y esa canción
    // se inserta de primera (también con Aleatorio); sin lista, empieza una solo con esa canción. Sin ventana de pregunta.
    function playOne(trackId) { player.playFirst([trackId]) }
    function showQueue() { rightCollapsed = false; rightMode = "queue" }
    function toggleQueue() {
        if (rightMode === "lyrics") showQueue()           // desde la letra: volver a la lista
        else rightCollapsed = !rightCollapsed
    }
    function toggleLyrics() {
        if (lyricsPanelShown) rightMode = "queue"         // quitar la letra: vuelve Reproduciendo
        else { rightCollapsed = false; rightMode = "lyrics" }
    }
    function showSection(sec) {
        if (sec === "queue") { showQueue(); return }      // la lista ya no es una página: vive en el panel derecho
        if (sec === "lyrics") { toggleLyrics(); return }
        go({ t: "section", sec: sec })
    }
    function showLyrics(trackId) { go({ t: "lyrics", trackId: trackId, from: section }) }
    function openAlbum(id) { go({ t: "album", id: id, from: section }) }
    function openArtist(id, name) { go({ t: "artist", id: id, name: name, from: section }) }
    function runSearch(q) {
        if (q.length < 2) {
            if (searching) showSection(section)
            return
        }
        if (searching) {   // misma página de búsqueda: solo cambia el texto, sin llenar el historial
            var h = navHistory.slice()
            h[navIndex] = { t: "search", q: q }
            navHistory = h
            stack.currentItem.query = q
        } else {
            go({ t: "search", q: q })
        }
    }
    function openInternetSettings() { onlineSettings.openDialog() }
    function lookupAlbum(albumId, ids, unknownAlbum) {
        if (online.offline) {
            win.toast("Activa internet para buscar portadas e información.")
            onlineSettings.openDialog()
            return
        }
        albumLookup.openFor(albumId, ids, unknownAlbum)
    }
    function openPlaylist(id) { go({ t: "playlist", id: id, from: section }) }
    function newPlaylist() {
        namePrompt.ask("Nueva lista de reproducci\u00f3n", "", "Crear", function (name) {
            var r = playlists.create(name)
            return r.ok ? "" : r.error
        })
    }
    function renamePlaylist(id, current) {
        namePrompt.ask("Renombrar lista", current, "Guardar", function (name) {
            var r = playlists.rename(id, name)
            return r.ok ? "" : r.error
        })
    }
    function deletePlaylist(id, name) {
        confirmDialog.ask("Eliminar lista", "Se eliminar\u00e1 \u00ab" + name + "\u00bb. Las canciones no se borran de tu biblioteca.", "Eliminar", function () {
            playlists.remove(id)
            if (stack.currentItem && stack.currentItem.playlistId === id) win.back()
        })
    }
    // «Guardar la lista actual como lista». Las canciones de «Solo reproducir» (temporales) se agregan antes a la biblioteca;
    // si alguna esta en un dispositivo externo no se guarda nada (dejarian de estar disponibles al desconectarlo)
    property bool savingQueue: false
    property var savingEntries: []
    property string savingName: ""
    function saveQueueAsPlaylist() {
        var entries = player.queueEntries()
        if (entries.length === 0 || savingQueue) return
        var temps = entries.filter(function (e) { return e.temp })
        if (temps.some(function (e) { return e.external })) {
            confirmDialog.ask("No se puede guardar la lista", "Algunas canciones est\u00e1n en un dispositivo externo (pendrive o CD) y no se pueden agregar a la biblioteca, porque dejar\u00edan de estar disponibles al desconectarlo. Quita esas canciones de la lista para poder guardarla.", "Entendido", function () {})
            return
        }
        namePrompt.ask("Guardar la lista actual como lista", "", "Guardar", function (name) {
            if (temps.length === 0) {
                var r = playlists.createWithTracks(name, entries.map(function (e) { return e.id }))
                return r.ok ? "" : r.error
            }
            savingEntries = entries
            savingName = name
            savingQueue = true
            toast("Agregando " + temps.length + (temps.length === 1 ? " canci\u00f3n" : " canciones") + " a la biblioteca\u2026", 3000)
            scanner.addDropped(temps.map(function (e) { return e.path }))
            return ""
        })
    }
    // Ya agregadas: la lista se crea con los ids reales, en el orden de la cola (si el nombre existe: «Nombre (2)»…)
    function finishSavingQueue(result) {
        var info = result || {}
        var why = info.excluded_files > 0 ? info.excluded_files + " est\u00e1n en carpetas que quitaste de la biblioteca"
                : info.errors > 0 ? info.errors + " no se pudieron leer" : "no se encontraron tras agregarlas"
        var temps = savingEntries.filter(function (e) { return e.temp })
        var real = scanner.idsForPaths(temps.map(function (e) { return e.path }))
        var ids = []
        var next = 0
        for (var i = 0; i < savingEntries.length; i++) {
            var id = savingEntries[i].temp ? real[next++] : savingEntries[i].id
            if (id > 0) ids.push(id)
        }
        var missing = savingEntries.length - ids.length
        if (ids.length === 0) {
            toast("No se pudo agregar ninguna canci\u00f3n a la biblioteca (" + why + "): la lista no se guard\u00f3", 6000)
            return
        }
        for (var n = 1; n <= 30; n++) {
            var name = n === 1 ? savingName : savingName + " (" + n + ")"
            var created = playlists.createWithTracks(name, ids)
            if (created.ok) {
                var note = missing > 0 ? "; " + missing + " no se pudieron agregar a la biblioteca (" + why + ")" : ""
                if (info.reincluded && info.reincluded.length > 0) {
                    var names = info.reincluded.map(function (p) { return String(p).split(/[\\/]/).filter(function (s) { return s !== "" }).pop() })
                    note += ". Se volvi\u00f3 a incluir en la biblioteca: " + names.join(", ")
                }
                if (note !== "") toast("Lista \u00ab" + name + "\u00bb creada con " + ids.length + " canciones" + note, 7000)
                return
            }
        }
        toast("No se pudo crear la lista", 4000)
    }
    Connections {
        target: scanner
        enabled: win.savingQueue
        function onDropFinished(result) {
            win.savingQueue = false
            Theme.dataRevision++
            win.finishSavingQueue(result)
        }
        function onDropError(message) {
            win.savingQueue = false
            win.toast(message, 5000)
        }
    }
    function showPlaylistPicker(ids) { playlistPicker.openFor(ids) }
    function pickerNewList(ids) {
        namePrompt.ask("Nueva lista de reproducci\u00f3n", "", "Crear y agregar", function (name) {
            var r = playlists.createWithTracks(name, ids)
            return r.ok ? "" : r.error
        })
    }
    function showTrackMenu(ids, allowDelete) {
        trackMenu.ids = ids
        trackMenu.allowDelete = !!allowDelete        // «Eliminar archivo» solo en Por revisar
        trackMenu.popup()
    }
    function showPlaylistMenu(id, name) { playlistMenu.openFor(id, name) }
    function editTags(ids) {
        for (var i = 0; i < ids.length; i++) {
            if (ids[i] < 0) {
                toast("Las canciones que solo se reproducen (sin agregarlas a la biblioteca) no se pueden editar", 4000)
                return
            }
        }
        if (ids.length > 0) tagEditor.openFor(ids, 0, "")
    }
    function editArtistTags(artistId, name) {
        var ids = library.artistTrackIds(artistId)
        if (ids.length > 0) tagEditor.openFor(ids, artistId, name)
    }
    function clearSearch() {
        searchField.text = ""
        searchField.forceActiveFocus()
    }
    function rescanReview(page) {
        page.rescanning = true
        win.reviewTarget = page
        library.rescanReview()
    }
    property var reviewTarget: null
    function dismissReview(n) {
        confirmDialog.ask("Vaciar «Por revisar»", "Se quitar\u00e1n " + Theme.plural(n, "pista", "pistas") + " de esta lista. No se modifica ning\u00fan archivo ni tag y siguen en tu biblioteca; podr\u00e1s restaurarlas con \u00abRestaurar descartadas\u00bb.", "Vaciar lista", function () {
            var removed = library.dismissReview()
            Theme.dataRevision++
            toast("Lista vaciada (" + Theme.plural(removed, "pista", "pistas") + ")", 3500)
        })
    }
    // Quitar canciones de la biblioteca (NO toca los archivos; se excluyen de «Buscar música»), con confirmación.
    // También salen de la lista «Reproduciendo» y de las listas de reproducción.
    // `label` (opcional) describe lo que se quita (p. ej. el álbum); `whole` = era todo el álbum que se estaba viendo
    function confirmRemoveFromLibrary(ids, label, whole) {
        if (!ids || ids.length === 0) return
        var many = ids.length > 1
        var what
        if (label) what = label
        else if (many) what = ids.length + " canciones"
        else {
            var info = library.trackInfo(ids[0])
            if (!info.id) {
                if (ids[0] < 0) toast("Esa canci\u00f3n solo se est\u00e1 reproduciendo: no est\u00e1 en la biblioteca", 4000)
                return
            }
            what = info.artist + " \u2014 " + info.title + "\n" + info.path
        }
        confirmDialog.ask("Quitar de la biblioteca",
            (many ? "Se quitar\u00e1n" : "Se quitar\u00e1") + " de la biblioteca, de la lista \u00abReproduciendo\u00bb y de las listas de reproducci\u00f3n donde est\u00e9n:\n\n" + what
            + "\n\nLos archivos NO se borran: siguen en el disco. No volver\u00e1n a aparecer al buscar m\u00fasica, salvo que los vuelvas a incluir en Archivo \u25b8 Carpetas de la biblioteca.",
            "Quitar de la biblioteca", function () {
                player.forgetTracks(ids)
                var r = library.removeFromLibrary(ids)
                Theme.dataRevision++
                toast(r.message, 4000)
                if (whole) leaveRemovedAlbum()
            })
    }
    // Tras quitar un álbum completo la página ya no tiene nada que mostrar: volver atrás (o a Álbumes)
    function leaveRemovedAlbum() {
        if (canBack) back()
        else showSection("albums")
    }
    // Eliminar el archivo de UNA canción (a la papelera del sistema), con confirmación
    function confirmDeleteFile(id) {
        var info = library.trackInfo(id)
        if (!info.id) return
        confirmDialog.ask("Eliminar archivo", "Se mover\u00e1 a la papelera del sistema y se quitar\u00e1 de la biblioteca:\n\n" + info.artist + " \u2014 " + info.title + "\n" + info.path + "\n\nPodr\u00e1s recuperarlo desde la papelera.", "Mover a la papelera", function () {
            player.forgetTracks([id])
            var r = library.deleteTrackFile(id)
            Theme.dataRevision++
            toast(r.message, 4000)
        })
    }
    function restoreReview() {
        var n = library.restoreDismissed()
        Theme.dataRevision++
        toast(n + " restauradas; las que sigan incompletas vuelven a la lista", 3500)
    }
    function toast(msg, ms) {
        toastText.text = msg
        toastBox.opacity = 1
        toastTimer.interval = ms || 2600
        toastTimer.restart()
    }
    // "3 archivos actualizados" / con fallos: indica el primero
    function editSummary(result) {
        var n = result.updated || 0
        var failed = result.failed || []
        var first = failed.length > 0 ? failed[0] : null
        var detail = ""
        if (first) {
            var name = first.path ? first.path.split(/[\\/]/).pop() + " \u2014 " : ""
            detail = name + first.message
        }
        if (n === 0 && first) return "No se pudo actualizar ning\u00fan archivo: " + detail
        var text = n === 1 ? "1 archivo actualizado" : n + " archivos actualizados"
        if (first) text += " \u00b7 " + (failed.length === 1 ? "1 fall\u00f3" : failed.length + " fallaron") + ": " + detail
        if ((result.pending || 0) > 0)
            text += " \u00b7 " + (result.pending === 1 ? "la canci\u00f3n que suena se guardar\u00e1 en su archivo al terminar"
                                                         : result.pending + " canciones se guardar\u00e1n en su archivo al terminar de sonar")
        return text
    }

    Component { id: homeComp; HomePage { onPlayOneRequested: (id) => win.playOne(id); onAlbumClicked: (id) => win.openAlbum(id); onArtistClicked: (id, name) => win.openArtist(id, name); onPlaylistClicked: (id) => win.openPlaylist(id); onMenuRequested: (ids) => win.showTrackMenu(ids) } }
    Component { id: albumsComp; AlbumsPage { onPlayOneRequested: (id) => win.playOne(id); onMenuRequested: (ids) => win.showTrackMenu(ids); onAlbumClicked: (id) => win.openAlbum(id); onNeedInternet: win.openInternetSettings(); onEditArtistRequested: (id, name) => win.editArtistTags(id, name) } }
    Component { id: albumComp; AlbumDetail { onEditRequested: (ids) => win.editTags(ids); onMenuRequested: (ids) => win.showTrackMenu(ids); onListRequested: (ids) => win.showPlaylistPicker(ids); onNewListRequested: (ids) => win.pickerNewList(ids); onRemoveRequested: (ids, label, whole) => win.confirmRemoveFromLibrary(ids, label, whole); onLookupRequested: (id, ids, unknown) => win.lookupAlbum(id, ids, unknown); onPlayOneRequested: (id) => win.playOne(id); onArtistRequested: (id, name) => win.openArtist(id, name) } }
    Component { id: artistsComp; ArtistsPage { onArtistClicked: (id, name) => win.openArtist(id, name); onMenuRequested: (ids) => win.showTrackMenu(ids) } }
    Component {
        id: reviewComp
        TrackListPage {
            heading: "Por revisar"
            hint: "sin artista en los tags, deducidos del nombre del archivo o con posible archivo dañado"
            id: reviewPage
            property bool rescanning: false
            property int dismissed: (Theme.dataRevision, library.dismissedCount())
            items: (Theme.dataRevision, library.incomplete())
            onEditRequested: (ids) => win.editTags(ids)
            onMenuRequested: (ids) => win.showTrackMenu(ids, true)
            onPlayOneRequested: (id) => win.playOne(id)
            actions: [
                PillButton {
                    label: reviewPage.rescanning ? "Re-escaneando\u2026" : "Re-escanear tags"
                    enabled: !reviewPage.rescanning && reviewPage.items.length > 0
                    onClicked: win.rescanReview(reviewPage)
                },
                PillButton {
                    label: "Buscar duplicados\u2026"
                    onClicked: duplicatesDialog.openDialog()
                },
                PillButton {
                    label: "Vaciar lista"
                    enabled: reviewPage.items.length > 0
                    onClicked: win.dismissReview(reviewPage.items.length)
                },
                PillButton {
                    visible: reviewPage.dismissed > 0
                    label: "Restaurar descartadas (" + reviewPage.dismissed + ")"
                    onClicked: win.restoreReview()
                }
            ]
        }
    }
    Component {
        id: searchComp
        SearchPage {
            onPlayOneRequested: (id) => win.playOne(id)
            onAlbumClicked: (id) => win.openAlbum(id)
            onArtistClicked: (id, name) => win.openArtist(id, name)
            onEditRequested: (ids) => win.editTags(ids)
            onMenuRequested: (ids) => win.showTrackMenu(ids)
            onListRequested: (ids) => win.showPlaylistPicker(ids)
            onNewListRequested: (ids) => win.pickerNewList(ids)
            onRemoveRequested: (ids, label, whole) => win.confirmRemoveFromLibrary(ids, label, whole)
            onLookupRequested: (id, ids, unknown) => win.lookupAlbum(id, ids, unknown)
        }
    }
    Component {
        id: queueComp
        QueuePage {
            panel: true
            onEditRequested: (ids) => win.editTags(ids)
            onMenuRequested: (ids) => win.showTrackMenu(ids)
            onSaveRequested: win.saveQueueAsPlaylist()
        }
    }
    Component { id: lyricsComp; LyricsPage { onSettingsRequested: lyricsSettings.openDialog(); onNeedInternet: win.openInternetSettings() } }
    Component { id: playlistsComp; PlaylistsPage { onOpenPlaylist: (id) => win.openPlaylist(id); onNewRequested: win.newPlaylist(); onFoldersRequested: folderListsDialog.openDialog(); onMenuRequested: (id, name) => win.showPlaylistMenu(id, name) } }
    Component {
        id: playlistComp
        PlaylistDetail {
            onMenuRequested: (ids) => win.showTrackMenu(ids)
            onEditRequested: (ids) => win.editTags(ids)
            onRenameRequested: (id, name) => win.renamePlaylist(id, name)
            onDeleteRequested: (id, name) => win.deletePlaylist(id, name)
        }
    }

    ColumnLayout {
        enabled: !DragState.inputBlocked        // con el editor de tags abierto, nada de lo que hay detrás recibe el ratón
        id: fullUi
        visible: !win.miniMode
        anchors.fill: parent
        spacing: 0

        RowLayout {
            Layout.fillWidth: true
            Layout.fillHeight: true
            spacing: 0

        // Barra lateral de iconos: el texto de cada botón es su tooltip
        Rectangle {
            id: sidebarRail
            Layout.preferredWidth: win.sidebarWidth
            Layout.fillHeight: true
            color: Theme.sidebar

            Flickable {
                id: railScroll
                anchors { left: parent.left; right: parent.right; top: parent.top; bottom: onlineBadge.top; topMargin: 16 }
                contentHeight: railColumn.height
                clip: true
                interactive: contentHeight > height
                boundsBehavior: Flickable.StopAtBounds

                Column {
                    id: railColumn
                    width: railScroll.width
                    spacing: 4
                    Item {
                        width: parent.width
                        height: 52
                        Image {
                            source: "../icon.png"
                            width: 40
                            height: 40
                            anchors.centerIn: parent
                            sourceSize: Qt.size(80, 80)
                            smooth: true
                            mipmap: true
                        }
                        MouseArea { id: logoMouse; anchors.fill: parent; hoverEnabled: true }
                        AppToolTip {
                            visible: logoMouse.containsMouse
                            text: "Sonoteca\n" + win.stats.tracks + " pistas \u00b7 " + win.stats.artists + " artistas\n" + Theme.fmtLong(win.stats.seconds)
                            x: parent.width + 2
                            y: (parent.height - height) / 2
                        }
                    }
                    Item { width: 1; height: 8 }
                    SideButton {
                        width: parent.width
                        label: "Inicio"
                        icon: Theme.iconHome
                        active: win.section === "home"
                        onClicked: win.showSection("home")
                    }
                    SideButton {
                        width: parent.width
                        label: "\u00c1lbumes"
                        icon: Theme.iconAlbum
                        active: win.section === "albums"
                        onClicked: win.showSection("albums")
                    }
                    SideButton {
                        width: parent.width
                        label: "Artistas"
                        icon: Theme.iconArtist
                        active: win.section === "artists"
                        onClicked: win.showSection("artists")
                    }
                    Item {
                        id: listsGroup
                        width: parent.width
                        property bool expanded: false
                        readonly property bool open: expanded || DragState.active   // al arrastrar se despliega para poder soltar
                        height: listsHead.height + (open ? listsBox.height : 0)
                        SideButton {
                            id: listsHead
                            width: parent.width
                            label: "Listas"
                            icon: Theme.iconList
                            badge: playlists.count > 0 ? playlists.count : ""
                            active: win.section === "playlists"
                            onClicked: win.showSection("playlists")
                        }
                        Rectangle {
                            id: listsChevron
                            width: 20
                            height: 20
                            radius: 10
                            color: chevMouse.containsMouse ? Theme.surfaceHover : "transparent"
                            anchors { right: parent.right; rightMargin: 2; bottom: listsHead.bottom; bottomMargin: 0 }
                            Text {
                                anchors.centerIn: parent
                                text: listsGroup.open ? "\u25be" : "\u25b8"
                                color: Theme.textDim
                                font.pixelSize: 12
                            }
                            MouseArea {
                                id: chevMouse
                                anchors.fill: parent
                                hoverEnabled: true
                                cursorShape: Qt.PointingHandCursor
                                onClicked: listsGroup.expanded = !listsGroup.expanded
                            }
                            AppToolTip {
                                visible: chevMouse.containsMouse
                                text: listsGroup.open ? "Plegar las listas" : "Desplegar las listas"
                                x: parent.width + 6
                                y: (parent.height - height) / 2
                            }
                        }
                        Flickable {
                            id: listsBox
                            visible: listsGroup.open
                            y: listsHead.height
                            width: parent.width
                            height: Math.min(contentHeight, 220)
                            contentHeight: listsCol.height
                            clip: true
                            Column {
                                id: listsCol
                                width: listsBox.width
                                Text {
                                    visible: playlists.count === 0
                                    width: parent.width
                                    height: 36
                                    horizontalAlignment: Text.AlignHCenter
                                    verticalAlignment: Text.AlignVCenter
                                    text: "Sin listas"
                                    color: Theme.textDim
                                    font.pixelSize: 11
                                }
                                Repeater {
                                    model: (playlists.revision, playlists.lists())
                                    delegate: Item {
                                        id: listItem
                                        width: listsCol.width
                                        height: 48
                                        readonly property bool dropHover: DragState.active && over(DragState.sceneX, DragState.sceneY)
                                        function over(x, y) {
                                            var p = listItem.mapFromItem(null, x, y)
                                            return p.x >= 0 && p.y >= 0 && p.x <= listItem.width && p.y <= listItem.height
                                        }
                                        onDropHoverChanged: {
                                            if (dropHover) DragState.hoverListId = modelData.id
                                            else if (DragState.hoverListId === modelData.id) DragState.hoverListId = 0
                                        }
                                        Rectangle {
                                            width: 44
                                            height: 44
                                            anchors.centerIn: parent
                                            radius: 8
                                            color: listItem.dropHover ? Qt.alpha(Theme.accent, 0.3) : (listMouse.containsMouse ? Theme.surfaceHover : "transparent")
                                            border.width: listItem.dropHover ? 1 : 0
                                            border.color: Theme.accent
                                        }
                                        PlaylistCover {
                                            width: 34
                                            height: 34
                                            anchors.centerIn: parent
                                            fallback: Theme.coverColor(modelData.id)
                                            albumIds: (playlists.revision, Theme.dataRevision, playlists.coverAlbums(modelData.id))
                                        }
                                        MouseArea {
                                            id: listMouse
                                            anchors.fill: parent
                                            hoverEnabled: true
                                            cursorShape: Qt.PointingHandCursor
                                            onClicked: win.openPlaylist(modelData.id)
                                        }
                                        AppToolTip {
                                            visible: listMouse.containsMouse && !DragState.active
                                            text: modelData.name + "  \u00b7  " + Theme.plural(modelData.tracks, "canci\u00f3n", "canciones")
                                            x: listItem.width + 2
                                            y: (listItem.height - height) / 2
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SideButton {
                        width: parent.width
                        label: win.queuePanelShown ? "Reproduciendo \u00b7 ocultar el panel" : "Reproduciendo \u00b7 mostrar el panel"
                        icon: Theme.iconQueue
                        badge: player.queueLength > 0 ? player.queueLength : ""
                        active: win.queuePanelShown
                        onClicked: win.toggleQueue()
                    }
                    SideButton {
                        width: parent.width
                        label: win.lyricsPanelShown ? "Letra \u00b7 volver a Reproduciendo" : "Letra"
                        icon: Theme.iconLyrics
                        active: win.lyricsPanelShown
                        onClicked: win.toggleLyrics()
                    }
                    SideButton {
                        width: parent.width
                        label: "Por revisar"
                        icon: Theme.iconReview
                        badge: win.stats.incomplete > 0 ? win.stats.incomplete : ""
                        active: win.section === "review"
                        onClicked: win.showSection("review")
                    }
                }
            }

            // Estado de la conexión (clic = alternar modo en línea / sin conexión)
            Item {
                id: onlineBadge
                property string text: online.offline ? "Sin conexi\u00f3n" : "En l\u00ednea"
                width: parent.width
                height: 52
                anchors { left: parent.left; bottom: parent.bottom; bottomMargin: 12 }
                Rectangle {
                    width: 48
                    height: 44
                    anchors.centerIn: parent
                    radius: 12
                    color: badgeMouse.containsMouse ? Theme.surfaceHover : "transparent"
                }
                Icon {
                    anchors.centerIn: parent
                    svg: Theme.iconGlobe
                    size: 24
                    color: online.offline ? Theme.textFaint : Theme.accent
                }
                Rectangle {   // punto de estado
                    width: 8
                    height: 8
                    radius: 4
                    x: parent.width / 2 + 8
                    y: 12
                    color: online.offline ? Theme.textFaint : Theme.accent
                    border.color: Theme.sidebar
                    border.width: 1
                }
                MouseArea {
                    id: badgeMouse
                    anchors.fill: parent
                    hoverEnabled: true
                    cursorShape: Qt.PointingHandCursor
                    onClicked: online.setOffline(!online.offline)
                }
                AppToolTip {
                    visible: badgeMouse.containsMouse
                    text: onlineBadge.text + (online.offline ? "\nClic para volver al modo en l\u00ednea" : "\nClic para pasar al modo sin conexi\u00f3n")
                    x: parent.width + 2
                    y: (parent.height - height) / 2
                }
            }
        }

        ColumnLayout {
            Layout.fillWidth: true
            Layout.fillHeight: true
            spacing: 0

            Item {
                Layout.fillWidth: true
                Layout.preferredHeight: 68

                Row {
                    id: navButtons
                    x: 24
                    spacing: 8
                    anchors.verticalCenter: parent.verticalCenter
                    Rectangle {
                        id: backBtn
                        width: 40; height: 40; radius: 20
                        opacity: win.canBack ? 1 : 0.35
                        color: backMouse.containsMouse && win.canBack ? Theme.surfaceHover : Theme.surface
                        Behavior on color { ColorAnimation { duration: Theme.fast } }
                        Text { anchors.centerIn: parent; text: "\u2039"; color: Theme.text; font.pixelSize: 28 }
                        MouseArea {
                            id: backMouse
                            anchors.fill: parent
                            hoverEnabled: true
                            enabled: win.canBack
                            cursorShape: Qt.PointingHandCursor
                            onClicked: win.back()
                        }
                    }
                    Rectangle {
                        id: forwardBtn
                        width: 40; height: 40; radius: 20
                        opacity: win.canForward ? 1 : 0.35
                        color: forwardMouse.containsMouse && win.canForward ? Theme.surfaceHover : Theme.surface
                        Behavior on color { ColorAnimation { duration: Theme.fast } }
                        Text { anchors.centerIn: parent; text: "\u203a"; color: Theme.text; font.pixelSize: 28 }
                        MouseArea {
                            id: forwardMouse
                            anchors.fill: parent
                            hoverEnabled: true
                            enabled: win.canForward
                            cursorShape: Qt.PointingHandCursor
                            onClicked: win.forward()
                        }
                    }
                }
                TextField {
                    id: searchField
                    anchors.verticalCenter: parent.verticalCenter
                    x: navButtons.x + navButtons.width + 16
                    width: Math.min(420, parent.width - x - 24)
                    implicitHeight: 40
                    placeholderText: "Buscar canción, artista o álbum"
                    placeholderTextColor: Theme.textDim
                    color: Theme.text
                    font.pixelSize: 14
                    leftPadding: 18
                    rightPadding: 44
                    Keys.onEscapePressed: win.clearSearch()
                    background: Rectangle {
                        radius: 20
                        color: searchField.activeFocus ? Theme.border : Theme.surface
                        border.width: searchField.activeFocus ? 1 : 0
                        border.color: Theme.accent
                        Behavior on color { ColorAnimation { duration: Theme.fast } }
                    }
                    onTextChanged: debounce.restart()

                    // Botón "x" dentro del campo para limpiar la búsqueda
                    Item {
                        id: clearBtn
                        visible: searchField.text.length > 0
                        width: 28
                        height: 28
                        anchors { right: parent.right; rightMargin: 8; verticalCenter: parent.verticalCenter }
                        Rectangle {
                            anchors.fill: parent
                            radius: 14
                            color: clearMouse.containsMouse ? Theme.surfaceHover : "transparent"
                            Behavior on color { ColorAnimation { duration: Theme.fast } }
                        }
                        Icon {
                            anchors.centerIn: parent
                            svg: Theme.iconClose
                            size: 14
                            color: clearMouse.containsMouse ? Theme.text : Theme.textDim
                        }
                        MouseArea {
                            id: clearMouse
                            anchors.fill: parent
                            hoverEnabled: true
                            cursorShape: Qt.PointingHandCursor
                            onClicked: win.clearSearch()
                        }
                    }
                }
                Timer { id: debounce; interval: 160; onTriggered: win.runSearch(searchField.text.trim()) }
            }

            StackView {
                id: stack
                Layout.fillWidth: true
                Layout.fillHeight: true
                initialItem: homeComp

                pushEnter: Transition {
                    ParallelAnimation {
                        NumberAnimation { property: "opacity"; from: 0; to: 1; duration: 240 }
                        NumberAnimation { property: "x"; from: 48; to: 0; duration: 280; easing.type: Easing.OutCubic }
                    }
                }
                pushExit: Transition { NumberAnimation { property: "opacity"; from: 1; to: 0; duration: 160 } }
                popEnter: Transition {
                    ParallelAnimation {
                        NumberAnimation { property: "opacity"; from: 0; to: 1; duration: 240 }
                        NumberAnimation { property: "x"; from: -48; to: 0; duration: 280; easing.type: Easing.OutCubic }
                    }
                }
                popExit: Transition { NumberAnimation { property: "opacity"; from: 1; to: 0; duration: 160 } }
                replaceEnter: Transition { NumberAnimation { property: "opacity"; from: 0; to: 1; duration: 240 } }
                replaceExit: Transition { NumberAnimation { property: "opacity"; from: 1; to: 0; duration: 120 } }
            }
        }

        Rectangle {
            id: rightPanel
            readonly property int fullWidth: Math.round(Math.min(400, Math.max(300, win.width * 0.28)))
            Layout.preferredWidth: win.rightCollapsed ? 0 : fullWidth
            Layout.fillHeight: true
            color: Theme.sidebar
            clip: true
            visible: Layout.preferredWidth > 0
            Behavior on Layout.preferredWidth { NumberAnimation { duration: 220; easing.type: Easing.OutCubic } }
            // La lista siempre está cargada (conserva su estado); la letra se carga solo cuando se muestra
            Loader {
                id: queueLoader
                width: rightPanel.fullWidth
                height: parent.height
                visible: win.rightMode === "queue"
                sourceComponent: queueComp
            }
            Loader {
                id: lyricsLoader
                active: win.rightMode === "lyrics"
                width: rightPanel.fullWidth
                height: parent.height
                sourceComponent: LyricsPage {
                    panel: true
                    autoSearch: true   // con internet, busca sola la letra de la canción que suena
                    onCloseRequested: win.toggleLyrics()
                    onSettingsRequested: lyricsSettings.openDialog()
                    onNeedInternet: win.openInternetSettings()
                }
            }
        }
        }

        PlayerBar {
            id: playerBar
            Layout.fillWidth: true
            Layout.preferredHeight: player.hasTrack ? 88 : 0
            visible: Layout.preferredHeight > 0
            videoOpen: win.videoOpen
            onVideoToggled: win.videoOpen = !win.videoOpen
            onMiniRequested: win.enterMini()
            onArtistRequested: (id, name) => win.openArtist(id, name)
            onAlbumRequested: (id) => win.openAlbum(id)
            Behavior on Layout.preferredHeight { NumberAnimation { duration: 260; easing.type: Easing.OutCubic } }
        }
    }

    // Video: cubre el área de contenido (a la derecha de la barra lateral)
    Rectangle {
        id: videoPane
        visible: !win.miniMode && player.isVideo && win.videoOpen
        color: "#000000"
        z: 5
        anchors { left: parent.left; leftMargin: win.sidebarWidth; right: parent.right; rightMargin: rightPanel.visible ? rightPanel.width : 0; top: parent.top; topMargin: 68; bottom: parent.bottom; bottomMargin: playerBar.height }
        VideoOutput { id: videoOut; anchors.fill: parent; fillMode: VideoOutput.PreserveAspectFit }
        Component.onCompleted: player.setVideoSink(videoOut.videoSink)
    }

    MiniPlayer {
        id: miniPlayer
        anchors.fill: parent
        visible: win.miniMode
        onRestoreRequested: win.exitMini()
    }

    Connections {
        target: NavBus
        function onAlbumRequested(albumId) { win.openAlbum(albumId) }
        function onArtistRequested(artistId, name) { win.openArtist(artistId, name) }
    }      // enlaces de álbum en las filas
    TagEditor { id: tagEditor }
    Binding { target: DragState; property: "inputBlocked"; value: tagEditor.visible || tagEditor.opened || albumLookup.visible || albumLookup.opened }   // también aquí, por si el aviso del propio editor no llega
    TrackMenu { id: trackMenu; onRemoveRequested: (ids) => win.confirmRemoveFromLibrary(ids); onDeleteRequested: (id) => win.confirmDeleteFile(id); onArtistRequested: (id, name) => win.openArtist(id, name); onAlbumRequested: (id) => win.openAlbum(id); onLyricsRequested: (id) => win.showLyrics(id); onEditRequested: (ids) => win.editTags(ids); onListPickerRequested: (ids) => win.showPlaylistPicker(ids) }
    PlaylistMenu { id: playlistMenu; onRenameRequested: (id, name) => win.renamePlaylist(id, name); onDeleteRequested: (id, name) => win.deletePlaylist(id, name) }
    DropDialog { id: dropDialog }
    // Archivos o carpetas soltados desde el Finder o el explorador (los arrastres internos de canciones no usan DropArea)
    DropArea {
        anchors.fill: parent
        onDropped: (drop) => {
            if (!drop.hasUrls || dropDialog.visible) return
            var list = []
            for (var i = 0; i < drop.urls.length; i++) list.push(drop.urls[i].toString())
            dropDialog.openFor(list)
        }
    }
    MigrationNoticeDialog { id: migrationNotice }
    NamePrompt { id: namePrompt }
    ConfirmDialog { id: confirmDialog }
    PlaylistPicker { id: playlistPicker; onNewRequested: (ids) => win.pickerNewList(ids); onDuplicatesFound: (listId, ids, count) => duplicateDialog.openFor(listId, ids, count) }
    DuplicateInListDialog { id: duplicateDialog; onFailed: (text) => win.toast(text) }
    Connections {
        target: playlists
        function onMessage(message) { win.toast(message, 3000) }
    }
    OnlineSettings { id: onlineSettings }
    LyricsSettings { id: lyricsSettings }
    ScanDialog {
        id: scanDialog
        onFinished: (added) => {
            Theme.dataRevision++
            win.cleanup()
            win.toast(added > 0 ? added + " canciones a\u00f1adidas" : "No hay canciones nuevas")
            if (added > 0) {
                win.showSection("artists")   // tras «Buscar música» se muestra la sección Artistas
                harvestDialog.offer(false)   // portadas y fotos de lo bien identificado, avisando cuánto tardará
            }
        }
    }
    FolderListsDialog {
        id: folderListsDialog
        onToastRequested: (text) => win.toast(text, 5000)
    }
    LibraryFoldersDialog {
        id: foldersDialog
        onToastRequested: (text) => win.toast(text, 5000)
    }
    Connections {
        target: libraryFolders
        function onChanged() { Theme.dataRevision++ }   // se quitó o se volvió a incluir algo: refrescar las páginas
    }
    ServersDialog {
        id: serversDialog
        onToastRequested: (text) => win.toast(text, 4000)
    }
    HarvestDialog {
        id: harvestDialog
        onToastRequested: (text) => win.toast(text, 6000)
        onInternetRequested: win.openInternetSettings()
    }
    DuplicatesDialog {
        id: duplicatesDialog
        onFinished: (r) => { Theme.dataRevision++; toast((r.deleted ? r.deleted.length : 0) + " duplicados a la papelera", 4000) }
    }
    LibraryTransfer {
        id: transfer
        onToastRequested: (text, ms) => win.toast(text, ms)
    }
    AlbumLookup { id: albumLookup }

    Connections {
        target: online
        function onOnlineError(message) { if (!albumLookup.visible) win.toast(message, 6000) }
    }

    Connections {
        target: library
        function onEditProgress(done, total) {
            tagEditor.done = done
            tagEditor.total = total
        }
        function onRescanFinished(result) {
            if (win.reviewTarget) win.reviewTarget.rescanning = false
            Theme.dataRevision++
            if (result.error) { win.toast("No se pudo re-escanear: " + result.error, 6000); return }
            var msg = result.resolved + " de " + Theme.plural(result.total, "pista", "pistas") + " ya no necesitan revisi\u00f3n"
            if (result.missing > 0) msg += " \u00b7 " + Theme.plural(result.missing, "archivo ausente", "archivos ausentes")
            if (result.errors > 0) msg += " \u00b7 " + Theme.plural(result.errors, "error de lectura", "errores de lectura")
            win.toast(msg, 6000)
        }
        function onEditFinished(result) {
            tagEditor.close()      // sin ventana de resultado: solo un aviso breve
            tagEditor.step = 0
            win.toast(win.editSummary(result), ((result.failed && result.failed.length > 0) || result.pending > 0) ? 8000 : 3000)
            Theme.dataRevision++   // todas las páginas se vuelven a consultar
            player.refreshCurrent()   // la barra de reproducción muestra los tags nuevos
            // Si el álbum abierto cambió de identidad (p. ej. se renombró), seguir al nuevo
            var page = stack.currentItem
            if (page && page.albumId !== undefined && !library.album(page.albumId).id) {
                if (result.albumId) win.replaceCurrent({ t: "album", id: result.albumId, from: win.section })
                else win.back()
            }
        }
    }

    Connections {
        target: player
        function onCurrentChanged() { win.videoOpen = player.isVideo }
        function onQueueMessage(message) { win.toast(message, 3500) }
        function onErrorMessage(message) { win.toast(message, 5000) }
    }

    Connections {
        target: DragState
        function onDropOnList(listId, ids) {
            var dup = playlists.existingCount(listId, ids)
            if (dup > 0) { duplicateDialog.openFor(listId, ids, dup); return }      // ya estaba: preguntar
            var r = playlists.addTracks(listId, ids)
            if (!r.ok) win.toast(r.error)
        }
    }
    Rectangle {   // etiqueta que sigue al puntero mientras se arrastra una canción
        id: dragGhost
        parent: Overlay.overlay
        z: 2000
        visible: DragState.active && !DragState.inputBlocked
        enabled: false
        x: DragState.sceneX + 14
        y: DragState.sceneY + 8
        width: Math.min(ghostText.implicitWidth + 24, 280)
        height: 30
        radius: 15
        color: Theme.surface
        border.color: Theme.accent
        border.width: 1
        opacity: 0.95
        Text {
            id: ghostText
            anchors { fill: parent; leftMargin: 12; rightMargin: 12 }
            verticalAlignment: Text.AlignVCenter
            text: "\u266a " + DragState.label
            color: Theme.text
            font.pixelSize: 13
            elide: Text.ElideRight
        }
    }
    Rectangle {
        id: toastBox
        opacity: 0
        visible: opacity > 0
        anchors { horizontalCenter: parent.horizontalCenter; top: parent.top; topMargin: 20 }      // arriba: abajo lo tapa la barra de reproducción
        z: 100
        width: toastText.width + 40
        height: toastText.height + 26
        radius: 16
        color: Theme.border
        border.color: Theme.accent
        border.width: 1
        Behavior on opacity { NumberAnimation { duration: 220 } }
        Text {
            id: toastText
            anchors.centerIn: parent
            width: Math.min(implicitWidth, win.width - (win.miniMode ? 60 : 200))
            wrapMode: Text.WrapAtWordBoundaryOrAnywhere
            horizontalAlignment: Text.AlignHCenter
            color: Theme.text
            font.pixelSize: 14
        }
        Timer { id: toastTimer; interval: 2200; onTriggered: toastBox.opacity = 0 }
    }
}
