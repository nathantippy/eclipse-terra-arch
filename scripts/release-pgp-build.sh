#!/usr/bin/env bash
# release-pgp-build.sh: signed Maven build of the p2 update site.
# Run from the repo root or from any other directory.
# The script finds the repo root from its own path and runs Maven there.
#
# This script never prints the passphrase.
# This script never puts the passphrase on a command line.
# This script never uploads files to S3. Upload is a separate owner step.
set -euo pipefail

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
REPO_ROOT=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)

SECRET_ID="${SECRET_ID:-terraarch/release/pgp-passphrase}"
REGION="${AWS_REGION:-us-east-2}"
PROFILE=""
KEY_ID=""
LOCAL_TEST_DIR=""

TMP_PRIV=""
PASS_FILE=""

usage() {
  cat <<'EOF'
Usage: scripts/release-pgp-build.sh [options]

Read the release passphrase. Run the signed Maven build.
Check that the p2 metadata holds pgp.signatures and pgp.publicKeys.
This script does not upload to S3.

Options:
  --secret-id ID         AWS secret name. Env SECRET_ID.
                         Default: terraarch/release/pgp-passphrase
  --region REGION        AWS region. Env AWS_REGION. Default: us-east-2
  --profile NAME         Optional AWS CLI profile.
  --key-id ID            Signing key id or fingerprint.
                         If omitted, use the one secret primary key.
  --local-test-dir DIR   Test mode. Read DIR/passphrase.txt.
                         Use DIR/gnupg as the GnuPG home. Do not call AWS.
  --help                 Show this help.

AWS mode needs the aws CLI and secretsmanager:GetSecretValue.
EOF
}

die() {
  echo "$1" >&2
  exit 1
}

need_value() {
  local flag=$1
  local value=${2:-}
  if [ -z "$value" ]; then
    die "Missing value for $flag."
  fi
}

cleanup() {
  if [ -n "${TMP_PRIV}" ] && [ -d "${TMP_PRIV}" ]; then
    rm -rf "${TMP_PRIV}"
  fi
}

# AWS CLI --output text adds one trailing newline. Remove that one newline.
strip_one_trailing_newline() {
  local file=$1
  local lines=0
  if [ ! -s "$file" ]; then
    return 0
  fi
  lines=$(tail -c 1 "$file" | wc -l)
  if [ "$lines" -eq 1 ]; then
    if command -v truncate >/dev/null 2>&1; then
      truncate -s -1 "$file"
    else
      head -c -1 "$file" > "$file.stripped"
      mv -- "$file.stripped" "$file"
    fi
    chmod 600 "$file"
  fi
}

count_token() {
  local text=$1
  local token=$2
  local matches=""
  local n=0
  matches=$(printf '%s' "$text" | grep -o -- "$token" || true)
  if [ -n "$matches" ]; then
    n=$(printf '%s\n' "$matches" | wc -l | tr -d ' ')
  fi
  printf '%s' "$n"
}

# Extract p2 artifacts metadata text from one file.
extract_artifacts_meta() {
  local path=$1
  local tmpjar=""
  case "$path" in
    *.jar)
      unzip -p -- "$path"
      ;;
    *.xml.xz)
      xz -dc -- "$path"
      ;;
    *.xml)
      cat -- "$path"
      ;;
    *.zip)
      local member=""
      member=$(unzip -l -- "$path" | awk '$NF ~ /(^|\/)artifacts\.jar$/ { print $NF; exit }')
      if [ -n "$member" ]; then
        tmpjar="$TMP_PRIV/zip-artifacts.jar"
        unzip -p -- "$path" "$member" > "$tmpjar"
        unzip -p -- "$tmpjar"
        return 0
      fi
      member=$(unzip -l -- "$path" | awk '$NF ~ /(^|\/)artifacts\.xml\.xz$/ { print $NF; exit }')
      if [ -n "$member" ]; then
        unzip -p -- "$path" "$member" | xz -dc
        return 0
      fi
      member=$(unzip -l -- "$path" | awk '$NF ~ /(^|\/)artifacts\.xml$/ { print $NF; exit }')
      if [ -n "$member" ]; then
        unzip -p -- "$path" "$member"
        return 0
      fi
      die "The zip $path has no artifacts.jar, artifacts.xml.xz, or artifacts.xml."
      ;;
    *)
      die "Do not know how to read artifacts metadata from $path."
      ;;
  esac
}

check_signed_file() {
  local path=$1
  local meta=""
  local sigs=0
  local keys=0
  if [ ! -f "$path" ]; then
    die "Missing signed file: $path"
  fi
  meta=$(extract_artifacts_meta "$path")
  sigs=$(count_token "$meta" "pgp.signatures")
  keys=$(count_token "$meta" "pgp.publicKeys")
  echo "$path pgp.signatures=$sigs pgp.publicKeys=$keys"
  if [ "$sigs" -lt 1 ] || [ "$keys" -lt 1 ]; then
    die "The file $path needs at least one pgp.signatures value and one pgp.publicKeys value."
  fi
}

