# Terra Architect - threat model

Status: DRAFT 4, 2026-12-17. Nathan accepted the B1 to B6 controls on 2026-12-17.
A tool wrote this draft from the code. It does not choose a control. Nathan does.
Scope: Terra Architect 1.2.0 (Eclipse plugin and standalone product) and the parser library terraform-parser.jar.

## Single tenant

Terra Architect is single-tenant. Reason: it is a desktop editor. It runs as the local user, in one Eclipse workspace.
It reads and writes only the local files of that user. It stores no data for another account or customer. It has no server.

## Boundaries and controls

The column "Control (DRAFT)" is the DRAFT 3 text. It is history. Nathan accepted the B1 to B6 controls on 2026-12-17. The column "ACCEPTED by Nathan on 2026-12-17" is the chosen control for each of those boundaries.

| Id | Boundary | Data that crosses | Control (DRAFT) | ACCEPTED by Nathan on 2026-12-17 | Test |
|----|----------|-------------------|-----------------|----------------------------|------|
| B1 | Local files: the editor reads and writes `.tf`, `.tofu`, `.tfvars` and test files in the workspace. | File text in, edits out. | Eclipse workspace file access. Rename and quick fix write through the Eclipse editor and refactoring API, so the user can undo each change. | Rename stores the edit as a TextFileChange on the workspace file (`RenameRefactor.java:182`). The version quick fix calls `doc.replace` on the open editor document (`QuickFixerTerraformVersion.java:60`). | none yet |
| B2 | Subprocess: the plugin runs `tofu providers schema`. | Provider schema JSON in. | The command runs in a private probe folder. It never runs `init`. It never opens the project backend or state. A timeout stops the process. | The schema process starts with the arguments `providers`, `schema`, and `-json` (`TofuSchemaSource.java:298`). A helper thread calls `destroyForcibly` when the wait exceeds the timeout (`TofuSchemaSource.java:324`). | `tools/assist-test` `SchemaTest.schemaNeverOpensTheBackendOfTheProject` |
| B3 | Parser input: file text from the user or from third-party modules goes into the parser. | Any bytes. | The parser catches each internal error and returns false (`r[parse.no-throw]`). Content assist stops after 250 ms (`r[assist.time-limit]`). | Content assist waits at most 250 ms and then returns an empty list (`ContentAssistProcessor.java:44`, `ContentAssistProcessor.java:74`). The `ParseBuffer.class` line table in `terraform-parser.jar` lists a `Throwable` at lines 40 to 42, and the caller stores the boolean (`DynamicMarkerSet.java:163`). | `ParseFuzzTest`, `BoundedRunnerTest` |
| B4 | Install and update: Eclipse p2 gets the plugin from `https://terraarch.net/update` and the Eclipse Marketplace. | Signed plugin jars in. | HTTPS (CloudFront). The jars are signed with jarsigner. | The feature record sets the update URL to `https://terraarch.net/update` (`terra-arch-feature/feature.xml:9`). Profile `image-updates` runs `maven-jarsigner-plugin` (`pom.xml:170`) and uploads bucket `terraarch.net` at path `update` (`update-repo/pom.xml:124`, `update-repo/pom.xml:125`). | none yet |
| B5 | Browser links: the preference page opens web links (terraarch.net, GitHub issues, GitHub sponsors). | URL out to the system browser. | Fixed URLs in the code. The plugin sends no user data. | The preference page passes three fixed URL strings (`TerraArchPreferencesPages.java:210`, `TerraArchPreferencesPages.java:222`, `TerraArchPreferencesPages.java:236`). `BrowserUtils.launchURL` gives that string to the system browser (`BrowserUtils.java:18`). | none yet |
| B6 | Git fetch of module sources (network). | Module source URL out. Git files in. | DRAFT. jgit clones a source that starts with `git::`, `github.com/`, or `https://github.com/`. `github.com/` is rewritten to `git::https://` plus the source. `https://github.com/` is rewritten to `git::` plus the source. Any other `git::` URL is cloned as given. `?ref=` is cut off the clone URL. When a ref is present, jgit checks out that name after the clone. The folder is the plugin preference `checkout-folder`. If that preference is empty or the folder is missing, the code creates a temp directory `terraarch_working`. If the folder already has files, jgit opens it and pulls. The job runs only when the module is not already indexed. | An unindexed module starts the Eclipse job `Fetch module` and passes `getCheckoutFolder` (`DeepReview.java:129`, `DeepReview.java:135`). `getCheckoutFolder` returns the saved `checkout-folder` or a new temp directory `terraarch_working` (`TerraArchActivator.java:267`, `TerraArchActivator.java:279`). | none yet |

Open action, B1: No test yet. Add a test that rename stores the edit as a TextFileChange on the workspace file. Add a test that the version quick fix calls doc.replace on the open editor document.

Open action, B4: No test yet. Add a test or a CI check that the feature record sets the update URL to https://terraarch.net/update. Add a check that profile image-updates runs maven-jarsigner-plugin.

