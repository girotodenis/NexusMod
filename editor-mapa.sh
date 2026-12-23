#!/usr/bin/env bash
set -euo pipefail

# Abre o editor visual de desenvolvimento do mapa.xml em uma janela separada.
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

if ! command -v mvn >/dev/null 2>&1; then
  echo "ERRO: Maven (mvn) não encontrado no PATH." >&2
  exit 1
fi

echo "==> Compilando plugin-mermar e dependências..."
mvn -q -pl plugin-mermar -am -DskipTests compile

SLF4J_VERSION="$(sed -n 's:.*<slf4j.version>\(.*\)</slf4j.version>.*:\1:p' "$ROOT_DIR/pom.xml" | head -1)"
SLF4J_JAR="$HOME/.m2/repository/org/slf4j/slf4j-api/$SLF4J_VERSION/slf4j-api-$SLF4J_VERSION.jar"
if [ ! -f "$SLF4J_JAR" ]; then
  SLF4J_JAR="$(find "$HOME/.m2/repository/org/slf4j/slf4j-api" -name 'slf4j-api-*.jar' ! -name '*-sources.jar' 2>/dev/null | sort -V | tail -1 || true)"
fi
if [ -z "${SLF4J_JAR:-}" ] || [ ! -f "$SLF4J_JAR" ]; then
  echo "ERRO: slf4j-api não encontrado no repositório Maven local." >&2
  exit 1
fi

CP="$ROOT_DIR/plugin-mermar/target/classes:$ROOT_DIR/nexusmod-api/target/classes:$SLF4J_JAR"
JAVA_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}java"

echo "==> Abrindo editor de mapa..."
exec "$JAVA_BIN" --enable-native-access=ALL-UNNAMED -cp "$CP" \
  com.dsg.nexusmod.mermar.EditorMapaMermar "$@"
