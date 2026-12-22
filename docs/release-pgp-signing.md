# PGP signing of the p2 update site

## Purpose

This document describes free PGP signing of the Eclipse p2 update site with Tycho.

Eclipse 2022-03 and later can check PGP signatures of p2 artifacts during install.

This signing is optional. It is opt-in. A default build does not use it.

## Scripts

Use the scripts for a normal release. Keep the manual steps as an alternative.

The scripts never print the passphrase. They never put the passphrase on a command line. They never upload to S3.

### scripts/release-pgp-setup.sh

Run this script once to make the release key.

    scripts/release-pgp-setup.sh

The script finds the repo root from its own path. You can start it from the repo root or from another directory.

It makes a 24 character passphrase from `/dev/urandom`. The passphrase uses only `A-Z`, `a-z`, and `0-9`.

It makes an RSA 4096 signing key with no expiry. The default user id is `TerraArch Release Signing <release@terraarch.net>`.

It writes the armored public key to `<repo root>/target/terraarch-signing-key.asc`.

It prints the fingerprint, the export path, the secret name, and the next command:

    scripts/release-pgp-build.sh --key-id <FINGERPRINT>

Flags:

- `--secret-id ID` sets the AWS secret name. Env `SECRET_ID`. Default: `terraarch/release/pgp-passphrase`.
- `--region REGION` sets the AWS region. Env `AWS_REGION`. Default: `us-east-2`.
- `--profile NAME` sets an optional AWS CLI profile.
- `--name NAME` sets the key user name. Default: `TerraArch Release Signing`.
- `--email EMAIL` sets the key user email. Default: `release@terraarch.net`.
- `--export-pub PATH` sets the public key file path.
- `--publish` sends the public key to `keys.openpgp.org`. This flag is off by default.
- `--rotate` allows the script to replace an existing AWS secret.
- `--local-test-dir DIR` turns on local test mode.
- `--help` shows the help text.

If a secret key with the same email already exists, the script stops.

If the AWS secret already exists and you omit `--rotate`, the script stops.

### scripts/release-pgp-build.sh

Run this script for a signed build.

    scripts/release-pgp-build.sh --key-id <FINGERPRINT>

The script reads the passphrase into a private temp file. It sets `MAVEN_GPG_PASSPHRASE` only for the Maven child process. It does not change `~/.gnupg` or `gpg-agent.conf`. It does not reload or kill `gpg-agent`.

From the repo root it runs:

    mvn -B verify -Pbuild,pgp-sign -Dgpg.keyname=<KEY_ID>

Then it checks `artifacts.jar`, `artifacts.xml.xz` or `artifacts.xml`, and each `update-repo/target/update-repo-*.zip`. Each file must contain `pgp.signatures` and `pgp.publicKeys`. The script prints the counts.

This script does not upload to S3.

Flags:

- `--secret-id ID` sets the AWS secret name. Env `SECRET_ID`. Default: `terraarch/release/pgp-passphrase`.
- `--region REGION` sets the AWS region. Env `AWS_REGION`. Default: `us-east-2`.
- `--profile NAME` sets an optional AWS CLI profile.
- `--key-id ID` sets the signing key. If you omit it, the script uses the key when the GnuPG home has exactly one secret primary key. Otherwise the script stops and asks for `--key-id`.
- `--local-test-dir DIR` turns on local test mode.
- `--help` shows the help text.

### scripts/release-pgp-restore.sh

Run this script to set up a new machine. It restores the release PGP private key from AWS Secrets Manager.

    scripts/release-pgp-restore.sh

The script reads two secrets in `us-east-2`:

- `terraarch/release/pgp-private-key` holds the private key backup.
- `terraarch/release/pgp-passphrase` holds the passphrase.

The backup secret sits next to the passphrase secret. The private key backup is stored encrypted with its passphrase.

The script writes each secret to a private temp file. It never prints the passphrase. It never prints the private key.

The key secret may hold an armored private key. It may also hold base64 of that armored key. The script accepts both forms.

The script creates the GnuPG home with mode 700 if that directory is missing. The default GnuPG home is the current `GNUPGHOME` value. If `GNUPGHOME` is unset, the default is `$HOME/.gnupg`.

If a secret key with the same fingerprint already exists, the script still imports the key. Import of an existing key is fine.

The script then imports the key and reads the first secret key fingerprint.

By default it signs a dummy message with that key. Pass `--no-verify-sign` to skip that check.

It prints only these lines:

    Restored fingerprint: <FPR>
    Next: scripts/release-pgp-build.sh --key-id <FPR>

It also prints one line that the sign check passed or was skipped.

Then run:

    scripts/release-pgp-build.sh --key-id <FPR>

Flags:

