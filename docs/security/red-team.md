# Red team record

Date: 2026-12-18.
Decision-maker: Nathan Tippy.
Nathan Tippy reviewed all 4 attack scenarios and chose each control on 2026-12-18.

## Scenario 1. Crafted workspace files

Attack: a crafted workspace `.tf`, `.terraform.lock.hcl`, or backend config.
Controls chosen by Nathan Tippy on 2026-12-18:
- B2. The plugin runs `providers schema -json` only in a private probe folder. A timeout calls `destroyForcibly`.
- B3. `ParseBuffer` catches throwables. Content assist stops after 250 ms.
- B7. The lock-file path is a read-only text parse.

## Scenario 2. Crafted git module source

Attack: a crafted git module source URL or a malicious repo.
Controls chosen by Nathan Tippy on 2026-12-18:
- B6. `GitUtil.clone` keeps submodules off. The checkout folder is the saved `checkout-folder` or a temp folder `terraarch_working`.
- jgit was upgraded to 6.10.1. CVE-2023-4759 is closed.
- The plugin loads jgit from the Eclipse OSGi bundle.

## Scenario 3. Tampered H2 file or unsafe browser URL

Attack: a tampered local H2 `providers.mv.db`, or an unsafe browser URL.
Controls chosen by Nathan Tippy on 2026-12-18:
- B8. The plugin opens only a local embedded `jdbc:h2:` file URL. H2 is a separate OSGi bundle. A tampered file fails closed. See `StorageTamperIntegrityTest`.
- B5. `BrowserUtils.launchURL` and `BrowserUrlGuard` allow only an `https://` URL with a host.

## Scenario 4. Expired Comodo signing cert

Finding: F1, LOW. The Comodo signing certificate is expired.
Decision by Nathan Tippy on 2026-12-18: accepted as LOW.
Until cert renewal on a future release, install integrity relies on HTTPS from `https://terraarch.net/update` and CloudFront, plus the jarsigner check (B4).
