import QtQuick
import QtQuick.Controls
import "."

// Menú de clic derecho sobre una o varias canciones
AppMenu {
    id: root
    property var ids: []
    signal editRequested(var ids)
    signal listPickerRequested(var ids)
    signal lyricsRequested(int id)
    signal artistRequested(int artistId, string name)
    signal albumRequested(int albumId)
    signal removeRequested(var ids)      // quitar de la biblioteca (no toca los archivos)
    signal deleteRequested(int id)       // eliminar el archivo (solo en «Por revisar», de uno en uno)
    property bool allowDelete: false
    // Alguna es una pista temporal de «Solo reproducir» (id negativo): no está en la biblioteca, no hay tags ni listas que tocar
    readonly property bool hasTemp: {
        for (var i = 0; i < ids.length; i++) if (ids[i] < 0) return true
        return false
    }
    // Datos de la canción (solo con una seleccionada) para los enlaces al artista y al álbum
    readonly property var info: ids.length === 1 ? library.trackInfo(ids[0]) : ({})
    // Si son TODAS las pistas de un álbum (caja de álbum): «Reproducir ahora» vacía la lista y el panel lleva el nombre del álbum
    readonly property int wholeAlbum: ids.length > 1 ? library.wholeAlbumOf(ids) : 0

    // «Reproducir ahora»: conserva la lista y pone estas canciones de primeras (también con Aleatorio)
    function playNow() { player.playFirst(ids) }
    // «Vaciar y reproducir»: la lista queda solo con estas canciones
    function replaceAndPlay() {
        // Si son TODAS las pistas de un álbum, el panel «Reproduciendo» lleva su nombre (como al pulsar «Reproducir» en el álbum)
        var album = library.wholeAlbumOf(ids)
        if (album > 0 && player.shuffle) player.playShuffled("album:" + album, ids)
        else if (album > 0) player.playFrom("album:" + album, ids, 0)
        else player.playTrackIds(ids, 0)
    }
    function playLater() { player.playNext(ids) }
    function addToList() { player.addToQueue(ids) }
    function edit() { editRequested(ids) }
    property alias artistItem: artistItem   // para las pruebas
    property alias albumItem: albumItem
    property alias removeItem: removeItem

    AppMenuItem {
        text: root.wholeAlbum > 0 ? "Reproducir ahora (" + root.ids.length + " pistas)" : (root.ids.length > 1 ? "Reproducir ahora (" + root.ids.length + " pistas \u00b7 conserva la lista)" : "Reproducir ahora (conserva la lista)")
        onTriggered: { if (root.wholeAlbum > 0) root.replaceAndPlay(); else root.playNow() }
    }
    AppMenuItem {
        text: root.wholeAlbum > 0 ? "Reproducir ahora (" + root.ids.length + " pistas \u00b7 conserva la lista)" : (root.ids.length > 1 ? "Vaciar y reproducir (" + root.ids.length + " pistas)" : "Vaciar y reproducir")
        onTriggered: { if (root.wholeAlbum > 0) root.playNow(); else root.replaceAndPlay() }
    }
    AppMenuItem {
        text: "Reproducir a continuaci\u00f3n"
        enabled: player.queueLength > 0
        onTriggered: root.playLater()
    }
    AppMenuItem {
        text: player.queueLength > 0 ? "Agregar al final de la lista" : "Agregar a una lista temporal nueva"
        onTriggered: root.addToList()
    }
    AppMenuItem { text: "Agregar a una lista\u2026"; enabled: !root.hasTemp; onTriggered: root.listPickerRequested(root.ids) }
    AppMenuSeparator { }
    AppMenuItem {
        id: artistItem
        text: "Ir al artista"
        enabled: !!root.info.hasArtist
        onTriggered: root.artistRequested(root.info.artistId, root.info.artist)
    }
    AppMenuItem {
        id: albumItem
        text: "Ir al \u00e1lbum"
        enabled: !!root.info.hasAlbum
        onTriggered: root.albumRequested(root.info.albumId)
    }
    AppMenuSeparator { }
    AppMenuItem { text: "Ver letra"; enabled: root.ids.length === 1 && !root.hasTemp; onTriggered: root.lyricsRequested(root.ids[0]) }
    AppMenuItem { text: "Editar tags\u2026"; enabled: !root.hasTemp; onTriggered: root.edit() }
    AppMenuSeparator { }
    AppMenuItem {
        id: removeItem
        text: root.ids.length > 1 ? "Quitar de la biblioteca (" + root.ids.length + " pistas)\u2026" : "Quitar de la biblioteca\u2026"
        onTriggered: root.removeRequested(root.ids)
    }
    // Las opciones ocultas no deben ocupar espacio: alto 0 segun `allowDelete` (no segun `visible`, que es falso con el menu cerrado)
    AppMenuSeparator { visible: root.allowDelete; height: root.allowDelete ? implicitHeight : 0 }
    AppMenuItem {
        visible: root.allowDelete
        height: root.allowDelete ? implicitHeight : 0
        text: "Eliminar archivo (a la papelera)\u2026"
        enabled: root.ids.length === 1       // de uno en uno
        onTriggered: root.deleteRequested(root.ids[0])
    }
}
