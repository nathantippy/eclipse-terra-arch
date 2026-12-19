# Terra Architect - threat model

Status: ACCEPTED, 2026-12-18. Approved by Nathan Tippy.
Scope: Terra Architect 1.2.0 (Eclipse plugin and standalone product) and the parser library terraform-parser.jar.

## Single tenant

Terra Architect is single-tenant. Reason: it is a desktop editor. It runs as the local user, in one Eclipse workspace.
It reads and writes only the local files of that user. It stores no data for another account or customer. It has no server.
Nathan Tippy accepted this single-tenant statement on 2026-12-18.

## Boundaries and controls

Nathan Tippy accepted the B1 to B6 controls on 2026-12-17. He accepted the B5 https guard, B7, and B8 on 2026-12-18.

| Id | Boundary | Data that crosses | ACCEPTED control | Test |
|----|----------|-------------------|------------------|------|
| B1 | Local files: the editor reads and writes `.tf`, `.tofu`, `.tfvars` and test files in the workspace. | File text in, edits out. | Accepted by Nathan Tippy on 2026-12-17. Rename stores the edit as a TextFileChange on the workspace file (`RenameRefactor.java:187`). The version quick fix calls `doc.replace` on the open editor document (`QuickFixerTerraformVersion.java:64`). | `B1LocalFileBoundaryTest` |
| B2 | Subprocess: the plugin runs `tofu providers schema`. | Provider schema JSON in. | Accepted by Nathan Tippy on 2026-12-17. The schema process starts with the arguments `providers`, `schema`, and `-json` (`TofuSchemaSource.java:302`). A helper thread calls `destroyForcibly` when the wait exceeds the timeout (`TofuSchemaSource.java:329`). The command runs in a private probe folder. | `SchemaProbeArgsTest.schemaCommandUsesProvidersSchemaJsonAndTheProbeFolder` (offline) and `SchemaTest.schemaNeverOpensTheBackendOfTheProject` (when tofu or terraform is installed) |
| B3 | Parser input: file text from the user or from third-party modules goes into the parser. | Any bytes. | Accepted by Nathan Tippy on 2026-12-17. Content assist waits at most 250 ms (`ContentAssistProcessor.java:50`) and then returns an empty list (`ContentAssistProcessor.java:72`). The parser catches throwables (`r[parse.no-throw]`). | `ParseFuzzTest` and `BoundedRunnerTest` |
| B4 | Install and update: Eclipse p2 gets the plugin from `https://terraarch.net/update` and the Eclipse Marketplace. | Signed plugin jars in. | Accepted by Nathan Tippy on 2026-12-17. The feature record sets the update URL to `https://terraarch.net/update` (`terra-arch-feature/feature.xml:9`). Profile `image-updates` runs `maven-jarsigner-plugin` (`pom.xml:170`) and uploads bucket `terraarch.net` at path `update` (`update-repo/pom.xml:124`, `update-repo/pom.xml:125`). | `B4UpdateSiteBoundaryTest` |
| B5 | Browser links: the preference page opens web links (terraarch.net, GitHub issues, GitHub sponsors). | URL out to the system browser. | Accepted by Nathan Tippy on 2026-12-17 for the three fixed URL strings. Accepted by Nathan Tippy on 2026-12-18 for the https guard. The preference page names `https://terraarch.net/update` (`TerraArchPreferencesPages.java:214`), `https://github.com/nathantippy/eclipse-terra-arch/issues` (`TerraArchPreferencesPages.java:226`), and `https://github.com/sponsors/kmf-lab` (`TerraArchPreferencesPages.java:240`). `BrowserUtils.launchURL` returns at once when `BrowserUrlGuard.isAllowedUrl` is false (`BrowserUtils.java:24`). | `B5BrowserUrlBoundaryTest` and `SecurityBoundaryWorkbenchTest` |
| B6 | Git fetch of module sources (network). | Module source URL out. Git files in. | Accepted by Nathan Tippy on 2026-12-17. An unindexed module starts the Eclipse job `Fetch module` and passes `getCheckoutFolder` (`DeepReview.java:135`, `DeepReview.java:140`). `getCheckoutFolder` returns the saved `checkout-folder` or a new temp directory `terraarch_working` (`TerraArchActivator.java:270`, `TerraArchActivator.java:285`). `GitUtil.clone` keeps submodules off (`GitUtil.java:76`). | `GitBoundaryTest` |
| B7 | Lock file: the plugin reads `.terraform.lock.hcl` as text. | Lock file text in. Provider versions out. | Accepted by Nathan Tippy on 2026-12-18. `LockFileVersions` parses lock-file text only. It does not write files and it does not run a command. `QuickFixerProviderVersion` reads the lock file at `QuickFixerProviderVersion.java:205`. | `B7LockFileBoundaryTest` |
| B8 | Local H2 store: `providers.mv.db` via `ProviderStoreFile` and `StorageCache`. | Provider version rows in a local file. | Accepted by Nathan Tippy on 2026-12-18. `ProviderStoreFile.buildJdbcUrl` builds only a local embedded `jdbc:h2:` file URL (`ProviderStoreFile.java:29`). H2 is the separate OSGi bundle `com.h2database`. A tampered file fails closed. | `B8ProviderStoreBoundaryTest` and `H2BundleTest.storageCacheStoresAndReadsAVersion` and `StorageTamperIntegrityTest` |


