#!/usr/bin/env bash
# release-pgp-restore.sh: restore the release PGP private key from AWS Secrets Manager onto a machine.
# Run from the repo root or from any other directory.
#
# This script never prints the passphrase.
# This script never prints the private key.
# This script never puts the passphrase on a command line.
set -euo pipefail

KEY_SECRET_ID="terraarch/release/pgp-private-key"
PASSPHRASE_SECRET_ID="terraarch/release/pgp-passphrase"
REGION="us-east-2"
PROFILE=""
GNUPG_HOME_OPT=""
VERIFY_SIGN=1

TMP_PRIV=""
KEY_FILE=""
PASS_FILE=""

ARMOR_HEADER="-----BEGIN PGP PRIVATE KEY BLOCK-----"

usage() {
  cat <<'EOF'
Usage: scripts/release-pgp-restore.sh [options]

Restore the release PGP private key from AWS Secrets Manager.
Import the key into a GnuPG home. Print the fingerprint and the next command.
This script never prints the passphrase or the private key.

Options:
  --key-secret-id ID         AWS secret name for the private key backup.
                             Default: terraarch/release/pgp-private-key
  --passphrase-secret-id ID  AWS secret name for the passphrase.
                             Default: terraarch/release/pgp-passphrase
  --region REGION            AWS region. Default: us-east-2
  --profile NAME             Optional AWS CLI profile.
  --gnupg-home DIR           GnuPG home directory.
                             Default: current GNUPGHOME, else $HOME/.gnupg
  --verify-sign              Sign a dummy message after import. On by default.
  --no-verify-sign           Skip the sign check.
  --help                     Show this help.

This script needs the aws CLI, gpg, and secretsmanager:GetSecretValue.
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

file_starts_with_armor() {
  local file=$1
  local prefix=""
  prefix=$(head -c "${#ARMOR_HEADER}" "$file" 2>/dev/null || true)
  [ "$prefix" = "$ARMOR_HEADER" ]
}

fetch_secret() {
  local secret_id=$1
  local dest=$2
  local err_file=$3
  local rc=0
  set +e
  aws secretsmanager get-secret-value "${AWS_ARGS[@]}" \
    --secret-id "$secret_id" \
    --query SecretString \
    --output text > "$dest" 2>"$err_file"
  rc=$?
  set -e
  chmod 600 "$dest"
  if [ "$rc" -ne 0 ]; then
    cat "$err_file" >&2
    die "Could not read the AWS secret $secret_id."
  fi
  if [ ! -s "$dest" ]; then
    die "The AWS secret $secret_id is empty."
  fi
}

while [ $# -gt 0 ]; do
  case "$1" in
    --key-secret-id)
      need_value "$1" "${2:-}"
      KEY_SECRET_ID=$2
      shift 2
      ;;
    --key-secret-id=*)
      KEY_SECRET_ID=${1#*=}
      shift
      ;;
    --passphrase-secret-id)
      need_value "$1" "${2:-}"
      PASSPHRASE_SECRET_ID=$2
      shift 2
      ;;
    --passphrase-secret-id=*)
      PASSPHRASE_SECRET_ID=${1#*=}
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
    --gnupg-home)
      need_value "$1" "${2:-}"
      GNUPG_HOME_OPT=$2
      shift 2
      ;;
    --gnupg-home=*)
      GNUPG_HOME_OPT=${1#*=}
      shift
      ;;
    --verify-sign)
      VERIFY_SIGN=1
      shift
      ;;
    --no-verify-sign)
      VERIFY_SIGN=0
      shift
      ;;
    --help|-h)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 1
      ;;
  esac
done

command -v aws >/dev/null 2>&1 || die "aws was not found. Install the AWS CLI, then run this script again."
command -v gpg >/dev/null 2>&1 || die "gpg was not found. Install GnuPG, then run this script again."
command -v base64 >/dev/null 2>&1 || die "base64 was not found."

umask 077
TMP_PRIV=$(mktemp -d)
chmod 700 "$TMP_PRIV"
KEY_FILE="$TMP_PRIV/private-key"
PASS_FILE="$TMP_PRIV/passphrase"
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

AWS_ARGS=(--region "$REGION")
if [ -n "$PROFILE" ]; then
  AWS_ARGS+=(--profile "$PROFILE")
fi

fetch_secret "$KEY_SECRET_ID" "$KEY_FILE" "$TMP_PRIV/aws-key.err"
fetch_secret "$PASSPHRASE_SECRET_ID" "$PASS_FILE" "$TMP_PRIV/aws-pass.err"

if ! file_starts_with_armor "$KEY_FILE"; then
  DECODED_KEY="$TMP_PRIV/private-key.decoded"
  if base64 -d -- "$KEY_FILE" > "$DECODED_KEY" 2>"$TMP_PRIV/base64.err"; then
    chmod 600 "$DECODED_KEY"
    if [ -s "$DECODED_KEY" ] && file_starts_with_armor "$DECODED_KEY"; then
      KEY_FILE=$DECODED_KEY
    else
      die "The key secret is not an armored PGP private key. It is also not base64 of an armored PGP private key."
    fi
  else
    die "The key secret is not an armored PGP private key. It is also not base64 of an armored PGP private key."
  fi
fi

if [ -n "$GNUPG_HOME_OPT" ]; then
  CHOSEN_GNUPGHOME=$GNUPG_HOME_OPT
elif [ -n "${GNUPGHOME:-}" ]; then
  CHOSEN_GNUPGHOME=$GNUPGHOME
else
  if [ -z "${HOME:-}" ]; then
    die "HOME is not set. Pass --gnupg-home DIR."
  fi
  CHOSEN_GNUPGHOME="$HOME/.gnupg"
fi

if [ -e "$CHOSEN_GNUPGHOME" ] && [ ! -d "$CHOSEN_GNUPGHOME" ]; then
  die "The GnuPG home path is not a directory: $CHOSEN_GNUPGHOME"
fi
if [ ! -d "$CHOSEN_GNUPGHOME" ]; then
  mkdir -p -- "$CHOSEN_GNUPGHOME"
  chmod 700 "$CHOSEN_GNUPGHOME"
fi
export GNUPGHOME="$CHOSEN_GNUPGHOME"

# Import of a key that is already present is fine.
if ! gpg --batch --yes --pinentry-mode loopback --passphrase-file "$PASS_FILE" \
  --import "$KEY_FILE" >"$TMP_PRIV/gpg-import.log" 2>&1; then
  die "Could not import the private key."
fi

FPR=$(gpg --batch --list-secret-keys --with-colons | awk -F: '
  $1 == "fpr" { print $10; exit }
')
if [ -z "$FPR" ]; then
  die "No secret key fingerprint was found after import."
fi

if [ "$VERIFY_SIGN" -eq 1 ]; then
  if ! printf '%s\n' 'terraarch restore sign check' | gpg --batch --yes --pinentry-mode loopback \
    --passphrase-file "$PASS_FILE" --local-user "$FPR" --clearsign >/dev/null 2>"$TMP_PRIV/gpg-clearsign.log"; then
    die "The sign check failed. The restored key could not sign a test message."
  fi
fi

echo "Restored fingerprint: $FPR"
echo "Next: scripts/release-pgp-build.sh --key-id $FPR"
if [ "$VERIFY_SIGN" -eq 1 ]; then
  echo "Sign check passed."
else
  echo "Sign check skipped."
fi
