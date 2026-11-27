#!/bin/sh
# Deploy the built p2 repository to the update sites, then verify them.
#
# DEFAULT IS A DRY RUN. Nothing is uploaded or removed unless --execute is given.
#
# Usage:
#   tools/deploy-update-site.sh                    # dry run: show what sync would do
#   tools/deploy-update-site.sh --verify-only      # only compare the live sites with the local build
#   tools/deploy-update-site.sh --execute          # upload new and changed files, then verify
#   tools/deploy-update-site.sh --execute --delete-stale
#                                                  # also remove files that are not in the build
#
# Why: the Maven deployS3 goal only adds files. It never removes old ones, so
# old jars stay on the sites (update had 20 objects, update-lts had 39).
# update-lts mirrors update: both get the same repository.
#
# Needs: the aws CLI with credentials from the normal environment, curl, sha256sum.
# This script never prints credentials.
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
REPO="$ROOT/update-repo/target/repository"
BUCKET="terraarch.net"
REGION="us-east-2"
SITES="update update-lts"
BASE_URL="https://terraarch.net"

MODE=dryrun
DELETE=""
for a in "$@"; do
  case "$a" in
    --execute) MODE=execute ;;
    --verify-only) MODE=verify ;;
    --delete-stale) DELETE="--delete" ;;
    -h|--help) sed -n 2,20p "$0"; exit 0 ;;
    *) echo "Unknown option: $a"; exit 2 ;;
  esac
done

[ -f "$REPO/content.jar" ] || { echo "No build at $REPO. Run the build first."; exit 2; }
[ -f "$REPO/artifacts.jar" ] || { echo "No artifacts.jar at $REPO."; exit 2; }

if [ "$MODE" != verify ]; then
  for s in $SITES; do
    echo "== sync $REPO -> s3://$BUCKET/$s/ ($MODE${DELETE:+, delete stale})"
    if [ "$MODE" = execute ]; then
      aws s3 sync "$REPO/" "s3://$BUCKET/$s/" --region "$REGION" $DELETE
    else
      aws s3 sync "$REPO/" "s3://$BUCKET/$s/" --region "$REGION" --delete --dryrun
      echo "   (dry run: lines with 'delete' are only removed with --delete-stale)"
    fi
  done
  [ "$MODE" = execute ] || { echo "Dry run done. Nothing was changed."; exit 0; }
fi

# Verify: the live metadata and every artifact must match the local build.
FAIL=0
TMP=$(mktemp -d)
for s in $SITES; do
  echo "== verify $BASE_URL/$s/"
  for f in content.jar artifacts.jar; do
    if curl -fsS -o "$TMP/$f" "$BASE_URL/$s/$f"; then
      L=$(sha256sum "$REPO/$f" | cut -d' ' -f1)
      R=$(sha256sum "$TMP/$f" | cut -d' ' -f1)
      if [ "$L" = "$R" ]; then echo "   OK   $f"; else echo "   DIFF $f (live is not this build; a CDN cache can delay it)"; FAIL=1; fi
    else
      echo "   MISS $f"; FAIL=1
    fi
  done
  for p in $(cd "$REPO" && find features plugins -type f -name '*.jar' | sort); do
    L=$(sha256sum "$REPO/$p" | cut -d' ' -f1)
    if curl -fsS -o "$TMP/a.jar" "$BASE_URL/$s/$p"; then
      R=$(sha256sum "$TMP/a.jar" | cut -d' ' -f1)
      if [ "$L" = "$R" ]; then echo "   OK   $p"; else echo "   DIFF $p"; FAIL=1; fi
    else
      echo "   MISS $p"; FAIL=1
    fi
  done
done
rm -f "$TMP"/*.jar
rmdir "$TMP"
[ "$FAIL" = 0 ] && echo "Verify: PASS" || echo "Verify: FAIL"
exit "$FAIL"
