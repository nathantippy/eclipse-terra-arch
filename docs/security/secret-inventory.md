# Secret inventory

Date: 2026-12-18.
This record lists storage places only. It holds zero secret values.
This work did not read a keystore, a `.p12` file, `local-build.sh`, `keystore-ta-build.sh`, `.tfstate`, or any secret file.

## The 4 local and CI credentials

1. Code-signing keystore and certificate.
   Place: local build machine or CI environment. Never in git.
   The Maven jarsigner plugin reads the path and passwords from environment names `KEYSTORE_FILE`, `KEYSTORE_ALIASNAME`, `KEYSTORE_STOREPASS`, and `KEYSTORE_KEYPASS` (`pom.xml`).
   Those names are not secret values.

2. AWS S3 release credentials for terraarch.net.
   Place: local AWS profile or CI environment.
   Use: only `update-repo/pom.xml` profile `image-updates`, which uploads bucket `terraarch.net` at path `update`.
   This record does not open an AWS credential file.

3. GitHub push authentication.
   Place: local `gh`, ssh, or git credential helper on the build host.
   The git remote of this repo is `git@github.com:nathantippy/eclipse-terra-arch.git`.
   This record does not print a token or a private key.

4. Optional NVD API key.
   Status: not currently configured.
   Place: a local environment value only if someone later enables `-Pdependency-check` with a key.
   The 2026-12-17 scan ran with no NVD API key.

The optional release PGP private key stays in the owner's GnuPG home. It is never in git. See `docs/release-pgp-signing.md`.

The release PGP passphrase is stored in AWS Secrets Manager as `terraarch/release/pgp-passphrase` in `us-east-2`.
`scripts/release-pgp-setup.sh` creates that secret.
`scripts/release-pgp-build.sh` reads that secret.
The passphrase is never in git. The scripts never print it.
The setup script uses `secretsmanager:DescribeSecret`, `secretsmanager:CreateSecret`, and `secretsmanager:PutSecretValue`.
The build script uses `secretsmanager:GetSecretValue`.
The three IAM actions for the secret value are `secretsmanager:CreateSecret`, `secretsmanager:PutSecretValue`, and `secretsmanager:GetSecretValue`.

The backup of the release PGP private key is stored in AWS Secrets Manager as `terraarch/release/pgp-private-key` in `us-east-2`.
`scripts/release-pgp-restore.sh` reads that secret and the passphrase secret.
The private key backup is stored encrypted with its passphrase. It is never in git.


## Shipped artifacts

The shipped Eclipse plugin and `terraform-parser.jar` hold zero secrets.
`unzip -l terra-arch/lib/terraform-parser.jar` on 2026-12-18 listed no keystore, no `.p12`, no `.pem`, and no credential file.
One class name contains the word Secret: `com/javanut/pronghorn/pipe/util/build/SecretByteSplitter.class`. That is a parser helper name. It is not a stored credential.
H2 is a separate OSGi bundle `com.h2database`. It is not shaded into `terraform-parser.jar`.
