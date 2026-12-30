#!/usr/bin/env bash
# Kaghaz DMS - start script (Java backend + HTML/CSS/JS frontend).
# Usage: ./run.sh            (port 3004)   or   PORT=8080 ./run.sh
set -euo pipefail
cd "$(dirname "$0")"

PORT="${PORT:-3004}"
JAVA_BIN="${JAVA_BIN:-}"

if [ -z "$JAVA_BIN" ]; then
  if [ -x "$HOME/jdk/bin/java" ]; then
    JAVA_BIN="$HOME/jdk/bin/java"
  elif [ -x ".runtime/jdk/bin/java" ]; then
    JAVA_BIN=".runtime/jdk/bin/java"
  elif command -v java >/dev/null 2>&1; then
    JAVA_BIN="$(command -v java)"
  else
    echo "Java 21 was not found. Install a JDK 21+ or set JAVA_BIN to its bin/java path." >&2
    exit 1
  fi
fi

if [ ! -f build/classes/kaghaz/Main.class ] || [ -n "$(find backend/src -name '*.java' -newer build/classes/kaghaz/Main.class 2>/dev/null)" ]; then
  echo "Compiling Java backend..."
  "$(dirname "$JAVA_BIN")/javac" -encoding UTF-8 -cp "lib/gson-2.11.0.jar:lib/jbcrypt-0.4.jar" -d build/classes $(find backend/src -name '*.java')
fi

if [ ! -f .env ] && [ -f .env.example ]; then
  cp .env.example .env
  echo "Created .env from .env.example."
fi

echo "Kaghaz DMS is starting at http://localhost:${PORT}"
exec "$JAVA_BIN" -cp "build/classes:lib/gson-2.11.0.jar:lib/jbcrypt-0.4.jar" kaghaz.Main "$PORT"
