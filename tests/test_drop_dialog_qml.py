"""Parte D2: la ventana de lo soltado y su cableado (comprobación del texto de los QML y de Python, sin Qt)."""
from pathlib import Path

SRC = Path(__file__).resolve().parent.parent / "src" / "sonoteca"


def _read(*parts):
    return SRC.joinpath(*parts).read_text(encoding="utf-8")


def test_the_drop_dialog_is_registered_and_wired_into_the_window():
    assert "DropDialog 1.0 DropDialog.qml" in _read("ui", "qml", "qmldir")
    main = _read("ui", "qml", "Main.qml")
    assert "DropDialog { id: dropDialog }" in main and "dropDialog.openFor(list)" in main
    assert "DropArea {" in main and "drop.hasUrls" in main


def test_the_drop_dialog_uses_its_own_signals_so_the_scan_dialog_does_not_react():
    dialog = _read("ui", "qml", "DropDialog.qml")
    for name in ("onDropProgress", "onDropFinished", "onDropError"):
        assert name in dialog, name
    assert "onScanFinished" not in dialog and "onProgress" not in dialog
    controller = _read("ui", "scan_controller.py")
    assert "dropFinished = Signal(" in controller and "def addDropped(" in controller and "def inspectDrop(" in controller
    assert "self.scanFinished.emit" not in controller[controller.index("def addDropped("):]
