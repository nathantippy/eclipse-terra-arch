# Deploy script check

Date: 2026-12-23.
This check reads files. It does not run `tools/deploy-update-site.sh`.
It does not call AWS. It does not contact terraarch.net.

## 1. Does the script deploy both update and update-lts from the same local build?

Yes, when the operator passes `--execute`.

`tools/deploy-update-site.sh:22`:
`REPO="$ROOT/update-repo/target/repository"`

`tools/deploy-update-site.sh:25`:
`SITES="update update-lts"`

`tools/deploy-update-site.sh:44-47`:
the script loops over `$SITES` and, in execute mode, runs `aws s3 sync "$REPO/" "s3://$BUCKET/$s/"`.

`tools/deploy-update-site.sh:15`:
"update-lts mirrors update: both get the same repository."

`tools/deploy-update-site.sh:4`:
"DEFAULT IS A DRY RUN. Nothing is uploaded or removed unless --execute is given."

`tools/deploy-update-site.sh:53`:
`[ "$MODE" = execute ] || { echo "Dry run done. Nothing was changed."; exit 0; }`

`tools/deploy-update-site.sh:43`:
`if [ "$MODE" != verify ]; then`
`--verify-only` skips the sync loop.

Gap: a dry run and `--verify-only` do not deploy.

## 2. Does the script print "Verify: FAIL" on a failed verify?

Yes, when verify runs.

`tools/deploy-update-site.sh:57`:
`FAIL=0`

`tools/deploy-update-site.sh:65`:
a hash mismatch sets `FAIL=1`.

`tools/deploy-update-site.sh:67`:
a missing metadata file sets `FAIL=1`.

`tools/deploy-update-site.sh:74`:
a jar hash mismatch sets `FAIL=1`.

`tools/deploy-update-site.sh:76`:
a missing jar sets `FAIL=1`.

`tools/deploy-update-site.sh:82`:
`[ "$FAIL" = 0 ] && echo "Verify: PASS" || echo "Verify: FAIL"`

Gap: a dry run exits at line 53 and does not print `Verify: FAIL`.

## 3. Does the script exit non-zero on a failed verify?

Yes, when verify runs.

`tools/deploy-update-site.sh:83`:
`exit "$FAIL"`

When any check sets `FAIL=1`, the script exits 1.

Gap: a dry run exits 0 at line 53 and does not verify.

## 4. Does the script save a copy of the live site before a deploy?

No.

`tools/deploy-update-site.sh:47` syncs the local build to S3:
`aws s3 sync "$REPO/" "s3://$BUCKET/$s/" --region "$REGION" $DELETE`

`tools/deploy-update-site.sh:49` is a dry-run sync of the same direction:
`aws s3 sync "$REPO/" "s3://$BUCKET/$s/" --region "$REGION" --delete --dryrun`

The file has no command that copies the live site to a local folder.
A search of `*.sh` files finds `aws s3` only in `tools/deploy-update-site.sh`.

Gap: the deploy script does not save a copy of the live site before a deploy.

## 5. Does docs/pipeline/rollback-p2.md require a saved copy?

Yes.

`docs/pipeline/rollback-p2.md:13-14`:
"This repo does not record a copy of the published site."
"The operator keeps a copy of the current published site before each deploy."

`docs/pipeline/rollback-p2.md:24`:
"3. Before each deploy, copy the current published site to a kept folder."

`docs/pipeline/rollback-p2.md:25`:
"4. Keep that copy until the next deploy is verified."

`docs/pipeline/rollback-p2.md:27-32`:
steps 6 to 11 restore the kept copy and compare SHA-256 values with that copy.

## 6. Does any script make that saved copy of the live site?

No.

`tools/deploy-update-site.sh` does not copy the live site. See section 4.

`scripts/rehearse-rollback-local.sh:3-4`:
"This script never calls aws, never curls the network, and never signs."
"It refuses any argument that names s3:// or http."

`scripts/rehearse-rollback-local.sh:106-107` copies a local sample tree:
`copy_tree "$VER_A" "$SITE"`
`copy_tree "$VER_A" "$PREV"`

That copy is a local rehearsal copy. It is not a copy of the live site.

No other `*.sh` file in this repo runs `aws s3`.

Gap: no script in this repo saves a copy of the live published site.
The rollback procedure requires that copy. The operator must make it.

## Gaps

1. `tools/deploy-update-site.sh` does not save a copy of the live site before a deploy.
2. No script in this repo saves a copy of the live published site.
3. `docs/pipeline/rollback-p2.md` requires that saved copy. The deploy script does not create it.
4. A dry run of `tools/deploy-update-site.sh` does not verify and does not print `Verify: FAIL`.
