#!/usr/bin/env bash
set -euo pipefail

# Empacota o NexusMod como executável único do Windows (x64):
#   1. compila e monta dist/target/NexusMod-app (Maven);
#   2. gera um runtime Java mínimo do Windows com jlink (cross-build);
#   3. monta a pasta do aplicativo (bin, lib, plugins, runtime, NexusMod.cmd);
#   4. compacta em 7z e prefixa o stub SFX (7zsd.sfx) + config.txt.
#
# Uso:
#   dist/pack-windows.sh              # compila e empacota
#   dist/pack-windows.sh --skip-build # reaproveita dist/target/NexusMod-app
#
# Variáveis opcionais:
#   NEXUSMOD_VERSION    versão do pacote (padrão: lida do pom.xml)
#   WINDOWS_JDK_JMODS   diretório jmods de um JDK 25 do Windows (pula o download)
#   WINDOWS_JDK_URL     URL do zip do JDK 25 do Windows
#   SFX_MODULE          caminho para o 7zsd.sfx (pula o download)
#   SEVENZ              executável do 7-Zip (padrão: 7z/7zz/7za/7zr do PATH)

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
APP_HOME="$SCRIPT_DIR/target/NexusMod-app"
OUT_DIR="$SCRIPT_DIR/target/windows"
STAGE="$OUT_DIR/NexusMod-win"
CACHE_DIR="$OUT_DIR/cache"

WINDOWS_JDK_URL="${WINDOWS_JDK_URL:-https://corretto.aws/downloads/latest/amazon-corretto-25-x64-windows-jdk.zip}"
SFX_URL="https://github.com/chrislake/7zsfxmm/releases/download/1.7.1.3901/7zsd_171_3901.7z"

SKIP_BUILD=0
for arg in "$@"; do
	case "$arg" in
		--skip-build) SKIP_BUILD=1 ;;
		-h|--help) sed -n '2,19p' "$0"; exit 0 ;;
		*) echo "Argumento desconhecido: $arg" >&2; exit 1 ;;
	esac
done

if [ -z "${SEVENZ:-}" ]; then
	for candidate in 7z 7zz 7za 7zr; do
		if command -v "$candidate" >/dev/null 2>&1; then
			SEVENZ="$(command -v "$candidate")"
			break
		fi
	done
fi
if [ -z "${SEVENZ:-}" ] || [ ! -x "${SEVENZ}" ]; then
	echo "7-Zip (7z/7zz/7za/7zr) não encontrado. Instale-o ou defina SEVENZ=/caminho/do/7z." >&2
	exit 1
fi

if [ "$SKIP_BUILD" -eq 0 ]; then
	echo "==> Compilando e montando NexusMod-app..."
	(cd "$REPO_ROOT" && mvn -B -DskipTests package)
fi

if [ ! -d "$APP_HOME/bin" ] || [ ! -d "$APP_HOME/lib" ]; then
	echo "Aplicação não encontrada em $APP_HOME. Execute o build sem --skip-build." >&2
	exit 1
fi

JAVA_HOME_DIR="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")}"
JLINK="$JAVA_HOME_DIR/bin/jlink"
if [ ! -x "$JLINK" ]; then
	echo "jlink não encontrado em $JLINK (é necessário um JDK 25+)." >&2
	exit 1
fi

resolve_jmods() {
	local cached
	if [ -n "${WINDOWS_JDK_JMODS:-}" ]; then
		echo "$WINDOWS_JDK_JMODS"
		return
	fi
	cached="$(find "$CACHE_DIR/jdk" -maxdepth 3 -type d -name jmods 2>/dev/null | head -n 1 || true)"
	if [ -n "$cached" ]; then
		echo "$cached"
		return
	fi
	echo "==> Baixando JDK 25 do Windows (apenas para obter os jmods)..." >&2
	mkdir -p "$CACHE_DIR"
	local zip="$CACHE_DIR/windows-jdk.zip"
	if [ ! -f "$zip" ]; then
		curl -fL --retry 3 -o "$zip" "$WINDOWS_JDK_URL"
	fi
	rm -rf "$CACHE_DIR/jdk"
	mkdir -p "$CACHE_DIR/jdk"
	"$SEVENZ" x -y -o"$CACHE_DIR/jdk" "$zip" >/dev/null
	cached="$(find "$CACHE_DIR/jdk" -maxdepth 3 -type d -name jmods | head -n 1 || true)"
	if [ -z "$cached" ]; then
		echo "jmods não encontrados no JDK baixado de $WINDOWS_JDK_URL." >&2
		exit 1
	fi
	echo "$cached"
}

