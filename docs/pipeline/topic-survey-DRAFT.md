# Topic survey for DeliveryPipeline

Status: DRAFT. This survey quotes repo files. It does not decide a human topic.

Each section names one big-picture topic from the V2V skill, section 4.1.
A quote uses `path:line`. If no file answers the topic, the section says so.

## (a) The goal of a deploy

`docs/design/adr-0004-deploy-target-eclipse-update-site.md:27`:
"Ship the editor as an Eclipse p2 site in bucket `terraarch.net`, and as the standalone product built by `build-product`."

`tools/deploy-update-site.sh:2`:
"Deploy the built p2 repository to the update sites, then verify them."

`docs/design/adr-0004-deploy-target-eclipse-update-site.md:7`:
"The feature update URL is `https://terraarch.net/update`."

## (b) The environments

`tools/deploy-update-site.sh:25`:
`SITES="update update-lts"`

`tools/deploy-update-site.sh:15`:
"update-lts mirrors update: both get the same repository."

`docs/design/adr-0004-deploy-target-eclipse-update-site.md:11`:
"It uploads to `update` and to `update-lts`."

`update-repo/pom.xml:96`:
`<outputBasePath>new-build</outputBasePath>`

`update-repo/pom.xml:125`:
`<outputBasePath>update</outputBasePath>`

`update-repo/pom.xml:156`:
`<outputBasePath>update-lts</outputBasePath>`

`upload-image/pom.xml:106`:
`<outputBasePath>new-build-image</outputBasePath>`

`upload-image/pom.xml:158`:
`<outputBasePath>update-image</outputBasePath>`

`upload-image/pom.xml:209`:
`<outputBasePath>update-image-lts</outputBasePath>`

No file names these paths as deploy environments. The files name the S3 paths above.

## (c) Who may deploy to each

`docs/security/threat-model.md:176`:
"Builders are Nathan Tippy and KMF. They build, sign, and upload the plugin."

`docs/release-pgp-signing.md:235`:
"Uploading to S3 is a separate owner decision."

`docs/v2v/HANDOFF.md:76`:
"No push, tag, S3 upload, Marketplace edit, or any other publish without Nathan's yes."

No file names who may deploy to each named site.

## (d) The access roles

No file answers this topic.

Related lines that name credentials or IAM actions, and do not name access roles:

`docs/security/secret-inventory.md:14`:
"AWS S3 release credentials for terraarch.net."

`docs/security/secret-inventory.md:15`:
"Place: local AWS profile or CI environment."

`tools/deploy-update-site.sh:17`:
"Needs: the aws CLI with credentials from the normal environment, curl, sha256sum."

`docs/release-pgp-signing.md:145-149` names IAM actions for the PGP passphrase secret. Those lines do not name a deploy role.

## (e) What a rollback must do

No file answers this topic.

`docs/v2v/measure-2026-12-17.md:256`:
"RF = 0. No rollback file with numbered steps. A search of markdown finds the word only in the skill."

That line records a missing rollback file. It does not say what a rollback must do.

## (f) How a failure is reported

No file answers this topic for a deploy failure.

Related lines that report a local verify result, and do not name a person or a channel:

`tools/deploy-update-site.sh:82`:
`[ "$FAIL" = 0 ] && echo "Verify: PASS" || echo "Verify: FAIL"`

`.github/workflows/maven.yml:46-48` keeps the dependency-graph step from failing the job. That file has no deploy step and no failure-report step.
