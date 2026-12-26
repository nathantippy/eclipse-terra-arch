#!/usr/bin/env bash
# ci-accumulator-properties.sh: run the accumulator property tests used by maven.yml.
# Same command as the workflow:
#   mvn -B -f terraform-accumulator/accumulator/pom.xml test -Dtest='*Properties*Test'
# Optional env: TERRAFORM_ACCUMULATOR. The workflow does not set it.
# Default accumulator path: <repo>/terraform-accumulator.
set -u

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$ROOT" || {
  echo "Cannot cd to the repo root: $ROOT" >&2
  echo "Next action: restore the repo root, then run scripts/ci-accumulator-properties.sh again." >&2
  exit 1
}

ACC="${TERRAFORM_ACCUMULATOR:-$ROOT/terraform-accumulator}"
POM="$ACC/accumulator/pom.xml"

if [ ! -d "$ACC" ]; then
  echo "accumulator repo not found: $ACC" >&2
  echo "Next action: check out terraform-accumulator at terraform-accumulator, then run this script again." >&2
  exit 2
fi

if [ ! -f "$POM" ]; then
  echo "accumulator pom not found: $POM" >&2
  echo "Next action: restore accumulator/pom.xml in terraform-accumulator, then run this script again." >&2
  exit 2
fi

if ! command -v mvn >/dev/null 2>&1; then
  echo "mvn was not found." >&2
  echo "Next action: install Maven, then run scripts/ci-accumulator-properties.sh again." >&2
  exit 127
fi

mvn -B -f "$POM" test -Dtest='*Properties*Test'
rc=$?
if [ "$rc" -ne 0 ]; then
  echo "Next action: read the Maven error above, fix it, then run scripts/ci-accumulator-properties.sh again." >&2
  exit "$rc"
fi
exit 0
