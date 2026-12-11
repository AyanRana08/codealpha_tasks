#!/usr/bin/env sh
set -eu

cd "$(dirname "$0")"

PORT="${PORT:-8000}"
export PORT

if ! command -v node >/dev/null 2>&1; then
    echo "Node.js 18 or newer is required." >&2
    echo "You can also run: python3 -m http.server 8000" >&2
    exit 1
fi

node server.js
