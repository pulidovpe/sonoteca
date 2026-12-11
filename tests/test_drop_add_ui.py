"""Parte D2 con Qt: ScanController.inspectDrop() y addDropped()."""
import os
import time

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")

import pytest

pytest.importorskip("PySide6.QtCore")

from conftest import needs_ffmpeg

from sonoteca.core.db import connect
from sonoteca.ui.scan_controller import ScanController

pytestmark = needs_ffmpeg


def test_inspect_drop_counts_songs_and_proposes_a_list_name(qapp, library_dir, tmp_path):
    ctrl = ScanController(tmp_path / "t.db")
    info = ctrl.inspectDrop([str(library_dir)])
    assert info["count"] >= 2 and info["folders"] == 1 and info["name"] == library_dir.name and info["external"] is False
    nothing = ctrl.inspectDrop([str(tmp_path / "no_existe")])
    assert nothing["count"] == 0


def test_add_dropped_adds_a_folder_and_returns_the_track_ids_in_order(qapp, library_dir, tmp_path):
    db = tmp_path / "t.db"
    connect(db).close()
    ctrl = ScanController(db)
    done, errors, progress = [], [], []
    ctrl.dropFinished.connect(done.append)
    ctrl.dropError.connect(errors.append)
    ctrl.dropProgress.connect(lambda count, path: progress.append(count))
    ctrl.addDropped([str(library_dir)])
    end = time.time() + 30
    while not (done or errors) and time.time() < end:
        qapp.processEvents()
        time.sleep(0.02)
    assert not errors and done
    assert done[0]["added"] >= 2 and len(done[0]["ids"]) == done[0]["added"]
    conn = connect(db)
    assert conn.execute("SELECT COUNT(*) FROM tracks").fetchone()[0] == len(done[0]["ids"])
