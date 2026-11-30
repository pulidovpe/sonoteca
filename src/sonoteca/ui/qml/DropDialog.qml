import QtQuick
import QtQuick.Controls
import "."

// Lo soltado sobre la ventana (archivos o carpetas con música): agregarlo a la biblioteca (y, si se quiere, en una lista) o solo reproducirlo
Popup {
    id: root
    property var urls: []
    property var info: ({"count": 0, "folders": 0, "name": "", "external": false, "videos": 0})
    property string stage: "choose"        // choose | adding | done | error
    property int seen: 0
    property string current: ""
    property string error: ""
    property var result: ({"added": 0, "updated": 0, "errors": 0, "excluded": 0, "ids": []})
    property int listId: 0
    property string listName: ""
    // «Solo reproducir»: pistas temporales en el reproductor (en memoria, sin rastro en la biblioteca)
    property bool playOnlyAvailable: true

    function openFor(dropped) {
        info = scanner.inspectDrop(dropped)
        if (info.count === 0) {
            win.toast("No hay m\u00fasica (mp3, m4a o mp4) en lo que soltaste", 4000)
            return
        }
        urls = dropped
        stage = "choose"
        error = ""
        seen = 0
        current = ""
        listId = 0
        listName = ""
        makeList.checked = true
        nameField.reset(info.name, false)
        open()
    }
    function startAdd() {
        stage = "adding"
        seen = 0
        current = ""
        scanner.addDropped(urls)
    }
    // Crea la lista con lo agregado; si el nombre ya existe prueba «Nombre (2)», «Nombre (3)»…
    function finishList(ids) {
        if (!makeList.checked || ids.length === 0) return
        var base = nameField.text.trim() === "" ? info.name : nameField.text.trim()
        for (var n = 1; n <= 30; n++) {
            var name = n === 1 ? base : base + " (" + n + ")"
            var created = playlists.createWithTracks(name, ids)
            if (created.ok) {
                listId = created.id
                listName = name
                return
            }
        }
    }
    function summary() {
        return info.count + (info.count === 1 ? " canci\u00f3n" : " canciones")
            + (info.folders > 0 ? " (de " + info.folders + (info.folders === 1 ? " carpeta" : " carpetas") + ")" : "")
    }
    function doneText() {
        var text = result.added + (result.added === 1 ? " canci\u00f3n nueva" : " canciones nuevas")
        if (result.added === 0) text = "No hay canciones nuevas: ya estaban en la biblioteca"
        if (result.updated > 0) text += ", " + result.updated + " actualizadas"
        if (result.errors > 0) text += " (" + result.errors + " archivos con problemas)"
        text += "."
        if (result.reincluded && result.reincluded.length > 0)
            text += " Se volvi\u00f3 a incluir en la biblioteca: " + result.reincluded.map(function (p) { return String(p).split(/[\\/]/).filter(function (s) { return s !== "" }).pop() }).join(", ") + "."
        if (listName !== "") text += " Lista \u00ab" + listName + "\u00bb creada."
        return text
    }

    modal: true
    focus: true
    closePolicy: root.stage === "adding" ? Popup.NoAutoClose : (Popup.CloseOnEscape | Popup.CloseOnPressOutside)
    anchors.centerIn: Overlay.overlay
    width: 520
    padding: 24
    background: Rectangle { color: Theme.panel; radius: 12; border.color: Theme.border; border.width: 1 }
    Overlay.modal: Rectangle { color: Theme.scrim }
    enter: Transition { NumberAnimation { property: "opacity"; from: 0; to: 1; duration: 160 } }
    exit: Transition { NumberAnimation { property: "opacity"; from: 1; to: 0; duration: 120 } }

    Connections {
        target: scanner
        enabled: root.stage === "adding"
        function onDropProgress(count, path) {
            root.seen = count
            root.current = path
        }
        function onDropFinished(r) {
            root.result = r
            root.finishList(r.ids)
            Theme.dataRevision++
            root.stage = "done"
        }
        function onDropError(message) {
            root.error = message
            root.stage = "error"
        }
    }

    contentItem: Column {
        spacing: 14
        Text {
            width: parent.width
            text: root.stage === "done" ? "Listo" : (root.stage === "error" ? "No se pudo agregar" : (root.stage === "adding" ? "Agregando\u2026" : "Soltaste m\u00fasica"))
            color: Theme.text
            font.pixelSize: 20
            font.weight: Font.Bold
            wrapMode: Text.WordWrap
        }
        Text {
            visible: root.stage === "choose"
            width: parent.width
            text: root.summary() + ". \u00bfQu\u00e9 quieres hacer con ellas?"
            color: Theme.textDim
            font.pixelSize: 14
            wrapMode: Text.WordWrap
        }
        Text {
            visible: root.stage === "choose" && root.info.external
            width: parent.width
            text: "Est\u00e1n en un dispositivo externo (pendrive o CD): no se pueden agregar a la biblioteca porque dejar\u00edan de estar disponibles al desconectarlo."
            color: Theme.textFaint
            font.pixelSize: 13
            wrapMode: Text.WordWrap
        }
        AppCheck {
            id: makeList
            visible: root.stage === "choose" && !root.info.external
            text: "Crear tambi\u00e9n una lista con ellas"
            checked: true
        }
        EditorField {
            id: nameField
            visible: root.stage === "choose" && !root.info.external && makeList.checked
            width: parent.width
            label: "Nombre de la lista"
        }
        Text {
            visible: root.stage === "adding"
            width: parent.width
            text: root.seen + " archivos revisados"
            color: Theme.textDim
            font.pixelSize: 14
        }
        Text {
            visible: root.stage === "adding"
            width: parent.width
            text: root.current
            color: Theme.textFaint
            font.pixelSize: 12
            elide: Text.ElideMiddle
        }
        Text {
            visible: root.stage === "done"
            width: parent.width
            text: root.doneText()
            color: Theme.textDim
            font.pixelSize: 14
            wrapMode: Text.WordWrap
        }
        Text {
            visible: root.stage === "error"
            width: parent.width
            text: root.error
            color: Theme.textDim
            font.pixelSize: 14
            wrapMode: Text.WordWrap
        }
        Row {
            anchors.right: parent.right
            spacing: 10
            PillButton { visible: root.stage === "choose"; label: "Cancelar"; onClicked: root.close() }
            PillButton {
                visible: root.stage === "choose" && root.playOnlyAvailable
                label: "Solo reproducir"
                onClicked: { root.close(); player.playDropped(root.urls) }
            }
            PillButton {
                visible: root.stage === "choose"
                enabled: !root.info.external
                label: "Agregar a la biblioteca"
                primary: true
                onClicked: root.startAdd()
            }
            PillButton {
                visible: root.stage === "done" && root.result.ids.length > 0
                label: "Reproducir"
                onClicked: {
                    root.close()
                    if (root.listId > 0) player.playFrom("playlist:" + root.listId, root.result.ids, 0)
                    else player.playTrackIds(root.result.ids, 0)
                }
            }
            PillButton { visible: root.stage === "done" && root.listId > 0; label: "Abrir lista"; onClicked: { root.close(); win.openPlaylist(root.listId) } }
            PillButton { visible: root.stage === "done" || root.stage === "error"; label: "Cerrar"; primary: true; onClicked: root.close() }
        }
    }
}
