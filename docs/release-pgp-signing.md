# PGP signing of the p2 update site

## Purpose

This document describes free PGP signing of the Eclipse p2 update site with Tycho.

Eclipse 2022-03 and later can check PGP signatures of p2 artifacts during install.

This signing is optional. It is opt-in. A default build does not use it.

## Step 1. Make the release key once

Make the key once. Keep it for later releases.

Run:

    gpg --full-generate-key

Choose RSA, or accept the default. Set a strong passphrase.

Then list the secret keys and read the key id:

    gpg --list-secret-keys --keyid-format=long

The private key stays in the owner's GnuPG home. It never goes into git.

## Step 2. Publish the public key

Send the public key to the keyserver:

    gpg --keyserver keys.openpgp.org --send-keys <KEY_ID>

Optionally export the public key to a file:

    gpg --armor --export <KEY_ID> > terraarch-signing-key.asc

You can put that public key on terraarch.net. Publishing to the site is a manual step for the owner.

## Step 3. Signed build

From the repo root, run:

    mvn -B verify -Pbuild,pgp-sign -Dgpg.keyname=<KEY_ID>

Use verify, not package, because the zip is rebuilt in the verify phase after signing.

Use `-Pbuild,pgp-sign`. Maven turns off profiles that are active by default when you give a profile on the command line. The `build` profile must stay on.

GPG asks for the passphrase through pinentry. Or `gpg-agent` supplies a cached passphrase.

The signed p2 repo is in `update-repo/target/repository`.

## Step 4. Check

Unpack `update-repo/target/repository/artifacts.jar`. Or run `xz -dc` on `artifacts.xml.xz` if that file is present.

Look for the properties `pgp.signatures` and `pgp.publicKeys`.

The build also rebuilds the zip `update-repo/target/update-repo-1.2.0.zip` in the verify phase, after signing.

## Verification by users

Eclipse 2022-03 and later reads the PGP signatures in the p2 metadata during install.

The signature proves that the artifacts come from the holder of the key. Users must trust the published public key.

## Default builds

A build without `-Ppgp-sign` does not run GPG. That build needs no key.

## Upload

This document does not upload anything. Uploading to S3 is a separate owner decision.
