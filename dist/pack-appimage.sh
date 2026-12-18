#!/usr/bin/env bash
set -euo pipefail

# Empacota o NexusMod como AppImage do Linux:
#   1. compila e monta dist/target/NexusMod-app (Maven);
#   2. gera um runtime Java mínimo com jlink;
#   3. monta o AppDir (AppRun, .desktop, ícone, runtime, aplicação);
#   4. chama o appimagetool para produzir o .AppImage final.
#
# Uso:
#   dist/pack-appimage.sh              # compila e empacota
#   dist/pack-appimage.sh --skip-build # reaproveita dist/target/NexusMod-app
# Variáveis opcionais: APPIMAGETOOL (caminho do tool), NEXUSMOD_VERSION.

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
APP_HOME="$SCRIPT_DIR/target/NexusMod-app"
OUT_DIR="$SCRIPT_DIR/target/appimage"
APPDIR="$OUT_DIR/NexusMod.AppDir"
APP_ID="nexusmod"

SKIP_BUILD=0
for arg in "$@"; do
	case "$arg" in
		--skip-build) SKIP_BUILD=1 ;;
		-h|--help) sed -n '2,13p' "$0"; exit 0 ;;
		*) echo "Argumento desconhecido: $arg" >&2; exit 1 ;;
	esac
done

case "$(uname -m)" in
	x86_64|amd64) APPIMAGE_ARCH="x86_64" ;;
	aarch64|arm64) APPIMAGE_ARCH="aarch64" ;;
	*) echo "Arquitetura não suportada: $(uname -m)" >&2; exit 1 ;;
esac

if [ "$SKIP_BUILD" -eq 0 ]; then
	echo "==> Compilando e montando NexusMod-app..."
	(cd "$REPO_ROOT" && mvn -B -DskipTests package)
fi

if [ ! -d "$APP_HOME/bin" ] || [ ! -d "$APP_HOME/lib" ]; then
	echo "Aplicação não encontrada em $APP_HOME. Execute o build sem --skip-build." >&2
	exit 1
fi

JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")}"
JLINK="$JAVA_HOME/bin/jlink"
if [ ! -x "$JLINK" ]; then
	echo "jlink não encontrado em $JLINK (é necessário um JDK 25+)." >&2
	exit 1
fi

VERSION="${NEXUSMOD_VERSION:-$(awk -F'[<>]' '/<artifactId>NexusMod<\/artifactId>/{f=1} f && /<version>/{print $3; exit}' "$REPO_ROOT/pom.xml")}"
VERSION="${VERSION:-0.0.1}"

echo "==> Preparando AppDir em $APPDIR..."
rm -rf "$APPDIR"
mkdir -p "$APPDIR/app"

# Runtime Java mínimo. Inclui módulos usados pela aplicação (Swing, SQLite, HTTP)
# e extras de TLS/locale/zip que bibliotecas costumam carregar por reflexão.
MODULES="java.base,java.compiler,java.desktop,java.logging,java.management,java.naming,\
java.net.http,java.prefs,java.security.jgss,java.security.sasl,java.sql,java.xml,\
jdk.charsets,jdk.crypto.ec,jdk.httpserver,jdk.localedata,jdk.management,jdk.naming.dns,\
jdk.unsupported,jdk.zipfs"

echo "==> Gerando runtime Java ($JLINK)..."
"$JLINK" \
	--add-modules "$MODULES" \
	--strip-debug \
	--no-man-pages \
	--no-header-files \
	--compress=zip-6 \
	--output "$APPDIR/runtime"

echo "==> Copiando aplicação e plugins empacotados..."
cp -a "$APP_HOME/bin" "$APPDIR/app/bin"
cp -a "$APP_HOME/lib" "$APPDIR/app/lib"
if [ -d "$APP_HOME/plugins" ]; then
	mkdir -p "$APPDIR/app/plugins"
	find "$APP_HOME/plugins" -maxdepth 1 -type f -name '*.jar' -exec cp -a {} "$APPDIR/app/plugins/" \;
fi

cp "$SCRIPT_DIR/appimage/AppRun" "$APPDIR/AppRun"
chmod +x "$APPDIR/AppRun"
cp "$SCRIPT_DIR/appimage/nexusmod.desktop" "$APPDIR/nexusmod.desktop"
cp "$REPO_ROOT/nexusmod-presentation/src/main/resources/icons/nexusmod-logo.png" "$APPDIR/nexusmod.png"
ln -sf nexusmod.png "$APPDIR/.DirIcon"

echo "==> Obtendo appimagetool..."
if [ -z "${APPIMAGETOOL:-}" ]; then
	if command -v appimagetool >/dev/null 2>&1; then
		APPIMAGETOOL="$(command -v appimagetool)"
	else
		APPIMAGETOOL="$OUT_DIR/appimagetool-${APPIMAGE_ARCH}.AppImage"
		if [ ! -x "$APPIMAGETOOL" ]; then
			mkdir -p "$OUT_DIR"
			curl -fL --retry 3 -o "$APPIMAGETOOL" \
				"https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-${APPIMAGE_ARCH}.AppImage"
			chmod +x "$APPIMAGETOOL"
		fi
	fi
fi

OUTPUT="$OUT_DIR/NexusMod-${VERSION}-${APPIMAGE_ARCH}.AppImage"
rm -f "$OUTPUT"

echo "==> Gerando $OUTPUT..."
# APPIMAGE_EXTRACT_AND_RUN evita depender de FUSE para executar o próprio appimagetool.
env ARCH="$APPIMAGE_ARCH" APPIMAGE_EXTRACT_AND_RUN=1 "$APPIMAGETOOL" \
	--no-appstream "$APPDIR" "$OUTPUT"

chmod +x "$OUTPUT"
echo "AppImage gerado: $OUTPUT"