while [ $# -gt 0 ]; do
  case "$1" in
    --secret-id)
      need_value "$1" "${2:-}"
      SECRET_ID=$2
      shift 2
      ;;
    --secret-id=*)
      SECRET_ID=${1#*=}
      shift
      ;;
    --region)
      need_value "$1" "${2:-}"
      REGION=$2
      shift 2
      ;;
    --region=*)
      REGION=${1#*=}
      shift
      ;;
    --profile)
      need_value "$1" "${2:-}"
      PROFILE=$2
      shift 2
      ;;
    --profile=*)
      PROFILE=${1#*=}
      shift
      ;;
    --key-id)
      need_value "$1" "${2:-}"
      KEY_ID=$2
      shift 2
      ;;
    --key-id=*)
      KEY_ID=${1#*=}
      shift
      ;;
    --local-test-dir)
      need_value "$1" "${2:-}"
      LOCAL_TEST_DIR=$2
      shift 2
      ;;
    --local-test-dir=*)
      LOCAL_TEST_DIR=${1#*=}
      shift
      ;;
    --help|-h)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

command -v gpg >/dev/null 2>&1 || die "gpg was not found. Install GnuPG, then run this script again."
command -v mvn >/dev/null 2>&1 || die "mvn was not found. Install Maven, then run this script again."
command -v unzip >/dev/null 2>&1 || die "unzip was not found."
command -v xz >/dev/null 2>&1 || die "xz was not found."

umask 077
TMP_PRIV=$(mktemp -d)
chmod 700 "$TMP_PRIV"
PASS_FILE="$TMP_PRIV/passphrase"
trap cleanup EXIT

AWS_ARGS=(--region "$REGION")
if [ -n "$PROFILE" ]; then
  AWS_ARGS+=(--profile "$PROFILE")
fi

if [ -n "$LOCAL_TEST_DIR" ]; then
  LOCAL_TEST_DIR=$(CDPATH= cd -- "$LOCAL_TEST_DIR" && pwd)
  if [ ! -f "$LOCAL_TEST_DIR/passphrase.txt" ]; then
    die "Local test passphrase file is missing: $LOCAL_TEST_DIR/passphrase.txt"
  fi
  if [ ! -d "$LOCAL_TEST_DIR/gnupg" ]; then
    die "Local test GnuPG home is missing: $LOCAL_TEST_DIR/gnupg"
  fi
  export GNUPGHOME="$LOCAL_TEST_DIR/gnupg"
  cp -- "$LOCAL_TEST_DIR/passphrase.txt" "$PASS_FILE"
  chmod 600 "$PASS_FILE"
else
  command -v aws >/dev/null 2>&1 || die "aws was not found. Install the AWS CLI, then run this script again."
  # Write the secret to the private file. Do not print it.
  aws secretsmanager get-secret-value "${AWS_ARGS[@]}" \
    --secret-id "$SECRET_ID" \
    --query SecretString \
    --output text > "$PASS_FILE"
  chmod 600 "$PASS_FILE"
  strip_one_trailing_newline "$PASS_FILE"
fi

if [ ! -s "$PASS_FILE" ]; then
  die "The passphrase file is empty."
fi

if [ -z "$KEY_ID" ]; then
  mapfile -t PRIMARY_FPRS < <(gpg --batch --list-secret-keys --with-colons | awk -F: '
    $1 == "sec" { want = 1; next }
    $1 == "fpr" && want { print $10; want = 0 }
  ')
  if [ "${#PRIMARY_FPRS[@]}" -eq 1 ]; then
    KEY_ID=${PRIMARY_FPRS[0]}
  else
    die "Pass --key-id. This GnuPG home has ${#PRIMARY_FPRS[@]} secret primary keys."
  fi
fi

MVN_ARGS=(-B verify -Pbuild,pgp-sign "-Dgpg.keyname=$KEY_ID")
if [ -n "$LOCAL_TEST_DIR" ]; then
  # tycho-gpg-plugin 4.0.13 maps homedir to the Maven property gpg.homedir.
  MVN_ARGS+=("-Dgpg.homedir=$LOCAL_TEST_DIR/gnupg")
fi

# Pass the passphrase only in the Maven child environment.
# Do not use Maven debug output.
(
  cd -- "$REPO_ROOT"
  MAVEN_GPG_PASSPHRASE="$(cat -- "$PASS_FILE")" mvn "${MVN_ARGS[@]}"
)

REPO_DIR="$REPO_ROOT/update-repo/target/repository"
check_signed_file "$REPO_DIR/artifacts.jar"
if [ -f "$REPO_DIR/artifacts.xml.xz" ]; then
  check_signed_file "$REPO_DIR/artifacts.xml.xz"
elif [ -f "$REPO_DIR/artifacts.xml" ]; then
  check_signed_file "$REPO_DIR/artifacts.xml"
else
  die "Missing $REPO_DIR/artifacts.xml.xz and $REPO_DIR/artifacts.xml."
fi

shopt -s nullglob
ZIPS=("$REPO_ROOT"/update-repo/target/update-repo-*.zip)
shopt -u nullglob
if [ "${#ZIPS[@]}" -eq 0 ]; then
  die "No zip matched update-repo/target/update-repo-*.zip."
fi
for zip in "${ZIPS[@]}"; do
  check_signed_file "$zip"
done

echo "Signed build check passed. This script did not upload to S3."