JMODS_DIR="$(resolve_jmods)"
if [ ! -d "$JMODS_DIR" ]; then
	echo "Diretório de jmods do Windows não encontrado em $JMODS_DIR." >&2
	exit 1
fi

VERSION="${NEXUSMOD_VERSION:-$(awk -F'[<>]' '/<artifactId>NexusMod<\/artifactId>/{f=1} f && /<version>/{print $3; exit}' "$REPO_ROOT/pom.xml")}"
VERSION="${VERSION:-0.0.1}"

# Mesmos módulos usados no AppImage (Swing, SQLite, HTTP) e extras de
# TLS/locale/zip que bibliotecas costumam carregar por reflexão.
MODULES="java.base,java.compiler,java.desktop,java.logging,java.management,java.naming,\
java.net.http,java.prefs,java.security.jgss,java.security.sasl,java.sql,java.xml,\
jdk.charsets,jdk.crypto.ec,jdk.httpserver,jdk.localedata,jdk.management,jdk.naming.dns,\
jdk.unsupported,jdk.zipfs"

echo "==> Preparando aplicativo em $STAGE..."
rm -rf "$STAGE"
mkdir -p "$STAGE"

echo "==> Gerando runtime Java do Windows ($JLINK)..."
"$JLINK" \
	--module-path "$JMODS_DIR" \
	--add-modules "$MODULES" \
	--strip-debug \
	--no-man-pages \
	--no-header-files \
	--compress=zip-6 \
	--output "$STAGE/runtime"

echo "==> Copiando aplicação e plugins empacotados..."
cp -a "$APP_HOME/bin" "$STAGE/bin"
cp -a "$APP_HOME/lib" "$STAGE/lib"
if [ -d "$APP_HOME/plugins" ]; then
	mkdir -p "$STAGE/plugins"
	find "$APP_HOME/plugins" -maxdepth 1 -type f -name '*.jar' -exec cp -a {} "$STAGE/plugins/" \;
fi
cp "$SCRIPT_DIR/windows/NexusMod.cmd" "$STAGE/NexusMod.cmd"

SFX="${SFX_MODULE:-}"
if [ -z "$SFX" ]; then
	SFX="$CACHE_DIR/7zsd.sfx"
	if [ ! -f "$SFX" ]; then
		echo "==> Obtendo módulo SFX (7zsfxmm)..."
		mkdir -p "$CACHE_DIR"
		PKG="$CACHE_DIR/7zsd.7z"
		if [ ! -f "$PKG" ]; then
			curl -fL --retry 3 -o "$PKG" "$SFX_URL"
		fi
		rm -rf "$CACHE_DIR/sfx"
		mkdir -p "$CACHE_DIR/sfx"
		"$SEVENZ" x -y -o"$CACHE_DIR/sfx" "$PKG" >/dev/null
		cp "$CACHE_DIR/sfx/7zsd.sfx" "$SFX"
	fi
fi
if [ ! -f "$SFX" ]; then
	echo "Módulo SFX não encontrado em $SFX." >&2
	exit 1
fi

# 7zsd.sfx desta versão só descompacta LZMA, por isso -m0=lzma.
PAYLOAD="$OUT_DIR/payload.7z"
rm -f "$PAYLOAD"
echo "==> Compactando aplicação (7z)..."
(cd "$STAGE" && "$SEVENZ" a -t7z -m0=lzma -mx=7 -md=32m "$PAYLOAD" . >/dev/null)

CONFIG="$OUT_DIR/config.txt"
cat > "$CONFIG" <<'EOF'
;!@Install@!UTF-8!
Title="NexusMod"
ExtractTitle="NexusMod"
ExtractDialogText="Preparando o NexusMod..."
GUIMode="1"
OverwriteMode="2"
InstallPath="%LOCALAPPDATA%\\NexusMod\\app"
RunProgram="hidcon:NexusMod.cmd"
;!@InstallEnd@!
EOF

OUTPUT="$OUT_DIR/NexusMod-${VERSION}-x64.exe"
rm -f "$OUTPUT"
echo "==> Gerando $OUTPUT..."
cat "$SFX" "$CONFIG" "$PAYLOAD" > "$OUTPUT"
chmod +x "$OUTPUT"
rm -f "$PAYLOAD" "$CONFIG"
echo "Executável gerado: $OUTPUT"
