#!/usr/bin/env bash
# Run the same resource checks as the standalone workflow before a local build.
set -euo pipefail
cd "$(dirname "$0")/.."
node tools/wood.mjs --check
python3 -B tools/check-regions.py
node tools/course.mjs --check
python3 -B tools/check_scenes.py
