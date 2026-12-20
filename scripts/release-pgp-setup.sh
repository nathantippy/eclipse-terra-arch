#!/usr/bin/env bash
# release-pgp-setup.sh: make the release PGP signing key and store its passphrase.
# Run from the repo root or from any other directory.
# The script finds the repo root from its own path.
#
# This script never prints the passphrase.
# This script never puts the passphrase on a command line.
# This script never uploads files to S3.
set -euo pipefail

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
REPO_ROOT=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)

SECRET_ID="${SECRET_ID:-terraarch/release/pgp-passphrase}"
REGION="${AWS_REGION:-us-east-2}"
PROFILE=""
NAME="TerraArch Release Signing"
EMAIL="release@terraarch.net"
EXPORT_PUB="$REPO_ROOT/target/terraarch-signing-key.asc"
PUBLISH=0
ROTATE=0
LOCAL_TEST_DIR=""

TMP_PRIV=""
PASS_FILE=""

usage() {
  cat <<'EOF'
Usage: scripts/release-pgp-setup.sh [options]

Make one RSA 4096 release signing key. Store the passphrase.
Write the public key to a file. Print the fingerprint and the next command.

Options:
  --secret-id ID         AWS secret name. Env SECRET_ID.
                         Default: terraarch/release/pgp-passphrase
  --region REGION        AWS region. Env AWS_REGION. Default: us-east-2
  --profile NAME         Optional AWS CLI profile.
  --name NAME            Key user name. Default: TerraArch Release Signing
  --email EMAIL          Key user email. Default: release@terraarch.net
  --export-pub PATH      Armored public key file.
                         Default: <repo root>/target/terraarch-signing-key.asc
  --publish              Send the public key to keys.openpgp.org. Off by default.
  --rotate               Replace an existing AWS secret. Off by default.
  --local-test-dir DIR   Test mode. Use DIR/gnupg as the GnuPG home.
                         Write the passphrase to DIR/passphrase.txt.
                         Do not call AWS.
  --help                 Show this help.

AWS mode needs the aws CLI.
The IAM actions are secretsmanager:DescribeSecret, secretsmanager:CreateSecret,
and secretsmanager:PutSecretValue.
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

# Make a 24 character passphrase from A-Z, a-z, and 0-9.
# Read random bytes, encode them, keep only those characters, and repeat
# until the result has 24 characters.
generate_passphrase() {
  local out=""
  local chunk=""
  while [ "${#out}" -lt 24 ]; do
    chunk=$(head -c 48 /dev/urandom | base64 | tr -cd 'A-Za-z0-9')
    out="${out}${chunk}"
  done
  printf '%s' "${out:0:24}"
}

# Return 0 when a secret key with this email already exists.
secret_key_email_exists() {
  local email=$1
  local listing=""
  listing=$(gpg --batch --list-secret-keys --with-colons 2>/dev/null || true)
  printf '%s\n' "$listing" | awk -F: -v email="$email" '
    $1 == "uid" && index($10, "<" email ">") { found = 1 }
    END { exit found ? 0 : 1 }
  '
}

# Return 0 when the GnuPG home has no files yet.
gnupg_home_is_empty() {
  local home=$1
  local entry=""
  if [ ! -d "$home" ]; then
    return 0
  fi
  entry=$(find "$home" -mindepth 1 -maxdepth 1 | head -n 1 || true)
  [ -z "$entry" ]
}

abs_path() {
  local path=$1
  local dir
  local base
  if [ -d "$path" ]; then
    CDPATH= cd -- "$path" && pwd
    return 0
  fi
  dir=$(dirname -- "$path")
  base=$(basename -- "$path")
  mkdir -p -- "$dir"
  dir=$(CDPATH= cd -- "$dir" && pwd)
  printf '%s/%s\n' "$dir" "$base"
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
    --name)
      need_value "$1" "${2:-}"
      NAME=$2
      shift 2
      ;;
    --name=*)
      NAME=${1#*=}
      shift
      ;;
    --email)
      need_value "$1" "${2:-}"
      EMAIL=$2
      shift 2
      ;;
    --email=*)
      EMAIL=${1#*=}
      shift
      ;;
    --export-pub)
      need_value "$1" "${2:-}"
      EXPORT_PUB=$2
      shift 2
      ;;
    --export-pub=*)
      EXPORT_PUB=${1#*=}
      shift
      ;;
    --publish)
      PUBLISH=1
      shift
      ;;
    --rotate)
      ROTATE=1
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
command -v base64 >/dev/null 2>&1 || die "base64 was not found."

umask 077
TMP_PRIV=$(mktemp -d)
chmod 700 "$TMP_PRIV"
PASS_FILE="$TMP_PRIV/passphrase"
trap cleanup EXIT

