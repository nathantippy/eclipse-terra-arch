#!/usr/bin/env bash
# rehearse-rollback-local.sh: local rollback rehearsal on a temporary directory.
# This script never calls aws, never curls the network, and never signs.
# It refuses any argument that names s3:// or http.
set -u

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$ROOT" || {
  echo "Cannot cd to the repo root: $ROOT" >&2
  echo "Next action: restore the repo root, then run scripts/rehearse-rollback-local.sh again." >&2
  exit 1
}

for a in "$@"; do
  case "$a" in
    *s3://*|*http*)
      echo "Refusing argument that names s3:// or http: $a" >&2
      echo "Next action: run this script with no remote path." >&2
      exit 2
      ;;
  esac
done

DATE=$(date +%Y-%m-%d)
LOG="$ROOT/docs/pipeline/rehearsal-rollback-local-${DATE}.md"
WORKDIR=$(mktemp -d /tmp/rehearse-rollback-local.XXXXXX)
SITE="$WORKDIR/site"
PREV="$WORKDIR/previous"
VER_A="$WORKDIR/version-a"
VER_B="$WORKDIR/version-b"
STEP_FAIL=0
SOURCE_NOTE=""

cleanup() {
  if [ -n "${WORKDIR:-}" ] && [ -d "$WORKDIR" ]; then
    rm -rf "$WORKDIR"
  fi
}
trap cleanup EXIT

mkdir -p "$ROOT/docs/pipeline"

COMMIT=$(git -C "$ROOT" rev-parse HEAD)
WHEN=$(date '+%Y-%m-%d %H:%M:%S %Z')

log() {
  printf '%s\n' "$1" >> "$LOG"
}

is_p2() {
  local d=$1
  [ -f "$d/content.jar" ] && [ -f "$d/artifacts.jar" ] && [ -d "$d/features" ] && [ -d "$d/plugins" ]
}

copy_tree() {
  local src=$1
  local dst=$2
  rm -rf "$dst"
  mkdir -p "$dst"
  cp -a "$src"/. "$dst"/
}

make_sample() {
  local dst=$1
  local tag=$2
  mkdir -p "$dst/features" "$dst/plugins"
  printf 'content-%s\n' "$tag" > "$dst/content.jar"
  printf 'artifacts-%s\n' "$tag" > "$dst/artifacts.jar"
  printf 'feature-%s\n' "$tag" > "$dst/features/sample.feature.jar"
  printf 'plugin-%s\n' "$tag" > "$dst/plugins/sample.plugin.jar"
}

hash_file() {
  sha256sum "$1" | cut -d' ' -f1
}

# Step 1
step1() {
  local wt="$ROOT/update-repo/target/repository"
  local main="/home/user/git/eclipse-terra-arch/update-repo/target/repository"
  if is_p2 "$wt" && is_p2 "$main"; then
    copy_tree "$wt" "$VER_A" || return 1
    copy_tree "$main" "$VER_B" || return 1
    SOURCE_NOTE="Used two real locally built p2 repositories: $wt and $main."
    if [ "$(hash_file "$VER_A/content.jar")" = "$(hash_file "$VER_B/content.jar")" ]; then
      printf 'marker-b\n' >> "$VER_B/content.jar"
      SOURCE_NOTE="$SOURCE_NOTE The two trees matched, so version B content.jar got a local marker."
    fi
    return 0
  fi
  make_sample "$VER_A" "A" || return 1
  make_sample "$VER_B" "B" || return 1
  SOURCE_NOTE="Made sample site trees. Two real locally built p2 repositories were not both present."
  if is_p2 "$wt"; then
    SOURCE_NOTE="$SOURCE_NOTE Found only $wt."
  elif is_p2 "$main"; then
    SOURCE_NOTE="$SOURCE_NOTE Found only $main."
  fi
  return 0
}

# Step 2
step2() {
  copy_tree "$VER_A" "$SITE" || return 1
  copy_tree "$VER_A" "$PREV" || return 1
  return 0
}

# Step 3: mirror B onto the site
step3() {
  copy_tree "$VER_B" "$SITE" || return 1
  return 0
}

# Step 4: restore the kept copy of A
step4() {
  copy_tree "$PREV" "$SITE" || return 1
  return 0
}

# Step 5: SHA-256 of metadata and every features/plugins jar equals A
step5() {
  local rel ha hs
  local bad=0
  while IFS= read -r rel; do
    [ -n "$rel" ] || continue
    if [ ! -f "$SITE/$rel" ]; then
      echo "missing in site: $rel" >&2
      bad=1
      continue
    fi
    ha=$(hash_file "$VER_A/$rel")
    hs=$(hash_file "$SITE/$rel")
    if [ "$ha" != "$hs" ]; then
      echo "hash differs: $rel" >&2
      bad=1
    fi
  done < <(cd "$VER_A" && find . -type f | sed 's#^\./##' | sort)
  while IFS= read -r rel; do
    [ -n "$rel" ] || continue
    if [ ! -e "$VER_A/$rel" ]; then
      echo "extra file in site: $rel" >&2
      bad=1
    fi
  done < <(cd "$SITE" && find . -type f | sed 's#^\./##' | sort)
  [ "$bad" -eq 0 ] || return 1
  return 0
}

run_step() {
  local n=$1
  local title=$2
  shift 2
  local rc=0
  set +e
  "$@"
  rc=$?
  set -e
  log "${n}. ${title} exit=${rc}"
  if [ "$rc" -ne 0 ]; then
    STEP_FAIL=1
  fi
  return 0
}

: > "$LOG"
log "# Local rollback rehearsal"
log ""
log "Date and time: $WHEN"
log "Commit: $COMMIT"
log "This is a local rehearsal on a temporary directory. It is not a production rehearsal."
log ""
log "## Scope"
log ""
log "This rehearsal ran only on a local temporary directory. It did not run on the live site. It did not call AWS."
log ""
log "## Steps"
log ""

run_step 1 "Make or find site version A and version B." step1
log "Source: $SOURCE_NOTE"
run_step 2 "Publish A to the local site and keep a copy of A." step2
run_step 3 "Publish B to the local site and remove files not in B." step3
run_step 4 "Restore the kept copy of A and remove files not in A." step4
run_step 5 "Verify SHA-256 of every file in the site against A, and check for extra files." step5

log ""
if [ "$STEP_FAIL" -eq 0 ]; then
  log "Final result: PASS"
  exit 0
fi
log "Final result: FAIL"
echo "Next action: read $LOG, fix the failed step, then run this script again." >&2
exit 1