B6 call path, read from the code:

`IndexModuleFile` schedules its inner class `DeepThought` (`IndexModuleFile.java:101`, `:129`, `:157`). That job calls `DeepReview.deepReview` (`IndexModuleFile.java:49`). The separate class `net.terraarch.index.DeepThought` has the same call (`DeepThought.java:49`). Nothing in this repo constructs that class.

`DeepReview.deepReview` is at `DeepReview.java:46`. It calls `runPrimaryActions` (`DeepReview.java:55`). For a module block with a source, if the module is not indexed, it schedules an Eclipse Job named `Fetch module` (`DeepReview.java:135`). The job waits a random 0 to 7 seconds (`DeepReview.java:132`, `:144`). The job calls `indexModuleFromSource` (`DeepReview.java:139`) and passes `getCheckoutFolder()` (`DeepReview.java:140`).

`StructureDataModule.indexModuleFromSource` is at `StructureDataModule.java:85`. It calls `StructureDataModuleProposals.indexModuleFromSource` (`StructureDataModule.java:86`). `gitURL` accepts `git::` (`StructureDataModuleProposals.java:339`), `github.com/` (`:346`), and `https://github.com/` (`:349`). `?ref=` is split off at `:225`. The clone is `GitUtil.clone` at `:238`. The checkout is `git.checkout().setName(ref)` at `:243`. The comment on `:238` says the folder is outside the workspace. A saved `checkout-folder` is used as stored (`TerraArchActivator.java:273`). The code does not check that a saved path is outside the workspace. The default is a temp directory (`TerraArchActivator.java:285`).

`GitUtil.clone` is at `GitUtil.java:43`. It uses jgit `Git.cloneRepository` (`GitUtil.java:75`). It strips a leading `git::` before the clone (`GitUtil.java:71`). Submodules are off (`GitUtil.java:76`). If the target folder already has files, it opens that repo and pulls (`GitUtil.java:59`).

The B6 boundary test is `GitBoundaryTest`. It clones a local folder, keeps submodules empty, and leaves a sibling folder as it was.

## Dependency scan

Tool: OWASP dependency-check-maven, version 12.2.2. The report field `engineVersion` is 12.2.2.
Where it lives: an opt-in profile named `dependency-check` in `../terraform-accumulator/accumulator/pom.xml`.
Gate: DRAFT 3 recorded `failBuildOnCVSS` as 7. The build fails when any dependency has a CVSS score of 7.0 or more. This draft did not open that pom file.

Commit: `bfde438` on `terraform-accumulator`, pushed to origin `v2v-wave-1`. Nathan said yes to the jar upgrades on 2026-12-17.
The upgraded jars are h2 2.5.252, jackson-databind 2.18.12, netty-transport 4.1.142.Final, org.eclipse.jgit 6.10.1.202505221210-r, and plexus-utils 3.6.1.
Operator record of `mvn -B verify` at that commit: 923 tests, 0 failures. This draft did not run that command.

