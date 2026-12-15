#!/usr/bin/env python3
"""Insere/atualiza um <plugin> no plugins.xml do catálogo NexusMod.

Uso:
    python3 scripts/atualizar-catalogo.py \
        --id renda-plugin --name "Renda" --version 1.2.0 \
        --description "Módulo de controle de investimentos" \
        --url https://girotodenis.github.io/nexusmod-plugin-renda/ \
        --sha256 <64-hex> --size <bytes>
"""

import argparse
import re
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path

SEMVER_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$")
ID_RE = re.compile(r"^[a-z0-9._-]+$")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")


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
    parser.add_argument("--version", required=True, help="Versão SemVer publicada")
    parser.add_argument("--description", required=True, help="Descrição do plugin")
    parser.add_argument("--url", required=True, help="URL HTTPS da GitHub Pages do plugin")
    parser.add_argument("--download-url", default=None, help="URL HTTPS do JAR (opcional)")
    parser.add_argument("--sha256", required=True, help="SHA-256 do JAR (64 hex)")
    parser.add_argument("--size", required=True, type=int, help="Tamanho do JAR em bytes")
    parser.add_argument("--min-app-version", default="0.0.0", help="Versão mínima do NexusMod")
    parser.add_argument("--notes", default="", help="Notas da versão")
    parser.add_argument("--published-at", default=None, help="ISO-8601 UTC (padrão: agora)")
    args = parser.parse_args()

    if not ID_RE.match(args.id):
        raise SystemExit(f"plugin.id inválido: {args.id}")
    if not SEMVER_RE.match(args.version):
        raise SystemExit(f"version inválida (SemVer): {args.version}")
    if not SEMVER_RE.match(args.min_app_version):
        raise SystemExit(f"minAppVersion inválida (SemVer): {args.min_app_version}")
    if not SHA256_RE.match(args.sha256):
        raise SystemExit("sha256 deve ter 64 caracteres hexadecimais minúsculos")
    if args.size <= 0:
        raise SystemExit("size deve ser positivo")
    if not args.url.startswith("https://"):
        raise SystemExit("url deve usar https://")

    download_url = args.download_url or f"{args.url.rstrip('/')}/releases/{args.id}-{args.version}.jar"
    if not download_url.startswith("https://"):
        raise SystemExit("downloadUrl deve usar https://")

    xml_path = Path(args.xml)
    if xml_path.exists():
        tree = ET.parse(xml_path)
        root = tree.getroot()
        if root.tag != "plugins":
            raise SystemExit(f"Elemento raiz inesperado: {root.tag}")
    else:
        root = ET.Element("plugins", {"schemaVersion": "1"})
        tree = ET.ElementTree(root)

    plugin = next((p for p in root.findall("plugin") if p.get("id") == args.id), None)
    if plugin is None:
        plugin = ET.SubElement(root, "plugin", {"id": args.id})

    published_at = args.published_at or datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")

    set_child(plugin, "name", args.name)
    set_child(plugin, "version", args.version)
    set_child(plugin, "description", args.description)
    set_child(plugin, "url", args.url)
    set_child(plugin, "downloadUrl", download_url)
    set_child(plugin, "sha256", args.sha256)
    set_child(plugin, "sizeBytes", str(args.size))
    set_child(plugin, "minAppVersion", args.min_app_version)
    set_child(plugin, "releaseNotes", args.notes)
    set_child(plugin, "publishedAt", published_at)

    updated_at = root.find("updatedAt")
    if updated_at is None:
        updated_at = ET.Element("updatedAt")
        root.insert(0, updated_at)
    updated_at.text = datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")

    ET.indent(tree, space="  ")
    tree.write(xml_path, encoding="UTF-8", xml_declaration=True)
    print(f"Catálogo atualizado: {xml_path} ({args.id} {args.version})")


if __name__ == "__main__":
    main()
