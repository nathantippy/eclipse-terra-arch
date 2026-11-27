#!/bin/sh
# Check a copy of editor.jar against the recorded sha256.
# Usage: tools/verify-editor-jar.sh [path-to-editor.jar]
# Default path: terra-arch/editor.jar (relative to the repository root).
# This script only reads. It never removes or changes editor.jar.
set -e
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
JAR="${1:-$ROOT/terra-arch/editor.jar}"
EXPECTED=$(cut -d' ' -f1 "$ROOT/terra-arch/editor.jar.sha256")
if [ ! -f "$JAR" ]; then
  echo "MISSING: $JAR (see docs/editor-jar.md)"
  exit 2
fi
ACTUAL=$(sha256sum "$JAR" | cut -d' ' -f1)
if [ "$ACTUAL" = "$EXPECTED" ]; then
  echo "OK: $JAR"
else
  echo "MISMATCH: $JAR"
  echo "  expected $EXPECTED"
  echo "  actual   $ACTUAL"
  exit 1
fi