Scan command:

    cd accumulator; mvn -B -Pdependency-check verify -DskipTests

Run date and time: 2026-12-17 08:33 CT (America/Chicago). The report field `reportDate` is `2026-12-17T14:33:20.933166642Z`. The NVD API last-checked time in the report is `2026-12-17T08:31:41-06`.
Operator result: BUILD SUCCESS.
Report file, read on 2026-12-17: `/home/user/git/terraform-accumulator/accumulator/target/dependency-check-report.json`.

Count check with `jq` on that file. The file lists 37 dependencies. It lists 1 vulnerability. The severity is MEDIUM. The CVSS v3 base score is 5.3. The same row has a CVSS v4 base score of 6.8. The count of rows with a CVSS v3 score of 7.0 or more is 0. The v4 score is also under 7.0. DRAFT 3 recorded 58 rows at 7.0 or more.

| Dependency | CVE | Tool severity | CVSS v3 | CVSS v4 |
|------------|-----|---------------|---------|---------|
| org.eclipse.jgit 6.10.1.202505221210-r | CVE-2025-4949 | MEDIUM | 5.3 | 6.8 |

The report has no vulnerability row for h2 2.5.252, jackson-databind 2.18.12, netty-transport 4.1.142.Final, or plexus-utils 3.6.1.

### Earlier run, 2026-12-01 (DRAFT 3 record)

Command was the same scan command. The build finished at 23:54:48 CT and the report was dated 23:54:47. Total build time was 30:45 min. The run used no NVD API key. The NVD data update took 1,775,953 ms.
Result: BUILD FAILURE. The Maven log ended with "One or more dependencies were identified with vulnerabilities that have a CVSS score greater than or equal to '7.0'".

What that scan reported: 93 CVE rows across 5 jars. 58 of them score 7.0 or more: 10 Critical and 48 High. 35 score under 7.0.
Score used in the table below: the score the tool reports, which is the CVSS v4 base score when a v4 score exists, and the CVSS v3 base score when it does not.

| Dependency | CVSS >= 7.0 count | High / Critical CVE ids and CVSS scores |
|------------|-------------------|------------------------------------------|
| h2 1.3.168 | 3 | CVE-2021-42392 9.8 Critical; CVE-2022-23221 9.8 Critical; CVE-2022-45868 7.8 High |
| jackson-databind 2.10.5.1 | 6 | CVE-2026-54512 8.1 High; CVE-2026-54513 8.1 High; CVE-2020-36518 7.5 High; CVE-2021-46877 7.5 High; CVE-2022-42003 7.5 High; CVE-2022-42004 7.5 High |
| netty-transport 4.1.53.Final | 45 | CVE-2026-45674 10.0 Critical; CVE-2026-47691 10.0 Critical; CVE-2026-42581 9.8 Critical; CVE-2026-42579 9.1 Critical; CVE-2026-42584 9.1 Critical; CVE-2026-56820 9.1 Critical. Then 39 more score 7.0 or more |
| org.eclipse.jgit 5.9.0.202009080501-r | 1 | CVE-2023-4759 8.8 High |
| plexus-utils 2.0.6 | 3 | CVE-2017-1000487 9.8 Critical; CVE-2025-67030 8.8 High; CVE-2022-4244 7.5 High |

The netty list is cut at 6 by score, as this document's rule asks. Where scores tie, the lower CVE id is listed first. That cut leaves out 39 entries. One of them is still Critical: CVE-2026-75595 at 9.1, a mutual TLS bypass through SNI. The other 38 are High at 8.7 or less.

Source of the earlier run: the Maven log `/home/user/v2v-logs/depcheck4.log` (gate lines) and the CSV report `/home/user/v2v-logs/depcheck4-report/dependency-check-report.csv`. The two agree: the same 58 CVE ids score 7.0 or more in both, with the same scores.

## Scan scope

Nathan Tippy confirmed this section on 2026-12-18.

