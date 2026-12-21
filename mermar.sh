#!/usr/bin/env bash
set -euo pipefail

# Builda o plugin-mermar, deixa o NexusMod com somente o plugin-mermar
# instalado/atualizado e inicia a aplicação montada em dist/.
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_HOME="$ROOT_DIR/dist/target/NexusMod-app"
APP_JAR="$APP_HOME/bin/nexusmod-bootstrap-0.0.1.jar"
PLUGINS_DIR="$APP_HOME/plugins"

cd "$ROOT_DIR"

if ! command -v mvn >/dev/null 2>&1; then
  echo "ERRO: Maven (mvn) não encontrado no PATH." >&2
  exit 1
fi

if [ -d "$APP_HOME" ] && [ -f "$APP_JAR" ]; then
  echo "==> Buildando o plugin-mermar..."
  mvn -pl plugin-mermar -am clean package -DskipTests
else
  echo "==> Aplicação NexusMod não montada; executando o build completo..."
  mvn clean install -DskipTests
fi

PLUGIN_JAR="$(find "$ROOT_DIR/plugin-mermar/target" -maxdepth 1 -type f \
  -name 'plugin-mermar-*.jar' ! -name '*-sources.jar' ! -name '*-javadoc.jar' -print -quit)"
if [ -z "$PLUGIN_JAR" ] || [ ! -f "$PLUGIN_JAR" ]; then
  echo "ERRO: JAR do plugin-mermar não encontrado em plugin-mermar/target/." >&2
  exit 1
fi

echo "==> Removendo plugins instalados e copiando somente o plugin-mermar atualizado..."
mkdir -p "$PLUGINS_DIR"
find "$PLUGINS_DIR" -maxdepth 1 -type f -name '*.jar' -delete
cp -f "$PLUGIN_JAR" "$PLUGINS_DIR/"

echo "==> Plugin instalado: $PLUGINS_DIR/$(basename "$PLUGIN_JAR")"
echo "==> Iniciando NexusMod..."
exec "$ROOT_DIR/dist/executar.sh" "$@"