Open action, B5: No test yet. Add a test that the preference page passes the three fixed URL strings. The test must show that BrowserUtils.launchURL gives that string to the system browser.

Open action, B6: No test yet. Add a boundary test that an unindexed module starts the Eclipse job Fetch module. The test must show that getCheckoutFolder returns the saved checkout-folder or a new temp directory terraarch_working.

B6 call path, read from the code:

`IndexModuleFile` schedules its inner class `DeepThought` (`IndexModuleFile.java:97`, `:125`, `:153`). That job calls `DeepReview.deepReview` (`IndexModuleFile.java:45`). The separate class `net.terraarch.index.DeepThought` has the same call (`DeepThought.java:45`). Nothing in this repo constructs that class.

`DeepReview.deepReview` is at `DeepReview.java:41`. It calls `runPrimaryActions` (`DeepReview.java:50`). For a module block with a source, if the module is not indexed, it schedules an Eclipse Job named `Fetch module …` (`DeepReview.java:129`). The job waits a random 0 to 7 seconds (`DeepReview.java:127`, `:139`). The job calls `indexModuleFromSource` (`DeepReview.java:134`) and passes `getCheckoutFolder()` (`DeepReview.java:135`).

`StructureDataModule.indexModuleFromSource` is at `StructureDataModule.java:255`. `gitURL` accepts `git::` (`:390`), `github.com/` (`:397`), and `https://github.com/` (`:400`). `?ref=` is split off at `:276`. The clone is `GitUtil.clone` at `:289`. The checkout is `git.checkout().setName(ref)` at `:294`. The comment on `:289` says the folder is outside the workspace. A saved `checkout-folder` is used as stored (`TerraArchActivator.java:264`). The code does not check that a saved path is outside the workspace. The default is a temp directory (`TerraArchActivator.java:279`).

`GitUtil.clone` is at `GitUtil.java:39`. It uses jgit `Git.cloneRepository` (`:71`). It strips a leading `git::` before the clone (`:67`). Submodules are off (`:72`). If the target folder already has files, it opens that repo and pulls (`:54`).

`StructureDataModuleTest.testModuleSource` calls `indexModuleFromSource` with a `git::` URL. Its only assertion is `assertTrue(true)` before the call. It does not check the clone. No boundary test yet.

Line check on 2026-12-17, from files in this repo. `DeepThought` is the inner class at `IndexModuleFile.java:36`. Its `run` method calls `DeepReview.deepReview` at `IndexModuleFile.java:45`. Lines 97, 125, and 153 call `bumpJob`. `DeepReview.java:50` is the call to `runPrimaryActions`. The method `runPrimaryActions` starts at `DeepReview.java:58`. `GitUtil` in this repo is the class file `com/javanut/terraform/provider/gitfetch/GitUtil.class` inside `terraform-parser.jar`. `javap` shows `GitUtil.clone(String, String)` and the return type `org.eclipse.jgit.api.Git`. This draft did not open `GitUtil.java` or `StructureDataModule.java`. Those line numbers stay as the DRAFT 3 text.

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

## Scan scope (DRAFT for Nathan to confirm)

DRAFT. Nathan must confirm this whole section. It changes which findings count as shipped.

Which jars the scan saw, and whether the plugin jar contains them:

| Jar | Ships in the plugin? | Why |
|-----|----------------------|-----|
| jgit 6.10.1.202505221210-r | The class files are absent from `terraform-parser.jar`. The plugin still requires the Eclipse bundle. | `terra-arch/META-INF/MANIFEST.MF:29` lists `org.eclipse.jgit` in `Require-Bundle`. The plugin uses the jgit bundle of the user's Eclipse install. The jgit in the scan is the accumulator build copy. |
| h2 2.5.252 | No class path `org/h2` in `terraform-parser.jar`. | `unzip -l` on 2026-12-17 shows zero matching paths. DRAFT 3 cited `readme.txt`: H2 is not embedded. |
| jackson-databind 2.18.12 | No path containing `jackson` in `terraform-parser.jar`. | `unzip -l` on 2026-12-17 shows zero matching paths. DRAFT 3 said this jar arrives with the AWS SDK and that AWS is not embedded. |
| netty-transport 4.1.142.Final | No path `io/netty` in `terraform-parser.jar`. | `unzip -l` on 2026-12-17 shows zero matching paths. DRAFT 3 said this jar arrives with the AWS SDK `netty-nio-client`. |
| plexus-utils 3.6.1 | No path `org/codehaus/plexus` in `terraform-parser.jar`. | `unzip -l` on 2026-12-17 shows zero matching paths. DRAFT 3 said this jar arrives with `maven-artifact` and that the accumulator backend is not deployed. |

`Bundle-ClassPath` in `MANIFEST.MF` is `.` plus `lib/terraform-parser.jar` (`MANIFEST.MF:33` to `MANIFEST.MF:34`). That is the plugin classpath entry for libraries.
`unzip -l terra-arch/lib/terraform-parser.jar` on 2026-12-17: zero paths contain `org/h2`, `jackson`, `io/netty`, `org/eclipse/jgit`, or `org/codehaus/plexus`.