The dependency scan runs over the whole accumulator build. The 2026-12-17 scan reports 0 CVSS scores of 7.0 or more. The accumulator backend is not deployed. None of the 5 scanned jars is shaded into `terraform-parser.jar`. H2 is the separate OSGi bundle `com.h2database`. jgit comes from the Eclipse OSGi runtime.

| Jar | Ships in the plugin? | Why |
|-----|----------------------|-----|
| jgit 6.10.1.202505221210-r | The class files are absent from `terraform-parser.jar`. The plugin still requires the Eclipse bundle. | `terra-arch/META-INF/MANIFEST.MF:29` lists `org.eclipse.jgit` in `Require-Bundle`. The plugin uses the jgit bundle of the user's Eclipse install. The jgit in the scan is the accumulator build copy. |
| h2 2.5.252 | No class path `org/h2` in `terraform-parser.jar`. H2 ships as bundle `com.h2database` (`terra-arch-feature/feature.xml:19`). | `unzip -l` on 2026-12-17 shows zero matching paths in `terraform-parser.jar`. |
| jackson-databind 2.18.12 | No path containing `jackson` in `terraform-parser.jar`. | `unzip -l` on 2026-12-17 shows zero matching paths. |
| netty-transport 4.1.142.Final | No path `io/netty` in `terraform-parser.jar`. | `unzip -l` on 2026-12-17 shows zero matching paths. |
| plexus-utils 3.6.1 | No path `org/codehaus/plexus` in `terraform-parser.jar`. | `unzip -l` on 2026-12-17 shows zero matching paths. The accumulator backend is not deployed. |

`Bundle-ClassPath` in `MANIFEST.MF` is `.` plus `lib/terraform-parser.jar` (`MANIFEST.MF:35` to `MANIFEST.MF:36`). That is the plugin classpath entry for libraries.
`unzip -l terra-arch/lib/terraform-parser.jar` on 2026-12-17: zero paths contain `org/h2`, `jackson`, `io/netty`, `org/eclipse/jgit`, or `org/codehaus/plexus`.

## Findings

F1. The Comodo code-signing certificate used by jarsigner is expired. Severity LOW. Nathan Tippy accepted this as LOW on 2026-12-18. It affects B4 (install and update). Eclipse shows the jars as signed by an expired certificate. Integrity relies on HTTPS from `https://terraarch.net/update` and CloudFront, plus the jarsigner check, until cert renewal on a future release. Status: accepted as LOW. Owner: Nathan.

F2 to F6 come from the dependency scan. DRAFT 3 left each one open. On 2026-12-17 the jars were upgraded at `bfde438`. Nathan said yes. The new scan has 0 rows at CVSS 7.0 or more. Each finding below keeps its DRAFT 3 text as history.

F2. h2. Old version 1.3.168. New version 2.5.252. Historical severity CRITICAL. Status: closed by upgrade at bfde438, Nathan yes 2026-12-17.
- Scan evidence: the 2026-12-17 report has no CVE row for h2. The count at CVSS 7.0 or more in the whole report is 0.
- History, DRAFT 3: The H2 database jar in the accumulator build was 1.3.168. The scan reported 3 CVEs at 7.0 or more, 2 of them Critical at 9.8: CVE-2021-42392 (JNDI driver name plus URL leads to remote code execution) and CVE-2022-23221 (remote code execution through a crafted `jdbc:h2:mem` URL). CVE-2022-45868 was High at 7.8. `readme.txt` said H2 is not embedded.
- History, why the fix waited: Nathan to say. A fix could be a version bump in the accumulator backend only. The wait ended when Nathan said yes to the upgrade at `bfde438`.
- History, control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: not used. The finding is closed by the upgrade.

F3. jackson-databind. Old version 2.10.5.1. New version 2.18.12. Historical severity HIGH. Status: closed by upgrade at bfde438, Nathan yes 2026-12-17.
- Scan evidence: the 2026-12-17 report has no CVE row for jackson-databind. The count at CVSS 7.0 or more in the whole report is 0.
- History, DRAFT 3: The jar was 2.10.5.1. The scan reported 6 CVEs at 7.0 or more, all High. The highest were CVE-2026-54512 and CVE-2026-54513 at 8.1. The others were 7.5: CVE-2020-36518, CVE-2021-46877, CVE-2022-42003, CVE-2022-42004. CVE-2026-50193 was High under CVSS v3 at 7.5 and 6.3 under CVSS v4, so it was under the gate. The jar was said to arrive with the AWS SDK, which `readme.txt` said is not embedded.
- History, why the fix waited: Nathan to say. The wait ended when Nathan said yes to the upgrade at `bfde438`.
- History, control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: not used. The finding is closed by the upgrade.

