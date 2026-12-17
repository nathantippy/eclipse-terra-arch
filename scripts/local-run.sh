#!/usr/bin/env bash
# local-run.sh: build Terra Architect and start the standalone product on this computer.
# Usage: scripts/local-run.sh [--build-only] [--no-build]
#   --build-only  Run mvn verify under Xvfb, then each tools/*/run-unit-tests.sh.
#                 The product stays stopped.
#   --no-build    start the product that the last build made.
# Needs: JDK 21 and Maven 3.9. Linux x86_64 (GTK). No Python.
# --build-only uses MVN when that file is executable.
# Otherwise it uses /home/user/tools/maven/bin/mvn, then mvn on PATH.
# It passes MVN_ARGS to mvn. Maven also reads MAVEN_OPTS.
# It also downloads the jars that tools/*/run-unit-tests.sh names.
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

# Pick a Maven program for --build-only. Export MVN for tools/ui-test-xvfb.sh.
resolve_mvn() {
  if [ -n "${MVN:-}" ] && [ -x "$MVN" ]; then
    return 0
  fi
  if [ -z "${MVN:-}" ] && [ -x /home/user/tools/maven/bin/mvn ]; then
    MVN=/home/user/tools/maven/bin/mvn
    return 0
  fi
  local name=${MVN:-mvn}
  local found
  found=$(command -v "$name" 2>/dev/null || true)
  if [ -n "$found" ] && [ -x "$found" ]; then
    MVN=$found
    return 0
  fi
  return 1
}

# The headless runners name these jars. mvn verify does not download them.
fetch_unit_jars() {
  local spec args
  for spec in \
    org.slf4j:slf4j-api:1.7.36 \
    org.slf4j:slf4j-simple:1.7.25 \
    junit:junit:4.13.2 \
    org.hamcrest:hamcrest-core:1.3
  do
    args=(-B dependency:get "-Dartifact=${spec}" -Daether.connector.http.retryHandler.count=5)
    if [ -n "${MVN_ARGS:-}" ]; then
      set -f
      # shellcheck disable=SC2086
      args+=($MVN_ARGS)
      set +f
    fi
    if ! "$MVN" "${args[@]}"; then
      echo "Could not download ${spec}."
      echo "Next action: read the Maven error above, then run scripts/local-run.sh --build-only again."
      exit 1
    fi
  done
}

# Point the headless unit tests at the repo Maven just filled.
# Command-line MVN_ARGS wins over MAVEN_OPTS.
apply_repo_local() {
  local arg repo=
  set -f
  for arg in ${MAVEN_OPTS:-} ${MVN_ARGS:-}; do
    case "$arg" in
      -Dmaven.repo.local=*) repo=${arg#-Dmaven.repo.local=} ;;
    esac
  done
  set +f
  if [ -n "$repo" ]; then
    export M2=$repo
  fi
}

build_and_test() {
  if ! resolve_mvn; then
    echo "Maven was not found."
    echo "Next action: install Maven, or set MVN to the full path of mvn."
    exit 1
  fi
  export MVN
  if [ ! -f "$ROOT/tools/ui-test-xvfb.sh" ]; then
    echo "The Xvfb verify script is missing."
    echo "Next action: restore tools/ui-test-xvfb.sh, then run scripts/local-run.sh --build-only again."
    exit 1
  fi
  "$ROOT/tools/ui-test-xvfb.sh" || {
    echo "Next action: fix the verify error above, then run scripts/local-run.sh --build-only again."
    exit 1
  }
  fetch_unit_jars
  apply_repo_local
  local found=0
  local t
  while IFS= read -r t; do
    [ -f "$t" ] || continue
    found=1
    echo "Run $t"
    if ! bash "$t"; then
      echo "Unit tests failed: $t"
      echo "Next action: fix the unit test failure above, then run scripts/local-run.sh --build-only again."
      exit 1
    fi
  done < <(printf '%s\n' "$ROOT"/tools/*/run-unit-tests.sh | sort)
  if [ "$found" != 1 ]; then
    echo "No headless unit test script was found."
    echo "Next action: restore tools/*/run-unit-tests.sh, then run scripts/local-run.sh --build-only again."
    exit 1
  fi
}

if [ "$BUILD" = 1 ] && [ "$START" = 0 ]; then
  build_and_test
  exit 0
fi
if [ "$BUILD" = 1 ]; then
  mvn -B package --file pom.xml -Daether.connector.http.retryHandler.count=5 || {
    echo "build failed"; echo "Next action: read the first [ERROR] line above, fix it, then run this script again."; exit 1; }
fi
[ "$START" = 1 ] || exit 0
APP="$ROOT/build-product/target/products/terraarch/linux/gtk/x86_64/terraarch"
[ -x "$APP" ] || { echo "product not found: $APP"; echo "Next action: run scripts/local-run.sh --build-only first."; exit 1; }
WS=${TA_WORKSPACE:-$HOME/terraarch-local-workspace}
exec "$APP" -data "$WS"
