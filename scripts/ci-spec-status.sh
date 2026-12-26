#!/usr/bin/env bash
# ci-spec-status.sh: run the spec status check used by .github/workflows/maven.yml.
# The workflow checks out terraform-accumulator at terraform-accumulator.
# Usage: scripts/ci-spec-status.sh [accumulator-repo]
# Optional env: TERRAFORM_ACCUMULATOR. The workflow does not set it.
# Default path: $GITHUB_WORKSPACE/terraform-accumulator, else <repo>/terraform-accumulator.
set -u

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$ROOT" || {
  echo "Cannot cd to the repo root: $ROOT" >&2
  echo "Next action: restore the repo root, then run scripts/ci-spec-status.sh again." >&2
  exit 1
}

if [ ! -f "$ROOT/tools/spec-status.sh" ]; then
  echo "tools/spec-status.sh is missing." >&2
  echo "Next action: restore tools/spec-status.sh, then run scripts/ci-spec-status.sh again." >&2
  exit 2
fi

ACC="${1:-}"
if [ -z "$ACC" ]; then
  if [ -n "${TERRAFORM_ACCUMULATOR:-}" ]; then
    ACC="$TERRAFORM_ACCUMULATOR"
  elif [ -n "${GITHUB_WORKSPACE:-}" ]; then
    ACC="$GITHUB_WORKSPACE/terraform-accumulator"
  else
    ACC="$ROOT/terraform-accumulator"
  fi
fi

if [ ! -d "$ACC" ]; then
  echo "accumulator repo not found: $ACC" >&2
  echo "Next action: check out terraform-accumulator at terraform-accumulator, or pass its path." >&2
  exit 2
fi

bash "$ROOT/tools/spec-status.sh" "$ACC"
rc=$?
if [ "$rc" -ne 0 ]; then
  echo "Next action: fix the spec status gaps above, then run scripts/ci-spec-status.sh again." >&2
  exit "$rc"
fi
exit 0