AWS_ARGS=(--region "$REGION")
if [ -n "$PROFILE" ]; then
  AWS_ARGS+=(--profile "$PROFILE")
fi

secret_exists=0
if [ -n "$LOCAL_TEST_DIR" ]; then
  mkdir -p -- "$LOCAL_TEST_DIR"
  LOCAL_TEST_DIR=$(CDPATH= cd -- "$LOCAL_TEST_DIR" && pwd)
  mkdir -p -- "$LOCAL_TEST_DIR/gnupg"
  chmod 700 "$LOCAL_TEST_DIR/gnupg"
  export GNUPGHOME="$LOCAL_TEST_DIR/gnupg"
else
  command -v aws >/dev/null 2>&1 || die "aws was not found. Install the AWS CLI, then run this script again."
  # Use the user GnuPG home. Do not set GNUPGHOME.
fi

# Refuse a second key with the same email.
# In local test mode with an empty GnuPG home, skip this check.
skip_email_check=0
if [ -n "$LOCAL_TEST_DIR" ] && gnupg_home_is_empty "$GNUPGHOME"; then
  skip_email_check=1
fi
if [ "$skip_email_check" -eq 0 ] && secret_key_email_exists "$EMAIL"; then
  die "A secret key with email $EMAIL already exists. Stop and use that key, or choose another email."
fi

if [ -z "$LOCAL_TEST_DIR" ]; then
  aws_err="$TMP_PRIV/aws-describe.err"
  set +e
  aws secretsmanager describe-secret "${AWS_ARGS[@]}" --secret-id "$SECRET_ID" >/dev/null 2>"$aws_err"
  describe_rc=$?
  set -e
  if [ "$describe_rc" -eq 0 ]; then
    secret_exists=1
  elif grep -q 'ResourceNotFoundException' "$aws_err"; then
    secret_exists=0
  else
    cat "$aws_err" >&2
    die "Could not check whether the AWS secret exists."
  fi
  if [ "$secret_exists" -eq 1 ] && [ "$ROTATE" -eq 0 ]; then
    die "The secret $SECRET_ID already exists. Pass --rotate to replace its value."
  fi
fi

# Write the passphrase to a private file. The file has mode 600.
generate_passphrase > "$PASS_FILE"
chmod 600 "$PASS_FILE"
if [ ! -s "$PASS_FILE" ]; then
  die "Could not write the passphrase file."
fi

if [ -n "$LOCAL_TEST_DIR" ]; then
  # Keep a copy for the local test build. This file stays after exit.
  cp -- "$PASS_FILE" "$LOCAL_TEST_DIR/passphrase.txt"
  chmod 600 "$LOCAL_TEST_DIR/passphrase.txt"
elif [ "$secret_exists" -eq 0 ]; then
  aws secretsmanager create-secret "${AWS_ARGS[@]}" \
    --name "$SECRET_ID" \
    --secret-string "file://$PASS_FILE" >/dev/null
else
  aws secretsmanager put-secret-value "${AWS_ARGS[@]}" \
    --secret-id "$SECRET_ID" \
    --secret-string "file://$PASS_FILE" >/dev/null
fi

USER_ID="$NAME <$EMAIL>"
# RSA 4096 signing key. Expiry is never.
if ! gpg --batch --pinentry-mode loopback --passphrase-file "$PASS_FILE" \
  --quick-generate-key "$USER_ID" rsa4096 sign never >/dev/null 2>"$TMP_PRIV/gpg-generate.err"; then
  cat "$TMP_PRIV/gpg-generate.err" >&2
  die "Key generation failed."
fi

FPR=$(gpg --batch --list-secret-keys --with-colons "$EMAIL" | awk -F: '
  $1 == "sec" { want = 1; next }
  $1 == "fpr" && want { print $10; exit }
')
if [ -z "$FPR" ]; then
  die "The new key fingerprint was not found."
fi

EXPORT_DIR=$(dirname -- "$EXPORT_PUB")
mkdir -p -- "$EXPORT_DIR"
EXPORT_PUB=$(abs_path "$EXPORT_PUB")
gpg --batch --armor --export "$FPR" > "$EXPORT_PUB"
chmod 644 "$EXPORT_PUB"

if [ "$PUBLISH" -eq 1 ]; then
  if ! gpg --batch --keyserver keys.openpgp.org --send-keys "$FPR" >/dev/null 2>"$TMP_PRIV/gpg-send.err"; then
    cat "$TMP_PRIV/gpg-send.err" >&2
    die "Could not send the public key to keys.openpgp.org."
  fi
fi

echo "Fingerprint: $FPR"
echo "Export: $EXPORT_PUB"
if [ -z "$LOCAL_TEST_DIR" ]; then
  echo "Secret: $SECRET_ID"
fi
echo "Next: scripts/release-pgp-build.sh --key-id $FPR"
