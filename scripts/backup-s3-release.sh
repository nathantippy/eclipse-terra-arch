#!/usr/bin/env bash
# Back up the live Terra Architect S3 release prefixes to a local directory.
#
# DEFAULT IS A DRY RUN. Nothing is downloaded and S3 is not contacted unless
# --execute is given.
#
# Usage:
#   scripts/backup-s3-release.sh                 # dry run: print sources and destination
#   scripts/backup-s3-release.sh --dest DIR      # override parent or full destination
#   scripts/backup-s3-release.sh --execute       # download the three prefixes, then write SHA256SUMS.txt
#   scripts/backup-s3-release.sh --help
#
# Sources (download only; never upload, never delete):
#   s3://terraarch.net/update
#   s3://terraarch.net/update-lts
#   s3://terraarch.net/update-image
#
# Default destination:
#   /home/user/terraarch-s3-backups/backup-<YYYYMMDD-HHMMSS>
#
# --dest DIR:
#   If the basename of DIR starts with backup-, DIR is the full destination.
#   Otherwise DIR is the parent and backup-<YYYYMMDD-HHMMSS> is created under it.
#
# After --execute, SHA256SUMS.txt in the backup directory lists every downloaded
# file with paths relative to that directory, sorted, so a rollback can be
# checked with: sha256sum -c SHA256SUMS.txt
#
# Needs: the aws CLI with credentials from the normal environment, sha256sum.
# Region: us-east-2. This script never prints credentials.
set -eu

BUCKET="terraarch.net"
REGION="us-east-2"
PREFIXES="update update-lts update-image"
DEFAULT_PARENT="/home/user/terraarch-s3-backups"
STAMP=$(date +%Y%m%d-%H%M%S)

MODE=dryrun
DEST_PARENT="$DEFAULT_PARENT"
DEST_FULL=""

usage() {
  sed -n '2,28p' "$0"
}

while [ $# -gt 0 ]; do
  case "$1" in
    --execute) MODE=execute; shift ;;
    --dest)
      [ $# -ge 2 ] || { echo "Missing value for --dest"; exit 2; }
      dest_arg=$2
      base=$(basename -- "$dest_arg")
      case "$base" in
        backup-*) DEST_FULL=$dest_arg ;;
        *) DEST_PARENT=$dest_arg ;;
      esac
      shift 2
      ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown option: $1"; exit 2 ;;
  esac
done

if [ -n "$DEST_FULL" ]; then
  DEST=$DEST_FULL
else
  DEST="$DEST_PARENT/backup-$STAMP"
fi

echo "Backup mode: $MODE"
echo "Destination: $DEST"
for p in $PREFIXES; do
  echo "Source: s3://$BUCKET/$p  ->  $DEST/$p"
done

if [ "$MODE" != execute ]; then
  echo "Dry run done. Nothing was changed. S3 was not contacted."
  exit 0
fi

command -v aws >/dev/null 2>&1 || { echo "aws CLI was not found."; exit 2; }
command -v sha256sum >/dev/null 2>&1 || { echo "sha256sum was not found."; exit 2; }

mkdir -p "$DEST"
for p in $PREFIXES; do
  echo "== download s3://$BUCKET/$p -> $DEST/$p"
  mkdir -p "$DEST/$p"
  aws s3 sync "s3://$BUCKET/$p" "$DEST/$p" --region "$REGION"
done

SUMS="$DEST/SHA256SUMS.txt"
(
  cd "$DEST"
  find . -type f ! -name SHA256SUMS.txt | sed 's|^\./||' | LC_ALL=C sort | while IFS= read -r f; do
    sha256sum "$f"
  done
) > "$SUMS"

echo "Wrote $SUMS"
echo "Verify with: (cd \"$DEST\" && sha256sum -c SHA256SUMS.txt)"
