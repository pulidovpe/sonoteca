#!/usr/bin/env python3
"""Comprueba la APK de release ANTES de publicarla, y la deja lista con su nombre final.

Uso (lo llama `android-release.yml`):
    python3 .github/scripts/verify_apk.py android/app/build/outputs/apk/release/app-release.apk --out dist

Falla (código 1) si:
  - la firma no verifica, hay más de un firmante o el certificado es el de DEPURACIÓN («Android Debug»);
  - el paquete, `versionName` o `versionCode` no coinciden con `__version__` de `src/sonoteca/__init__.py`
    (`versionCode` = mayor·10000 + menor·100 + parche; ver android/app/build.gradle.kts).
Si todo cuadra, copia la APK a `<out>/Sonoteca-<versión>-android.apk` y escribe su `.sha256`. Imprime solo datos públicos
(el certificado y su huella); nunca claves ni contraseñas.

Funciones puras (`check_signature`, `check_badging`, `read_version`, `expected_version_code`) para poder probarlas sin Android.
"""
from __future__ import annotations

import argparse
import hashlib
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

APPLICATION_ID = "io.github.pulidovpe.sonoteca"


class CheckError(Exception):
    """Algo no cuadra: el mensaje dice qué."""


def read_version(init_text: str) -> str:
    found = re.search(r"""__version__\s*=\s*["'](\d+\.\d+\.\d+)["']""", init_text)
    if not found:
        raise CheckError("No se encontró __version__ (formato X.Y.Z) en src/sonoteca/__init__.py")
    return found.group(1)


def expected_version_code(version: str) -> int:
    major, minor, patch = (int(part) for part in version.split("."))
    return max(major * 10000 + minor * 100 + patch, 1)


def check_signature(output: str) -> tuple[str, str]:
    """Interpreta la salida de `apksigner verify --verbose --print-certs`. Devuelve (certificado, huella SHA-256)."""
    lines = [line.strip() for line in output.splitlines() if line.strip()]
    if not lines or lines[0] != "Verifies":
        raise CheckError("La firma NO verifica (¿la APK salió sin firmar?)")
    signers = re.search(r"^Number of signers:\s*(\d+)", output, re.M)
    if not signers or int(signers.group(1)) != 1:
        raise CheckError(f"Se esperaba exactamente 1 firmante y hay {signers.group(1) if signers else 'ninguno'}")
    subject = re.search(r"^Signer #1 certificate DN:\s*(.+)$", output, re.M)
    digest = re.search(r"^Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]+)$", output, re.M)
    if not subject or not digest:
        raise CheckError("No se pudo leer el certificado del firmante")
    if "android debug" in subject.group(1).lower():
        raise CheckError("La APK está firmada con la clave de DEPURACIÓN («Android Debug»), no con la de release")
    return subject.group(1).strip(), digest.group(1).lower()


def check_badging(output: str, version: str) -> None:
    """Interpreta `aapt2 dump badging` y comprueba paquete, versionName y versionCode."""
    found = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", output)
    if not found:
        raise CheckError("No se pudo leer el paquete y la versión de la APK (aapt2 dump badging)")
    name, code, version_name = found.group(1), int(found.group(2)), found.group(3)
    if name != APPLICATION_ID:
        raise CheckError(f"El paquete es {name}, se esperaba {APPLICATION_ID}")
    if version_name != version:
        raise CheckError(f"versionName {version_name} no coincide con __version__ {version}")
    if code != expected_version_code(version):
        raise CheckError(f"versionCode {code} no coincide con el esperado para {version} ({expected_version_code(version)})")


def newest_build_tools() -> Path:
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk:
        raise CheckError("No está definida ANDROID_HOME")
    folders = [p for p in (Path(sdk) / "build-tools").glob("*") if (p / "apksigner").exists()]
    if not folders:
        raise CheckError(f"No hay build-tools con apksigner en {sdk}")
    return sorted(folders, key=lambda p: [int(x) if x.isdigit() else 0 for x in re.split(r"[.\-]", p.name)])[-1]


def run(command: list[str]) -> str:
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        raise CheckError(f"{Path(command[0]).name} falló: {(result.stdout + result.stderr).strip()[-400:]}")
    return result.stdout


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("apk")
    parser.add_argument("--out", default="dist")
    parser.add_argument("--init", default="src/sonoteca/__init__.py")
    args = parser.parse_args()
    try:
        apk = Path(args.apk)
        if not apk.is_file():
            raise CheckError(f"No existe {apk}: la release no se firmó (¿faltan las variables de firma?)")
        version = read_version(Path(args.init).read_text(encoding="utf-8"))
        tools = newest_build_tools()
        subject, digest = check_signature(run([str(tools / "apksigner"), "verify", "--verbose", "--print-certs", str(apk)]))
        check_badging(run([str(tools / "aapt2"), "dump", "badging", str(apk)]), version)
        out = Path(args.out)
        out.mkdir(parents=True, exist_ok=True)
        target = out / f"Sonoteca-{version}-android.apk"
        shutil.copyfile(apk, target)
        sha = hashlib.sha256(target.read_bytes()).hexdigest()
        (out / f"{target.name}.sha256").write_text(f"{sha}  {target.name}\n", encoding="utf-8")
    except CheckError as error:
        print(f"::error::{error}")
        return 1
    print(f"OK: {target.name} ({target.stat().st_size / 1_048_576:.1f} MB), versión {version}, versionCode {expected_version_code(version)}")
    print(f"Certificado: {subject}")
    print(f"SHA-256 del certificado: {digest}")
    print(f"SHA-256 del APK: {sha}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
