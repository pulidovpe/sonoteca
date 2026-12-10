#!/usr/bin/env python3
"""Comprueba que cada archivo Kotlin de la app Android importa los tipos del PROPIO proyecto que usa.

Por qué existe: el compilador de Kotlin completo solo corre en la CI (Gradle), y un `Unresolved reference` por un import
olvidado tarda minutos en aparecer. Esto lo detecta en un segundo, sin Gradle ni Android.

Qué comprueba: para cada clase, objeto o interfaz y para cada función pública de nivel superior declarados en el proyecto
(p. ej. un `@Composable fun Algo(...)` de otro archivo), si un archivo de OTRO paquete la usa sin importarla (ni escribirla con
su ruta completa). Además avisa de dos imports con el MISMO nombre corto en un archivo (p. ej. `android.Manifest` y `net.Manifest`),
que Kotlin rechaza como ambiguo. Qué NO comprueba: extensiones y funciones de Compose o de bibliotecas, nombres mal escritos ni tipos;
para eso sigue haciendo falta compilar.

Uso (desde la raíz del repositorio):
    python3 tools/check_imports.py [carpeta]      # por defecto android/app/src/main/java
Sale con código 1 si encuentra algún problema.
"""
import re
import sys
from pathlib import Path

DECLARATION = re.compile(r"^(?:private |internal )?(?:data |sealed |enum |abstract |open )?(?:class|object|interface) (\w+)", re.M)
# función pública de nivel superior (sin `private` y sin receptor: las extensiones se llaman con punto)
TOP_FUN = re.compile(r"^(?:internal )?fun (?:<[^>]+> )?(\w+)\(", re.M)


def strip_code(src: str) -> str:
    """Quita package/import, comentarios y cadenas, para buscar nombres solo en el código."""
    src = re.sub(r"^(package|import) .*$", "", src, flags=re.M)
    src = re.sub(r"/\*.*?\*/", "", src, flags=re.S)
    src = re.sub(r"//[^\n]*", "", src)
    return re.sub(r'"(?:\\.|[^"\\\n])*"', '""', src)


def find_problems(root: Path) -> list[tuple[str, str]]:
    files = sorted(root.rglob("*.kt"))
    sources = {f: f.read_text(encoding="utf-8") for f in files}
    declared: dict[str, set[str]] = {}  # nombre -> paquetes donde se declara
    functions: dict[str, set[str]] = {}  # funciones de nivel superior: nombre -> paquetes
    for f, src in sources.items():
        package = re.search(r"^package (\S+)", src, re.M)
        if not package:
            continue
        for m in DECLARATION.finditer(src):
            declared.setdefault(m.group(1), set()).add(package.group(1))
        for m in TOP_FUN.finditer(src):
            functions.setdefault(m.group(1), set()).add(package.group(1))
    problems = []
    for f, src in sources.items():
        package = re.search(r"^package (\S+)", src, re.M)
        if not package:
            continue
        by_short: dict[str, set[str]] = {}
        for full, alias in re.findall(r"^import (\S+)(?: as (\w+))?\s*$", src, re.M):
            if not full.endswith(".*"):
                by_short.setdefault(alias or full.split(".")[-1], set()).add(full)
        for short, fulls in sorted(by_short.items()):
            if len(fulls) > 1:
                problems.append((str(f.relative_to(root)), f"importa dos veces el nombre «{short}» ({', '.join(sorted(fulls))}): ambiguo"))
        imported = {i.split(".")[-1] for i in re.findall(r"^import (\S+)", src, re.M)}
        wildcard = [i[:-2] for i in re.findall(r"^import (\S+\.\*)$", src, re.M)]
        here = set(re.findall(r"(?:class|object|interface) (\w+)", src))
        code = strip_code(src)
        for name, packages in declared.items():
            if name in here or name in imported or package.group(1) in packages or any(w in packages for w in wildcard):
                continue
            # (?<![\w.]): solo usos sin calificar (un `net.Nombre` ya trae su ruta completa)
            if re.search(r"(?<![\w.])" + re.escape(name) + r"\b", code):
                problems.append((str(f.relative_to(root)), f"usa «{name}» sin importarlo (está en {', '.join(sorted(packages))})"))
        for name, packages in functions.items():
            if name in imported or package.group(1) in packages or any(w in packages for w in wildcard):
                continue
            if re.search(r"^(?:private |internal )?fun (?:<[^>]+> )?" + re.escape(name) + r"\(", src, re.M):
                continue  # la declara este mismo archivo
            if re.search(r"(?<![\w.])" + re.escape(name) + r"\(", code):
                problems.append((str(f.relative_to(root)), f"usa «{name}()» sin importarlo (está en {', '.join(sorted(packages))})"))
    return problems


def main() -> int:
    root = Path(sys.argv[1] if len(sys.argv) > 1 else "android/app/src/main/java")
    if not root.is_dir():
        print(f"No existe la carpeta {root}. Ejecútalo desde la raíz del repositorio.")
        return 2
    problems = find_problems(root)
    for path, message in problems:
        print(f"{path}: {message}")
    print(f"{len(list(root.rglob('*.kt')))} archivos revisados, {len(problems)} problemas")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
