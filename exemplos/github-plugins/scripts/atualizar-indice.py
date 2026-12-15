#!/usr/bin/env python3
"""Insere/atualiza uma release no plugins-index.json do NexusMod.

Uso:
    python3 scripts/atualizar-indice.py \
        --id renda-plugin --version 1.2.0 \
        --sha256 <64-hex> --size <bytes> \
        --url https://github.com/.../plugin-renda-1.2.0.jar \
        --min-app-version 0.0.1 --notes "Notas da versão"
"""

import argparse
import json
import re
from datetime import datetime, timezone
from pathlib import Path

SEMVER_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$")
ID_RE = re.compile(r"^[a-z0-9._-]+$")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")


def semver_key(version: str):
    match = SEMVER_RE.match(version)
    if not match:
        raise ValueError(f"Versão inválida (esperado SemVer): {version}")
    major, minor, patch = (int(part) for part in match.group(1, 2, 3))
    prerelease = match.group(4)
    # Versão final > pré-release; identificadores pré-release ordenados por texto.
    return (major, minor, patch, 1 if prerelease is None else 0, prerelease or "")


def main() -> None:
    parser = argparse.ArgumentParser(description="Atualiza plugins-index.json com uma release.")
    parser.add_argument("--index", default="plugins-index.json", help="Caminho do manifesto")
    parser.add_argument("--id", required=True, help="plugin.id")
    parser.add_argument("--name", default=None, help="Nome exibido do plugin (opcional)")
    parser.add_argument("--description", default=None, help="Descrição do plugin (opcional)")
    parser.add_argument("--version", required=True, help="Versão SemVer da release")
    parser.add_argument("--min-app-version", default="0.0.0", help="Versão mínima do NexusMod")
    parser.add_argument("--sha256", required=True, help="SHA-256 do JAR (64 hex)")
    parser.add_argument("--size", required=True, type=int, help="Tamanho do JAR em bytes")
    parser.add_argument("--url", required=True, help="URL HTTPS de download do JAR")
    parser.add_argument("--notes", default="", help="Notas da release")
    parser.add_argument("--published-at", default=None, help="ISO-8601 UTC (padrão: agora)")
    parser.add_argument("--keep", type=int, default=5, help="Releases mantidas por plugin")
    args = parser.parse_args()

    if not ID_RE.match(args.id):
        raise SystemExit(f"plugin.id inválido: {args.id}")
    if not SHA256_RE.match(args.sha256):
        raise SystemExit("sha256 deve ter 64 caracteres hexadecimais minúsculos")
    if not args.url.startswith("https://"):
        raise SystemExit("downloadUrl deve usar https://")
    if args.size <= 0:
        raise SystemExit("size deve ser positivo")
    semver_key(args.version)
    semver_key(args.min_app_version)

    index_path = Path(args.index)
    if index_path.exists():
        index = json.loads(index_path.read_text(encoding="utf-8"))
    else:
        index = {"schemaVersion": 1, "updatedAt": None, "plugins": []}

    now = args.published_at or datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    index.setdefault("schemaVersion", 1)
    plugin = next((p for p in index.setdefault("plugins", []) if p.get("id") == args.id), None)
    if plugin is None:
        plugin = {
            "id": args.id,
            "name": args.name or args.id,
            "description": args.description or "",
            "releases": [],
        }
        index["plugins"].append(plugin)
    else:
        if args.name:
            plugin["name"] = args.name
        if args.description:
            plugin["description"] = args.description

    release = {
        "version": args.version,
        "minAppVersion": args.min_app_version,
        "publishedAt": now,
        "notes": args.notes,
        "sha256": args.sha256,
        "sizeBytes": args.size,
        "downloadUrl": args.url,
    }

    releases = [r for r in plugin.get("releases", []) if r.get("version") != args.version]
    releases.append(release)
    releases.sort(key=lambda r: semver_key(r["version"]), reverse=True)
    plugin["releases"] = releases[: max(1, args.keep)]

    index["updatedAt"] = datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    index_path.write_text(json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Manifesto atualizado: {index_path} ({args.id} {args.version})")


if __name__ == "__main__":
    main()