F4. netty-transport. Old version 4.1.53.Final. New version 4.1.142.Final. Historical severity CRITICAL. Status: closed by upgrade at bfde438, Nathan yes 2026-12-17.
- Scan evidence: the 2026-12-17 report has no CVE row for netty. The count at CVSS 7.0 or more in the whole report is 0.
- History, DRAFT 3: The jar was 4.1.53.Final. The scan reported 45 CVEs at 7.0 or more. 7 were Critical: CVE-2026-45674 10.0, CVE-2026-47691 10.0, CVE-2026-42581 9.8, CVE-2026-42579 9.1, CVE-2026-42584 9.1, CVE-2026-56820 9.1, CVE-2026-75595 9.1. The other 38 were High. The jar was said to arrive with the AWS SDK netty client, which `readme.txt` said is not embedded.
- History, why the fix waited: Nathan to say. The wait ended when Nathan said yes to the upgrade at `bfde438`.
- History, control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: not used. The finding is closed by the upgrade.

F5. org.eclipse.jgit. Old version 5.9.0.202009080501-r. New version 6.10.1.202505221210-r. Historical severity HIGH for CVE-2023-4759. Status: closed by upgrade at bfde438, Nathan yes 2026-12-17.
- Scan evidence: the 2026-12-17 report does not list CVE-2023-4759. It lists CVE-2025-4949 on this new jar. That CVE is F7. It is MEDIUM and under the CVSS 7 gate. The count at CVSS 7.0 or more in the whole report is 0.
- History, DRAFT 3: The scan flagged jgit 5.9.0 for CVE-2023-4759 at 8.8 High. That is an arbitrary file write through a symbolic link when a crafted repository is cloned or checked out on a case-insensitive filesystem. A second CVE, CVE-2025-4949, was 5.3 under CVSS v3 and 6.8 under CVSS v4, so it was under the gate. The plugin does not embed jgit. `Require-Bundle` loads jgit from the user's Eclipse.
- History, why the fix waited: Nathan to say. The wait for the accumulator jar version ended when Nathan said yes to the upgrade at `bfde438`. The Eclipse runtime bundle version is a separate question. See F7.
- History, control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: not used. CVE-2023-4759 is closed by the upgrade. CVE-2025-4949 stays open as F7.

F6. plexus-utils. Old version 2.0.6. New version 3.6.1. Historical severity CRITICAL. Status: closed by upgrade at bfde438, Nathan yes 2026-12-17.
- Scan evidence: the 2026-12-17 report has no CVE row for plexus-utils. The count at CVSS 7.0 or more in the whole report is 0.
- History, DRAFT 3: The jar was 2.0.6. The scan reported 3 CVEs at 7.0 or more: CVE-2017-1000487 9.8 Critical, CVE-2025-67030 8.8 High, CVE-2022-4244 7.5 High. The jar was said to arrive with `maven-artifact`.
- History, why the fix waited: Nathan to say. The wait ended when Nathan said yes to the upgrade at `bfde438`.
- History, control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: not used. The finding is closed by the upgrade.

