#!/usr/bin/env python3
"""Genera los textos de iOS a partir de los de Android: una sola fuente para las dos apps.

Lee `res/values*/strings*.xml` de todos los modulos y escribe `iosApp/iosApp/{es,en}.lproj/Shared.strings`.
Los plurales salen como `clave_one` / `clave_other` (los lee `LP`) y las listas como `clave_0`, `clave_1`...
Se usa con `L("clave", ...)`. Con `--check` no escribe: falla si iOS no esta al dia (lo comprueba el pre-commit).
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MODULES = ["core/designsystem", "core/data", "core/ui", "feature/chat", "app"]


def text_of(node):
    raw = "".join(node.itertext()).strip()
    if len(raw) >= 2 and raw[0] == raw[-1] == '"':
        raw = raw[1:-1]
    else:
        raw = re.sub(r"[ \t\r\n]+", " ", raw)
    raw = re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), raw)
    raw = re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t"}.get(m.group(1), m.group(1)), raw)
    # Huecos de Android (%1$d, %s, %1$.1f) -> los de L(): %1$@ y %@.
    raw = re.sub(r"%(\d+\$)?[-+0-9.]*[sdf]", lambda m: "%" + (m.group(1) or "") + "@", raw)
    return raw.replace("%%", "%")


def read(folder):
    out = {}
    for module in MODULES:
        for path in sorted(glob.glob(f"{ROOT}/{module}/src/main/res/{folder}/strings*.xml")):
            for node in ET.parse(path).getroot():
                name = node.get("name")
                if node.tag == "string":
                    out[name] = text_of(node)
                elif node.tag == "plurals":
                    out.update({f"{name}_{i.get('quantity')}": text_of(i) for i in node})
                elif node.tag == "string-array":
                    out.update({f"{name}_{n}": text_of(i) for n, i in enumerate(node)})
    return out


def quote(s):
    return s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")


def main():
    check = "--check" in sys.argv
    stale = []
    spanish = read("values")
    for lang, table in (("es", spanish), ("en", {**spanish, **read("values-en")})):
        body = "/* Generado por scripts/ios-strings.py desde los textos de Android. No editar a mano. */\n"
        body += "".join(f'"{k}" = "{quote(v)}";\n' for k, v in sorted(table.items()))
        path = f"{ROOT}/iosApp/iosApp/{lang}.lproj/Shared.strings"
        old = open(path, encoding="utf-8").read() if os.path.exists(path) else None
        if old == body:
            continue
        stale.append(path)
        if not check:
            with open(path, "w", encoding="utf-8", newline="\n") as f:
                f.write(body)
    if check and stale:
        print("Los textos de iOS no estan al dia: ejecuta `python scripts/ios-strings.py`")
        sys.exit(1)
    print(f"Textos de iOS al dia ({len(spanish)} claves)")


main()
