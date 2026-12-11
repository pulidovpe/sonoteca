import QtQuick
import QtQuick.Controls
import "."

// Se pide permiso ANTES de convertir la biblioteca a este formato: las versiones anteriores de la app ya no podrán abrirla.
ApplicationWindow {
    id: win
    property var info: migrationPrompt.info()
    visible: true
    width: 680
    height: 560
    minimumWidth: 520
    minimumHeight: 460
    title: "Sonoteca"
    color: Theme.bg
    onClosing: migrationPrompt.decline()      // cerrar la ventana = «Ahora no»: no se toca nada

    Column {
        anchors { fill: parent; margins: 32 }
        spacing: 16
        Text {
            width: parent.width
            text: "Hay que actualizar tu biblioteca"
            color: Theme.text; font.pixelSize: 24; font.weight: Font.Bold; wrapMode: Text.WordWrap
        }
        Text {
            width: parent.width
            text: "Tu biblioteca est\u00e1 en el formato v" + (win.info.fromVersion || 0) + " y esta versi\u00f3n de Sonoteca usa el v" + (win.info.toVersion || 0)
                  + ". Para poder abrirla, Sonoteca la convertir\u00e1 ahora. Se conservan tus canciones, listas, letras y reproducciones, y no se toca ning\u00fan archivo de m\u00fasica."
            color: Theme.textSoft; font.pixelSize: 15; wrapMode: Text.WordWrap
        }
        Text {
            width: parent.width
            text: win.info.backupExists ? "Ya hay una copia de seguridad de ese formato; se conserva tal cual:" : "Antes de convertirla se guardar\u00e1 una copia de seguridad:"
            color: Theme.textDim; font.pixelSize: 14; wrapMode: Text.WordWrap
        }
        TextEdit {
            width: parent.width
            readOnly: true
            selectByMouse: true
            wrapMode: TextEdit.WrapAnywhere
            text: win.info.backup || ""
            color: Theme.text
            font.pixelSize: 13
        }
        Text {
            width: parent.width
            text: "Despu\u00e9s, las versiones anteriores de Sonoteca ya no podr\u00e1n abrir esta biblioteca. Para volver atr\u00e1s, abre esta versi\u00f3n, elige "
                  + "\u00abArchivo \u25b8 Restaurar copia anterior\u2026\u00bb y luego usa la versi\u00f3n anterior. "
                  + "Si prefieres no actualizar todav\u00eda, pulsa \u00abAhora no\u00bb: no se cambia nada y puedes seguir con la versi\u00f3n anterior."
            color: Theme.textFaint; font.pixelSize: 13; wrapMode: Text.WordWrap
        }
        Row {
            spacing: 10
            PillButton { visible: !!win.info.folderUrl; label: "Abrir carpeta de datos"; onClicked: Qt.openUrlExternally(win.info.folderUrl) }
            PillButton { label: "Ahora no"; onClicked: migrationPrompt.decline() }
            PillButton { label: "Actualizar biblioteca"; primary: true; onClicked: migrationPrompt.accept() }
        }
    }
}