F7. CVE-2025-4949 on org.eclipse.jgit 6.10.1.202505221210-r. Severity MEDIUM. CVSS v3 base score 5.3. The same report row has CVSS v4 base score 6.8. Both scores are under 7.0. Affects B6 (git fetch of module sources). Status: accepted by Nathan Tippy on 2026-12-18. This item is below the CVSS 7 gate. It is not reachable via `GitUtil.clone`. The runtime uses the Eclipse jgit bundle.
- What it is: The report says Eclipse JGit versions 7.2.0.202503040940-r and older have an XML external entity flaw in `ManifestParser` (the repo command) and in the Amazon S3 transport class. The tool severity is MEDIUM.
- Upgrade path in the report: the CPE ranges end before 5.13.4, before 6.10.1.202505221210, before 7.0.1.202505221510, before 7.1.1.202505221757, and before 7.2.1.202505142326. The scanned file is `org.eclipse.jgit-6.10.1.202505221210-r.jar`. The tool still reports CVE-2025-4949 on that file. The report links the release pages for 5.13.4, 6.10.1, 7.0.1, 7.1.1, and 7.2.1.
- Ship note: `unzip -l` shows no `org/eclipse/jgit` path in `terraform-parser.jar`. `MANIFEST.MF:29` requires the Eclipse bundle `org.eclipse.jgit`. The version in a user install is that bundle. `GitUtil.clone` in the parser jar returns `org.eclipse.jgit.api.Git`.
- Owner: Nathan.
- Accept-until: 2027-06-18.

## Open questions for Nathan

Answered 2026-12-01:

1. The expired Comodo signing certificate is a finding. Severity is LOW. See Findings.
2. The plugin does use git fetch to read remote module sources. That network boundary is B6.
3. Is a dependency scan (OWASP dependency-check) wanted in the build? Yes. It is now an opt-in profile in `../terraform-accumulator/accumulator/pom.xml`. A recorded key-less run on 2026-12-01 at 23:54 CT ended in BUILD FAILURE at the CVSS 7 gate. A later run on 2026-12-17 at 08:33 CT ended in BUILD SUCCESS. See the Dependency scan section.

Answered 2026-12-18:

4. Scan scope: the scan covers the whole accumulator build. Nathan Tippy confirmed this on 2026-12-18. See the Scan scope section.
5. The upgrades of h2, jackson-databind, netty-transport, jgit, and plexus-utils are done at `bfde438`. Nathan said yes on 2026-12-17. Old and new versions are in F2 to F6. The 2026-12-17 scan has 0 rows at CVSS 7.0 or more. CVE-2025-4949 on jgit 6.10.1.202505221210-r is accepted as F7 on 2026-12-18.
6. `-Pdependency-check` stays local and opt-in without an NVD API key for now. Nathan Tippy decided this on 2026-12-18.

Zero open questions remaining.

## Stakeholders

### Builders

Builders are Nathan Tippy and KMF. They build, sign, and upload the plugin.
Threats: a stolen signing keystore, stolen AWS S3 release credentials, or a tampered update site.
Controls: the keystore stays off git (secret inventory item 1). AWS credentials stay in a local profile or CI env (item 2). B4 keeps the update URL on `https://terraarch.net/update` and signs jars with jarsigner.

### Users

Users are Eclipse users who edit Terraform and OpenTofu.
Threats: a crafted workspace file, a crafted lock file, a crafted git module, a tampered `providers.mv.db`, or an unsafe browser URL.
Controls: B1 local file edits, B2 private schema probe, B3 parser catch and 250 ms assist limit, B5 https browser guard, B6 git clone with submodules off, B7 read-only lock parse, B8 local embedded H2 URL.

### Data subjects

The plugin stores no personal data of another person. It runs as the local user.
Threat: a module clone or a browser link could send a local path or a user string off the machine.
Controls: B5 opens only fixed https URLs and sends no user data. B6 clones into `checkout-folder` or temp `terraarch_working`. The product is single tenant.

### Governments and regulators

No government system is in scope. The plugin is a desktop editor.
Threat: a signed update could be replaced, or a dependency CVE could ship.
Controls: B4 HTTPS update site and jarsigner. The 2026-12-17 scan has 0 CVSS scores of 7.0 or more. F1 is accepted as LOW until cert renewal. F7 is accepted until 2027-06-18.

## Supporting security records

- [io-scan.md](io-scan.md) lists every I/O entry point and maps it to B1 through B8.
- [secret-inventory.md](secret-inventory.md) lists the 4 local and CI credentials by storage place only.
- [red-team.md](red-team.md) records the 4 attack scenarios and the controls Nathan Tippy chose on 2026-12-18.