- `--key-secret-id ID` sets the AWS secret name for the private key backup. Default: `terraarch/release/pgp-private-key`.
- `--passphrase-secret-id ID` sets the AWS secret name for the passphrase. Default: `terraarch/release/pgp-passphrase`.
- `--region REGION` sets the AWS region. Default: `us-east-2`.
- `--profile NAME` sets an optional AWS CLI profile.
- `--gnupg-home DIR` sets the GnuPG home. Default: current `GNUPGHOME`, else `$HOME/.gnupg`.
- `--verify-sign` turns the sign check on. This is the default.
- `--no-verify-sign` skips the sign check.
- `--help` shows the help text.

The restore script needs this IAM action:

- `secretsmanager:GetSecretValue` on `arn:aws:secretsmanager:us-east-2:478534051034:secret:terraarch/release/*`

### Local test mode

Local test mode keeps the key and the passphrase in a test directory. The scripts do not call AWS.

    scripts/release-pgp-setup.sh --local-test-dir /tmp/terraarch-pgp-test
    scripts/release-pgp-build.sh --local-test-dir /tmp/terraarch-pgp-test --key-id <FINGERPRINT>

Setup uses `DIR/gnupg` as the GnuPG home. It writes the passphrase to `DIR/passphrase.txt` with mode 600.

Build reads `DIR/passphrase.txt`. It uses `DIR/gnupg` as the GnuPG home. It passes `-Dgpg.homedir=DIR/gnupg` so Tycho uses the test keyring.

### AWS secret and IAM

The default passphrase secret name is `terraarch/release/pgp-passphrase`. The default region is `us-east-2`.

The private key backup is in AWS Secrets Manager as `terraarch/release/pgp-private-key` in `us-east-2`. That secret sits next to `terraarch/release/pgp-passphrase`.

The setup script needs these IAM actions:

- `secretsmanager:DescribeSecret` to check whether the secret exists
- `secretsmanager:CreateSecret` to create the secret
- `secretsmanager:PutSecretValue` to replace the secret when you pass `--rotate`

The build script needs this IAM action:

- `secretsmanager:GetSecretValue`

The restore script needs this IAM action:

- `secretsmanager:GetSecretValue` on `arn:aws:secretsmanager:us-east-2:478534051034:secret:terraarch/release/*`

The three write and read actions for the secret value are `secretsmanager:CreateSecret`, `secretsmanager:PutSecretValue`, and `secretsmanager:GetSecretValue`.

## Manual steps

Use these steps when you do not run the scripts.

## Step 1. Make the release key once

Make the key once. Keep it for later releases.

The preferred path is `scripts/release-pgp-setup.sh`. See Scripts.

To make the key by hand, run:

    gpg --full-generate-key

Choose RSA, or accept the default. Set a strong passphrase.

Then list the secret keys and read the key id:

    gpg --list-secret-keys --keyid-format=long

The private key stays in the owner's GnuPG home. It never goes into git.

## Step 2. Publish the public key

The setup script writes the public key file. Pass `--publish` to send that key to the keyserver.

To publish by hand, send the public key to the keyserver:

    gpg --keyserver keys.openpgp.org --send-keys <KEY_ID>

Optionally export the public key to a file:

    gpg --armor --export <KEY_ID> > terraarch-signing-key.asc

You can put that public key on terraarch.net. Publishing to the site is a manual step for the owner.

## Step 3. Signed build

The preferred path is `scripts/release-pgp-build.sh`. See Scripts.

To build by hand from the repo root, run:

    mvn -B verify -Pbuild,pgp-sign -Dgpg.keyname=<KEY_ID>

Use verify, because the zip is rebuilt in the verify phase after signing.

Use `-Pbuild,pgp-sign`. Maven turns off profiles that are active by default when you give a profile on the command line. The `build` profile must stay on.

GPG asks for the passphrase through pinentry. Or `gpg-agent` supplies a cached passphrase. For a batch build, tycho-gpg-plugin 4.0.13 can read the passphrase from the environment variable `MAVEN_GPG_PASSPHRASE`. Never pass the passphrase on the command line.

The signed p2 repo is in `update-repo/target/repository`.

## Step 4. Check

The build script prints the counts of `pgp.signatures` and `pgp.publicKeys`.

To check by hand, unpack `update-repo/target/repository/artifacts.jar`. Or run `xz -dc` on `artifacts.xml.xz` if that file is present.

Look for the properties `pgp.signatures` and `pgp.publicKeys`.

The build also rebuilds the zip `update-repo/target/update-repo-1.2.0.zip` in the verify phase, after signing.

## Verification by users

Eclipse 2022-03 and later reads the PGP signatures in the p2 metadata during install.

The signature proves that the artifacts come from the holder of the key. Users must trust the published public key.

## Default builds

A build without `-Ppgp-sign` does not run GPG. That build needs no key.

## Upload

This document does not upload anything. The scripts do not upload anything. Uploading to S3 is a separate owner decision.
