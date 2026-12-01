#!/usr/bin/env bash
# local-run.sh: build Terra Architect and start the standalone product on this computer.
# Usage: scripts/local-run.sh [--build-only] [--no-build]
#   --build-only  build and test, do not start the product.
#   --no-build    start the product that the last build made.
# Needs: JDK 21 and Maven 3.9. Linux x86_64 (GTK). No Python.
set -eu
ROOT=$(cd "$(dirname "$0")/.." && pwd)
BUILD=1; START=1
for a in "$@"; do
  case "$a" in
    --build-only) START=0 ;;
    --no-build) BUILD=0 ;;
    *) echo "unknown option: $a"; echo "Next action: use --build-only or --no-build."; exit 2 ;;
  esac
done
cd "$ROOT"
if [ "$BUILD" = 1 ]; then
  mvn -B package --file pom.xml -Daether.connector.http.retryHandler.count=5 || {
    echo "build failed"; echo "Next action: read the first [ERROR] line above, fix it, then run this script again."; exit 1; }
fi
[ "$START" = 1 ] || exit 0
APP="$ROOT/build-product/target/products/terraarch/linux/gtk/x86_64/terraarch"
[ -x "$APP" ] || { echo "product not found: $APP"; echo "Next action: run scripts/local-run.sh --build-only first."; exit 1; }
WS=${TA_WORKSPACE:-$HOME/terraarch-local-workspace}
exec "$APP" -data "$WS"