DRAFT 3 also recorded a shade log for the old versions. That log listed these exclusions: `org.codehaus.plexus:plexus-utils:2.0.6` (log line 42), `com.fasterxml.jackson.core:jackson-databind:2.10.5.1` (line 49), `io.netty:netty-transport:4.1.53.Final` (line 69), `org.eclipse.jgit:org.eclipse.jgit:5.9.0.202009080501-r` (line 82), and `com.h2database:h2:1.3.168` (line 86). This draft did not read a new shade log for `bfde438`.

Two of the "why" entries still rest on words from DRAFT 3. "jackson-databind and netty arrive with the AWS SDK" and "plexus-utils arrives with maven-artifact" were facts Nathan supplied then. The `unzip -l` result is the check from this draft. Nathan to confirm whether the accumulator backend is deployed.

DRAFT statement for Nathan to confirm or strike:
"The dependency scan runs over the whole accumulator build. The 2026-12-17 scan reports one CVE, on org.eclipse.jgit 6.10.1.202505221210-r. `unzip -l` of `terraform-parser.jar` shows no class path for h2, jackson, netty, jgit, or plexus. The plugin gets jgit from the Eclipse OSGi runtime through `Require-Bundle: org.eclipse.jgit` (`MANIFEST.MF:29`). The jgit version in a user install is the Eclipse bundle version, not the accumulator jar version. Nathan to confirm whether that holds, and whether it lowers any finding below."

Nathan must also settle what the scan covers. See open questions 4 and 5.

## Findings

F1. The Comodo code-signing certificate used by jarsigner is expired. Severity LOW. Nathan decided this on 2026-12-01. It affects B4 (install and update). Eclipse shows the jars as signed by an expired certificate. Integrity still relies on HTTPS. Status: open. Owner: Nathan.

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

F7. CVE-2025-4949 on org.eclipse.jgit 6.10.1.202505221210-r. Severity MEDIUM. CVSS v3 base score 5.3. The same report row has CVSS v4 base score 6.8. Both scores are under 7.0. Affects B6 (git fetch of module sources). Status: open. This item is below the CVSS 7 gate.
- What it is: The report says Eclipse JGit versions 7.2.0.202503040940-r and older have an XML external entity flaw in `ManifestParser` (the repo command) and in the Amazon S3 transport class. The tool severity is MEDIUM.
- Upgrade path in the report: the CPE ranges end before 5.13.4, before 6.10.1.202505221210, before 7.0.1.202505221510, before 7.1.1.202505221757, and before 7.2.1.202505142326. The scanned file is `org.eclipse.jgit-6.10.1.202505221210-r.jar`. The tool still reports CVE-2025-4949 on that file. The report links the release pages for 5.13.4, 6.10.1, 7.0.1, 7.1.1, and 7.2.1. Decision: Nathan to decide.
- Ship note: `unzip -l` shows no `org/eclipse/jgit` path in `terraform-parser.jar`. `MANIFEST.MF:29` requires the Eclipse bundle `org.eclipse.jgit`. The version in a user install is that bundle. `GitUtil.clone` in the parser jar returns `org.eclipse.jgit.api.Git`.
- Owner: Nathan.
- Accept-until: Nathan to set.

## Open questions for Nathan

Answered 2026-12-01:

1. The expired Comodo signing certificate is a finding. Severity is LOW. See Findings.
2. The plugin does use git fetch to read remote module sources. That network boundary is B6.
3. Is a dependency scan (OWASP dependency-check) wanted in the build? Yes. It is now an opt-in profile in `../terraform-accumulator/accumulator/pom.xml`. A recorded key-less run on 2026-12-01 at 23:54 CT ended in BUILD FAILURE at the CVSS 7 gate. A later run on 2026-12-17 at 08:33 CT ended in BUILD SUCCESS. See the Dependency scan section.

Still open:

4. Scan scope: should the scan cover the whole accumulator build, or only the jars that ship in `terraform-parser.jar`? DRAFT evidence for the second option is in the Scan scope section. Nathan to choose.
5. The upgrades of h2, jackson-databind, netty-transport, jgit, and plexus-utils are done at `bfde438`. Nathan said yes on 2026-12-17. Old and new versions are in F2 to F6. The 2026-12-17 scan has 0 rows at CVSS 7.0 or more. CVE-2025-4949 on jgit 6.10.1.202505221210-r remains open as F7. Nathan to decide that item.
6. Will Nathan get a free NVD API key so the scan can run in the pipeline? Without a key the NVD update took 1,775,953 ms (about 29 minutes) in the 2026-12-01 run. Nathan to say yes or no.

## Stakeholders

Builders (Nathan Tippy, KMF). Users (Eclipse users who edit Terraform and OpenTofu). Data subjects: none known, the plugin stores no personal data. Governments and regulators: none known.
Nathan to confirm each line.
