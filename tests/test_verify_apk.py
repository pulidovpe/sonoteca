"""La comprobación de la APK de release (`.github/scripts/verify_apk.py`): firma, paquete y versión. Sin Android ni red."""
from __future__ import annotations

import importlib.util
from pathlib import Path

import pytest

SCRIPT = Path(__file__).resolve().parent.parent / ".github" / "scripts" / "verify_apk.py"
_spec = importlib.util.spec_from_file_location("verify_apk", SCRIPT)
verify = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(verify)

# Salida REAL de `apksigner verify --verbose --print-certs` sobre la APK firmada con la clave de release.
GOOD = """Verifies
Verified using v1 scheme (JAR signing): false
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): false
Verified using v3.1 scheme (APK Signature Scheme v3.1): false
Verified using v4 scheme (APK Signature Scheme v4): false
Verified for SourceStamp: false
Number of signers: 1
Signer #1 certificate DN: CN=Pablo Pulido, OU=Personal, O=Personal, L=Medellin, ST=Antioquia, C=CO
Signer #1 certificate SHA-256 digest: 3bc5c0033411b07f09ffc97bc8cee28bd11ea329f48f46d28d8176e1ceaff377
Signer #1 certificate SHA-1 digest: e6000710470fd35b8777b7f22774b6c92472773d
Signer #1 certificate MD5 digest: f9827a0e470b02aeeee07cb3b3d53d4d
"""
BADGING = "package: name='io.github.pulidovpe.sonoteca' versionCode='10030' versionName='1.0.30' platformBuildVersionName='17'\nsdkVersion:'29'\n"


def test_a_release_signature_is_accepted_and_returns_the_certificate():
    subject, digest = verify.check_signature(GOOD)
    assert subject.startswith("CN=Pablo Pulido")
    assert digest == "3bc5c0033411b07f09ffc97bc8cee28bd11ea329f48f46d28d8176e1ceaff377"


def test_the_debug_certificate_is_rejected():
    debug = GOOD.replace("CN=Pablo Pulido, OU=Personal, O=Personal, L=Medellin, ST=Antioquia, C=CO", "C=US, O=Android, CN=Android Debug")
    with pytest.raises(verify.CheckError, match="DEPURACIÓN"):
        verify.check_signature(debug)


def test_an_unsigned_or_unverified_apk_is_rejected():
    with pytest.raises(verify.CheckError, match="NO verifica"):
        verify.check_signature("DOES NOT VERIFY\nERROR: JAR signer META-INF/CERT.RSA: signature verification failed\n")
    with pytest.raises(verify.CheckError, match="NO verifica"):
        verify.check_signature("")


def test_exactly_one_signer_is_required():
    with pytest.raises(verify.CheckError, match="1 firmante"):
        verify.check_signature(GOOD.replace("Number of signers: 1", "Number of signers: 2"))
    with pytest.raises(verify.CheckError, match="certificado"):
        verify.check_signature("Verifies\nNumber of signers: 1\n")


def test_the_version_is_read_from_init_and_the_code_follows_the_formula():
    assert verify.read_version('"""doc"""\n__version__ = "1.0.30"\n') == "1.0.30"
    assert verify.read_version("__version__='2.13.7'") == "2.13.7"
    with pytest.raises(verify.CheckError):
        verify.read_version('__version__ = "1.0"')
    assert verify.expected_version_code("1.0.30") == 10030
    assert verify.expected_version_code("1.1.0") == 10100
    assert verify.expected_version_code("2.0.0") == 20000
    assert verify.expected_version_code("0.0.0") == 1   # igual que build.gradle.kts


def test_matching_package_and_version_pass():
    verify.check_badging(BADGING, "1.0.30")


@pytest.mark.parametrize("badging, version, text", [
    (BADGING.replace("1.0.30'", "1.0.29'"), "1.0.30", "versionName"),
    (BADGING.replace("10030", "1"), "1.0.30", "versionCode"),
    (BADGING.replace("io.github.pulidovpe.sonoteca", "com.otra.app"), "1.0.30", "paquete"),
    ("sdkVersion:'29'\n", "1.0.30", "No se pudo leer"),
])
def test_a_wrong_package_or_version_is_rejected(badging, version, text):
    with pytest.raises(verify.CheckError, match=text):
        verify.check_badging(badging, version)


def test_the_script_copies_and_names_the_apk_only_when_everything_matches(tmp_path, monkeypatch):
    apk = tmp_path / "app-release.apk"
    apk.write_bytes(b"contenido de prueba")
    init = tmp_path / "__init__.py"
    init.write_text('__version__ = "1.0.30"\n', encoding="utf-8")
    tools = tmp_path / "sdk" / "build-tools" / "36.0.0"
    tools.mkdir(parents=True)
    # apksigner y aapt2 de mentira: devuelven la salida real de arriba
    (tools / "apksigner").write_text(f"#!/bin/sh\ncat <<'EOF'\n{GOOD}EOF\n", encoding="utf-8")
    (tools / "aapt2").write_text(f"#!/bin/sh\ncat <<'EOF'\n{BADGING}EOF\n", encoding="utf-8")
    for tool in ("apksigner", "aapt2"):
        (tools / tool).chmod(0o755)
    monkeypatch.setenv("ANDROID_HOME", str(tmp_path / "sdk"))
    monkeypatch.setattr("sys.argv", ["verify_apk.py", str(apk), "--out", str(tmp_path / "dist"), "--init", str(init)])
    assert verify.main() == 0
    assert (tmp_path / "dist" / "Sonoteca-1.0.30-android.apk").read_bytes() == b"contenido de prueba"
    assert (tmp_path / "dist" / "Sonoteca-1.0.30-android.apk.sha256").read_text().endswith("  Sonoteca-1.0.30-android.apk\n")
    # con otra versión en __init__ no se publica nada
    init.write_text('__version__ = "1.0.31"\n', encoding="utf-8")
    (tmp_path / "dist2").mkdir()
    monkeypatch.setattr("sys.argv", ["verify_apk.py", str(apk), "--out", str(tmp_path / "dist2"), "--init", str(init)])
    assert verify.main() == 1
    assert list((tmp_path / "dist2").iterdir()) == []


def test_a_missing_apk_is_an_error(tmp_path, monkeypatch):
    monkeypatch.setattr("sys.argv", ["verify_apk.py", str(tmp_path / "no-existe.apk"), "--out", str(tmp_path / "dist")])
    assert verify.main() == 1
