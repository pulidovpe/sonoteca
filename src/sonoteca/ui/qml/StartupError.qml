import QtQuick
import QtQuick.Controls
import "."

// Ventana de error al arrancar: no se pudo abrir o actualizar la base de datos. El motivo en claro y dónde están los datos.
ApplicationWindow {
    id: win
    visible: true
    width: 640
    height: 580
    minimumWidth: 480
    minimumHeight: 360
    title: "Sonoteca"
    color: Theme.bg
    property string stage: "idle"          // idle | confirm | done
    property string restoreError: ""
    property string aside: ""

    Column {
        anchors { fill: parent; margins: 32 }
        spacing: 16
        Text { width: parent.width; text: startupError.title; color: Theme.text; font.pixelSize: 24; font.weight: Font.Bold; wrapMode: Text.WordWrap }
        Text { width: parent.width; text: startupError.message; color: Theme.textSoft; font.pixelSize: 15; wrapMode: Text.WordWrap }
        Text { visible: !!startupError.backup; width: parent.width; text: "Copia de seguridad:"; color: Theme.textDim; font.pixelSize: 13 }
        TextEdit {
            visible: !!startupError.backup
            width: parent.width
            readOnly: true
            selectByMouse: true
            wrapMode: TextEdit.WrapAnywhere
            text: startupError.backup || ""
            color: Theme.text
            font.pixelSize: 13
        }
        Text { width: parent.width; text: "Detalles t\u00e9cnicos:"; color: Theme.textDim; font.pixelSize: 13 }
        TextEdit {
            id: details
            width: parent.width
            readOnly: true
            selectByMouse: true
            wrapMode: TextEdit.WrapAnywhere
            text: startupError.details
            color: Theme.textFaint
            font.pixelSize: 12
        }
        Text {
            visible: win.stage === "confirm"
            width: parent.width
            wrapMode: Text.WordWrap
            color: Theme.textSoft
            font.pixelSize: 14
            text: "Se sustituir\u00e1 la biblioteca por la copia de seguridad. La biblioteca actual NO se borra: se aparta en la carpeta \u00abbackups\u00bb de los datos. Lo creado despu\u00e9s de esa copia (listas, reproducciones) no estar\u00e1 en la restaurada."
        }
        Text { visible: win.restoreError !== ""; width: parent.width; wrapMode: Text.WordWrap; color: Theme.danger; font.pixelSize: 13; text: win.restoreError }
        Text {
            visible: win.stage === "done"
            width: parent.width
            wrapMode: Text.WordWrap
            color: Theme.text
            font.pixelSize: 14
            text: "Copia restaurada. Tu biblioteca anterior qued\u00f3 apartada en: " + win.aside + ". Cierra Sonoteca y vuelve a abrirla."
        }
        Row {
            visible: win.stage !== "done"
            spacing: 10
            PillButton { visible: win.stage === "idle" && !!startupError.backup && startupError.kind !== "locked"; label: "Restaurar copia anterior\u2026"; onClicked: win.stage = "confirm" }
            PillButton { visible: win.stage === "confirm"; label: "Cancelar"; onClicked: { win.stage = "idle"; win.restoreError = "" } }
            PillButton {
                visible: win.stage === "confirm"
                label: "Restaurar esta copia"
                primary: true
                onClicked: {
                    var r = startupActions.restore(startupError.backup)
                    if (r.ok) { win.aside = r.aside || ""; win.restoreError = ""; win.stage = "done" }
                    else win.restoreError = r.error || "No se pudo restaurar la copia."
                }
            }
        }
        Row {
            spacing: 10
            PillButton { label: "Abrir carpeta de datos"; onClicked: Qt.openUrlExternally(startupError.folderUrl) }
            PillButton { label: "Copiar detalles"; onClicked: { details.selectAll(); details.copy(); details.deselect() } }
            PillButton { label: "Salir"; primary: true; onClicked: Qt.quit() }
        }
    }
}
