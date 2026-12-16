#!/usr/bin/env python3
"""Insere/atualiza um <plugin> no plugins.xml do catálogo NexusMod.

O catálogo guarda apenas os dados de descoberta do plugin (nome, descrição e
URL da página). Versão, downloadUrl, SHA-256, tamanho, minAppVersion, notas e
publishedAt ficam no plugin.xml publicado pelo próprio repositório do plugin.

Uso:
    python3 scripts/atualizar-catalogo.py \
        --id renda-plugin --name "Renda" \
        --description "Módulo de controle de investimentos" \
        --url https://girotodenis.github.io/plugin-renda/
"""

import argparse
import re
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path

ID_RE = re.compile(r"^[a-z0-9._-]+$")

LEGACY_TAGS = (
    "version",
    "downloadUrl",
    "sha256",
    "sizeBytes",
    "minAppVersion",
    "releaseNotes",
    "publishedAt",
)


def set_child(parent: ET.Element, tag: str, value: str) -> None:
    child = parent.find(tag)
    if child is None:
        child = ET.SubElement(parent, tag)
    child.text = value


def main() -> None:
    parser = argparse.ArgumentParser(description="Atualiza o catálogo XML de plugins do NexusMod.")
    parser.add_argument("--xml", default="plugins.xml", help="Caminho do catálogo XML")
    parser.add_argument("--id", required=True, help="plugin.id")
    parser.add_argument("--name", required=True, help="Nome exibido do plugin")
    parser.add_argument("--description", required=True, help="Descrição do plugin")
    parser.add_argument("--url", required=True, help="URL HTTPS da GitHub Pages do plugin")
    args = parser.parse_args()

    if not ID_RE.match(args.id):
        raise SystemExit(f"plugin.id inválido: {args.id}")
    if not args.url.startswith("https://"):
        raise SystemExit("url deve usar https://")

    xml_path = Path(args.xml)
    if xml_path.exists():
        tree = ET.parse(xml_path)
        root = tree.getroot()
        if root.tag != "plugins":
            raise SystemExit(f"Elemento raiz inesperado: {root.tag}")
        if root.get("schemaVersion") != "2":
            root.set("schemaVersion", "2")
    else:
        root = ET.Element("plugins", {"schemaVersion": "2"})
        tree = ET.ElementTree(root)

    plugin = next((p for p in root.findall("plugin") if p.get("id") == args.id), None)
    if plugin is None:
        plugin = ET.SubElement(root, "plugin", {"id": args.id})

    for tag in LEGACY_TAGS:
        legacy = plugin.find(tag)
        if legacy is not None:
            plugin.remove(legacy)

    set_child(plugin, "name", args.name)
    set_child(plugin, "description", args.description)
    set_child(plugin, "url", args.url)

    updated_at = root.find("updatedAt")
    if updated_at is None:
        updated_at = ET.Element("updatedAt")
        root.insert(0, updated_at)
    updated_at.text = datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")

    ET.indent(tree, space="  ")
    tree.write(xml_path, encoding="UTF-8", xml_declaration=True)
    print(f"Catálogo atualizado: {xml_path} ({args.id})")


if __name__ == "__main__":
    main()
