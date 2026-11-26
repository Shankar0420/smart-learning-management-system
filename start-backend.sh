#!/usr/bin/env zsh
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"

# Spring Boot does not auto-source shell .env syntax; load .env or backend/.env if present
if [[ -f "$ROOT_DIR/.env" ]]; then
  set -a
  source "$ROOT_DIR/.env"
  set +a
elif [[ -f "$ROOT_DIR/backend/.env" ]]; then
  set -a
  source "$ROOT_DIR/backend/.env"
  set +a
fi

RAW_SECRET="${JWT_SECRET:-}"
TRIMMED_SECRET="$(printf '%s' "$RAW_SECRET" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"

if [[ -z "$TRIMMED_SECRET" || "$TRIMMED_SECRET" == REPLACE_WITH* || "$TRIMMED_SECRET" == \<*\> ]]; then
  echo "ERROR: JWT_SECRET is not configured with a valid random secret." >&2
  echo "On macOS, export a strong HS256 secret before starting the backend:" >&2
  echo '  export JWT_SECRET="$(openssl rand -base64 32)"' >&2
  echo "Or set JWT_SECRET in a gitignored .env file (copied from .env.example)." >&2
  exit 1
fi

if [[ -z "${JAVA_HOME:-}" && -d "/opt/homebrew/opt/openjdk@17" ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17"
  export PATH="$JAVA_HOME/bin:$PATH"
fi

cd "$ROOT_DIR"
exec mvn -f backend/pom.xml spring-boot:run "$@"
