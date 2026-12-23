Status: decided by Nathan Tippy on 2026-12-23.

# Rollback

This file lists state that exists today, and what the code does when a user goes back one plugin version.
It does not claim that MCP state exists.

Nathan Tippy chose the downgrade rule on 2026-12-23.
On downgrade, keep the provider database, preferences, schema cache, and checkout folder.

The lines under "State that exists today" and "What the code says about going back one version" are code facts.
The keep rule above is Nathan Tippy's choice.
Nathan Tippy did not review the other lines in this file.

## Rollback

### State that exists today

1. H2 file `providers.mv.db` in the plugin state location.
   `TerraArchActivator.java:95` to `:96` builds that path from `getStateLocation()`.
   `ProviderStoreFile.prepare` opens it when the file is missing or empty (`ProviderStoreFile.java:53` to `:55`).
   `StorageCache` opens `jdbc:h2:` with `MODE=LEGACY` (`StorageCache.java:195`).
   A search of those two classes finds no H2 file-format version check.
   `ProviderStoreFile.java:64` to `:78` uses `CREATE TABLE IF NOT EXISTS`.
   The H2 schema resource `accumulator/src/main/resources/init/providers-schema.sql` in terraform-accumulator, loaded at `StorageCache.java:216`, also uses `CREATE TABLE IF NOT EXISTS`.
   `StorageCache.java:180` skips schema init when the file exists and has bytes.

2. Eclipse preferences in InstanceScope node `net.TerraArch.editor`.
   `TerraArchActivator.java:61` sets `PLUGIN_ID` to `net.TerraArch.editor`.
   Keys in `TerraPreferences.java:55` to `:60`: `SignedLicense_1`, `SignedCopyright_0`, `LicenseKey`, `TextColors`, `AssistCliPath`.
   Defaults found in code: `TextColors` default `0` (`TerraArchActivator.java:346`). `AssistCliPath` default `""` (`TerraArchPreferencesPages.java:164`).
   `checkout-folder` is stored in the same node (`TerraArchActivator.java:263` and `:273`). Default is `""`.

3. Schema-cache folder.
   `AssistService.java:34` uses `schema-cache` under the plugin state location.

4. Checkout temp folder.
   `TerraArchActivator.java:285` creates a temp directory named with prefix `terraarch_working` when no stored folder exists.
   The chosen path is written to preference `checkout-folder` (`TerraArchActivator.java:290`).

5. Update site and installed feature version `1.2.0`.
   `terra-arch-feature/feature.xml:5` is version `1.2.0`.
   `feature.xml:9` is `https://terraarch.net/update`.
   `MANIFEST.MF:5` is `Bundle-Version: 1.2.0`.

### State that does not exist today

The planned CLI store `~/.terraarch/mcp/providers.mv.db` does not exist in code.
A search for `mcp` in `*.java` and `*.xml` finds 0 files.
This file does not claim that MCP state exists.

### What the code says about going back one version

The plugin Java does not install or uninstall a p2 unit.
`TerraArchActivator.java:31` has a commented p2 import.
A search for `downgrade` in plugin Java, XML, and scripts finds no match.
p2 downgrade behavior is not verified in this repo.

If an older plugin opens the same `providers.mv.db` file:

- Current code does not check an H2 file-format version.
- Current code leaves a non-empty file in place (`ProviderStoreFile.java:53`).
- Whether an older H2 jar can open a file written by H2 2.5.252 is not verified.

If an older plugin reads the same preference node:

- Unknown keys can stay in the InstanceScope store. Eclipse preference store behavior across versions is not verified in this repo.
- `TextColors` default `0` still applies when the key is absent.

If an older plugin uses the same state location:

- The `schema-cache` folder can stay on disk. `TerraArchActivator.stop` (`TerraArchActivator.java:237` to `:242`) sets fields to null and deletes no file.
- The checkout temp folder can stay on disk. `TerraArchActivator.stop` deletes no file.

Installed feature version stays at the version the user last installed, unless Eclipse p2 changes it.
This repo does not document a p2 downgrade command.

### Downgrade rule

Nathan Tippy chose this rule on 2026-12-23.
On downgrade, keep the provider database, preferences, schema cache, and checkout folder.
Current code already leaves those four items in place.
This rule matches that code fact.
This file does not add a delete step or a migrate step.
