#!/bin/bash
set -e

# Pasta onde o script está localizado (módulo dist/)
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

# Aplicação montada pelo maven-assembly-plugin
APP_HOME="$SCRIPT_DIR/target/NexusMod-app"
APP_JAR="$APP_HOME/bin/nexusmod-bootstrap-0.0.1.jar"

if [ ! -d "$APP_HOME" ]; then
  echo "Aplicação não encontrada em $APP_HOME" >&2
  echo "Execute 'mvn clean install' na raiz do projeto antes." >&2
  exit 1
fi

if [ ! -f "$APP_JAR" ]; then
  echo "JAR principal não encontrado em $APP_JAR" >&2
  echo "Execute 'mvn clean install' na raiz do projeto antes." >&2
  exit 1
fi

# Usa JAVA_HOME se definido; caso contrário, usa 'java' do PATH
JAVA_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}java"

# Mantém o diretório do script como working directory (os caminhos relativos
# do Main resolvem 'target/NexusMod-app' a partir daqui).
cd "$SCRIPT_DIR"

exec "$JAVA_BIN" --enable-native-access=ALL-UNNAMED \
  -Dapp.home="$APP_HOME" -jar "$APP_JAR" "$@"
