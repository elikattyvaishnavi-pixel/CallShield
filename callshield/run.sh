#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
echo "Starting CallShield at http://${CALLSHIELD_HOST:-127.0.0.1}:${CALLSHIELD_PORT:-8765}"
exec python3 -m uvicorn backend.app:app --host "${CALLSHIELD_HOST:-127.0.0.1}" --port "${CALLSHIELD_PORT:-8765}"
