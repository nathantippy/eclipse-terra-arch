# Rollback of the p2 update site

Status: DRAFT. Nathan must approve this procedure before use.

## Purpose

Return the p2 update site to the previous published version.
The sites are `https://terraarch.net/update` and `https://terraarch.net/update-lts`.
The bucket is `terraarch.net`. See ADR 0004 and `tools/deploy-update-site.sh`.

## Open point

This repo does not record a copy of the published site.
The operator keeps a copy of the current published site before each deploy.

## Note

`tools/deploy-update-site.sh` syncs with `--delete-stale` only when asked.

## Steps

1. Wait until Nathan approves this procedure.
2. Wait until Nathan approves each write command.
3. Before each deploy, copy the current published site to a kept folder.
4. Keep that copy until the next deploy is verified.
5. Record that this repo stores no copy of the published site.
6. After approval, restore the kept copy to both p2 sites.
7. Remove files that are absent from the kept copy.
8. Fetch `content.jar` and `artifacts.jar` from each site.
9. Compare the SHA-256 of those files with the kept copy.
10. Compare the SHA-256 of every feature jar with the kept copy.
11. Compare the SHA-256 of every plugin jar with the kept copy.
12. Stop if any hash differs or a file is missing.
13. Report the verify result to Nathan.
