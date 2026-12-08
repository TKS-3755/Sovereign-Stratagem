#!/bin/sh
# Build the terminal game (build/sovereign) and the browser engine (build/sovereign_web.wasm).
set -e
cd "$(dirname "$0")/.."
ZOOMY="${ZOOMY:-python3 /home/claude/zoomy/zoomy.py}"
python3 tools/build.py
mkdir -p build
$ZOOMY sovereign.zmy --native -o build/sovereign
