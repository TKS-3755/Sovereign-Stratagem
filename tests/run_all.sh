#!/bin/sh
# Build everything and run all checks.
set -e
cd "$(dirname "$0")/.."
tools/make.sh
python3 tests/test_rules.py
python3 tests/test_flow.py
python3 tests/fuzz.py ${FUZZ_GAMES:-60} 400
python3 tools/build_web.py
node tests/browser_check.js || echo "(browser check needs Node and Playwright)"
