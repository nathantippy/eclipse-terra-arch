#!/usr/bin/env bash
# ci-build.sh: run the Maven package step used by .github/workflows/maven.yml.
# Same command as the workflow:
#   mvn -B package --file pom.xml -Daether.connector.http.retryHandler.count=5
set -u

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$ROOT" || {
  echo "Cannot cd to the repo root: $ROOT" >&2
  echo "Next action: restore the repo root, then run scripts/ci-build.sh again." >&2
  exit 1
}

if [ ! -f "$ROOT/pom.xml" ]; then
  echo "pom.xml is missing at the repo root." >&2
  echo "Next action: restore pom.xml, then run scripts/ci-build.sh again." >&2
  exit 2
fi

if ! command -v mvn >/dev/null 2>&1; then
  echo "mvn was not found." >&2
  echo "Next action: install Maven, then run scripts/ci-build.sh again." >&2
  exit 127
fi

mvn -B package --file pom.xml -Daether.connector.http.retryHandler.count=5
rc=$?
if [ "$rc" -ne 0 ]; then
  echo "Next action: read the first [ERROR] line above, fix it, then run scripts/ci-build.sh again." >&2
  exit "$rc"
fi
exit 0
