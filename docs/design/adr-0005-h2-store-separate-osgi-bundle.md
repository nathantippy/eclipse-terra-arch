Status: DECIDED by Nathan on 2026-12-17 (card t10s5). The reason for rejected choice 3 was confirmed by Nathan on 2026-12-18.

# ADR 0005: H2 provider store is a separate OSGi bundle

## Context

The plugin imports H2. `Import-Package` names `org.h2` at `terra-arch/META-INF/MANIFEST.MF:32`. It names `org.h2.tools` at `MANIFEST.MF:33`.

`Bundle-ClassPath` is `.` and `lib/terraform-parser.jar`. The lines are `MANIFEST.MF:35` and `MANIFEST.MF:36`.

The feature lists plug-in id `com.h2database` at `terra-arch-feature/feature.xml:19`. The version is `2.5.252` at `feature.xml:22`. The download size in that record is `2631` at `feature.xml:20`.

The target platform adds Maven artifact `com.h2database:h2:2.5.252`. The group id is `terra-arch-platform/terra-arch-platform.target:147`. The artifact id is `terra-arch-platform.target:148`. The version is `terra-arch-platform.target:149`. The comment at `terra-arch-platform.target:141` says Orbit publishes `com.h2database` 2.3.232 only. The comment at `terra-arch-platform.target:143` says the jar already has an OSGi manifest.

The parent POM puts the same artifact on the Tycho target platform at `pom.xml:40` to `pom.xml:42`. The comment at `pom.xml:37` says the jar is an OSGi bundle and is not copied into `terraform-parser.jar`.

The test target requires plug-in `com.h2database` at `terra-arch-tests/pom.xml:56`. The version is `2.5.252` at `terra-arch-tests/pom.xml:57`.

`H2BundleTest.java:30` loads OSGi bundle `com.h2database`. `H2BundleTest.java:40` loads class `org.h2.Driver` from the editor bundle. `H2BundleTest.java:95` to `H2BundleTest.java:100` counts zip entries whose names contain `org/h2/` and expects 0.

`terra-arch/lib/terraform-parser.jar` is 1,075,879 bytes. A jar listing on 2026-12-17 shows 0 paths that contain `org/h2/`. `docs/v2v/PROGRESS.md:426` records the same size and the same count of 0.

The update site category names feature `net.TerraArch` at `update-repo/category.xml:3`. That feature includes plug-in `com.h2database`. `update-repo/pom.xml:61` says the update site holds the TerraArch feature and plugin.

This worktree has no file named `com.h2database_2.5.252.jar`. The feature id and the feature version are the two parts of that name.

The provider quick fix reads local lock files. `LockFileVersions` is the class at `terra-arch/src/main/java/net/terraarch/quickfix/LockFileVersions.java:11`. The file comment at `LockFileVersions.java:2` says it reads provider versions from a `.terraform.lock.hcl` file. `QuickFixerProviderVersion.java:200` opens `.terraform.lock.hcl`. `QuickFixerProviderVersion.java:136` calls `LockFileVersions.select`. `QuickFixLockFileTest.java:64` writes `.terraform.lock.hcl` in the test project.

`ProviderStoreFile` is the class at `terra-arch/src/main/java/net/terraarch/ProviderStoreFile.java:15`. `ProviderStoreFile.java:38` loads `org.h2.Driver`. `TerraArchActivator.java:99` calls `ProviderStoreFile.prepare`. `H2BundleTest.java:61` loads that class.

`LookupProviders.class` is in `terraform-parser.jar`. The class file line table puts `loadProviders` at `LookupProviders.java:83`. `versionsHTTPsFetch` sets the request method to GET at `LookupProviders.java:41`. The URL recipe at `LookupProviders.java:35` is `https://dev.terraarch.net/license?provider=` plus a provider and a key. The method argument name is `licenseKey`. `ProviderConstraintImpl.java:56` calls `LookupProviders.loadProviders`. A search of `*.java` under `terra-arch/src` finds no `loadProviders`.

## Decision

Nathan chose Option B on 2026-12-17 (decision card t10s5). H2 stays a separate OSGi bundle. The plugin uses `Import-Package`. The target platform and the update site supply bundle `com.h2database` 2.5.252.

The version source is local `.terraform.lock.hcl` files.

## Rejected choices

Proposal: embed (shade) H2 inside `terraform-parser.jar`. Reason, in Nathan's own words on 2026-12-17: "These two should be independent ... it should be a separate thing so that we can deal with both of these independently. That makes a whole lot more sense for maximum reusability."

Proposal: put `lib/h2-2.5.252.jar` on `Bundle-ClassPath` (Option A). Reason, from Nathan's choice of Option B on card t10s5 over Option A: it ties H2 upgrades to plugin rebuilds and adds a 2.69 MB binary to git, while Option B lets H2 upgrade independently.

Proposal: wire `LookupProviders.loadProviders` (HTTP GET to `dev.terraarch.net`) as the version source. Nathan chose `.terraform.lock.hcl` instead on card t10s5. Reason: no new network trust boundary and no license key. Nathan confirmed this reason on 2026-12-18.

## Consequences

The parser jar and the H2 bundle can change on separate schedules. The plugin classpath does not list an H2 jar. The feature on the update site includes plug-in `com.h2database` 2.5.252. The quick fix reads versions from `.terraform.lock.hcl`. `ProviderStoreFile` still opens the local H2 file `providers.mv.db`.

## Date

2026-12-17 (decided by Nathan on 2026-12-17, card t10s5).
