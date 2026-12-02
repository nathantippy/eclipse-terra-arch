# Terra Architect — threat model

Status: DRAFT 3, 2026-12-01. Nathan Tippy must approve each boundary and each control.
A tool wrote this draft from the code. It does not choose a control. Nathan does.
Scope: Terra Architect 1.2.0 (Eclipse plugin and standalone product) and the parser library terraform-parser.jar.

## Single tenant

Terra Architect is single-tenant. Reason: it is a desktop editor. It runs as the local user, in one Eclipse workspace.
It reads and writes only the local files of that user. It stores no data for another account or customer. It has no server.

## Boundaries and controls

| Id | Boundary | Data that crosses | Control (DRAFT) | Test |
|----|----------|-------------------|-----------------|------|
| B1 | Local files: the editor reads and writes `.tf`, `.tofu`, `.tfvars` and test files in the workspace. | File text in, edits out. | Eclipse workspace file access. Rename and quick fix write through the Eclipse editor and refactoring API, so the user can undo each change. | none yet |
| B2 | Subprocess: the plugin runs `tofu providers schema`. | Provider schema JSON in. | The command runs in a private probe folder. It never runs `init`. It never opens the project backend or state. A timeout stops the process. | `tools/assist-test` `SchemaTest.schemaNeverOpensTheBackendOfTheProject` |
| B3 | Parser input: file text from the user or from third-party modules goes into the parser. | Any bytes. | The parser catches each internal error and returns false (`r[parse.no-throw]`). Content assist stops after 250 ms (`r[assist.time-limit]`). | `ParseFuzzTest`, `BoundedRunnerTest` |
| B4 | Install and update: Eclipse p2 gets the plugin from `https://terraarch.net/update` and the Eclipse Marketplace. | Signed plugin jars in. | HTTPS (CloudFront). The jars are signed with jarsigner. | none yet |
| B5 | Browser links: the preference page opens web links (terraarch.net, GitHub issues, GitHub sponsors). | URL out to the system browser. | Fixed URLs in the code. The plugin sends no user data. | none yet |
| B6 | Git fetch of module sources (network). | Module source URL out. Git files in. | DRAFT. jgit clones a source that starts with `git::`, `github.com/`, or `https://github.com/`. `github.com/` is rewritten to `git::https://` plus the source. `https://github.com/` is rewritten to `git::` plus the source. Any other `git::` URL is cloned as given. `?ref=` is cut off the clone URL. When a ref is present, jgit checks out that name after the clone. The folder is the plugin preference `checkout-folder`. If that preference is empty or the folder is missing, the code creates a temp directory `terraarch_working`. If the folder already has files, jgit opens it and pulls. The job runs only when the module is not already indexed. | none yet |

B6 call path, read from the code:

`IndexModuleFile` schedules its inner class `DeepThought` (`IndexModuleFile.java:97`, `:125`, `:153`). That job calls `DeepReview.deepReview` (`IndexModuleFile.java:45`). The separate class `net.terraarch.index.DeepThought` has the same call (`DeepThought.java:45`). Nothing in this repo constructs that class.

`DeepReview.deepReview` is at `DeepReview.java:41`. It calls `runPrimaryActions` (`DeepReview.java:50`). For a module block with a source, if the module is not indexed, it schedules an Eclipse Job named `Fetch module …` (`DeepReview.java:129`). The job waits a random 0 to 7 seconds (`DeepReview.java:127`, `:139`). The job calls `indexModuleFromSource` (`DeepReview.java:134`) and passes `getCheckoutFolder()` (`DeepReview.java:135`).

`StructureDataModule.indexModuleFromSource` is at `StructureDataModule.java:255`. `gitURL` accepts `git::` (`:390`), `github.com/` (`:397`), and `https://github.com/` (`:400`). `?ref=` is split off at `:276`. The clone is `GitUtil.clone` at `:289`. The checkout is `git.checkout().setName(ref)` at `:294`. The comment on `:289` says the folder is outside the workspace. A saved `checkout-folder` is used as stored (`TerraArchActivator.java:264`). The code does not check that a saved path is outside the workspace. The default is a temp directory (`TerraArchActivator.java:279`).

`GitUtil.clone` is at `GitUtil.java:39`. It uses jgit `Git.cloneRepository` (`:71`). It strips a leading `git::` before the clone (`:67`). Submodules are off (`:72`). If the target folder already has files, it opens that repo and pulls (`:54`).

`StructureDataModuleTest.testModuleSource` calls `indexModuleFromSource` with a `git::` URL. Its only assertion is `assertTrue(true)` before the call. It does not check the clone. No boundary test yet.

## Dependency scan

Tool: OWASP dependency-check-maven, version 12.2.2.
Where it lives: an opt-in profile named `dependency-check` in `../terraform-accumulator/accumulator/pom.xml`.
Gate: `failBuildOnCVSS` is 7. The build fails when any dependency has a CVSS score of 7.0 or more.

Command run:

    cd accumulator; mvn -B -Pdependency-check verify -DskipTests

Run date and time: 2026-12-01 CT (America/Chicago). The build finished at 23:54:48 and the report is dated 23:54:47. Total build time was 30:45 min, so the run started near 23:24 CT.
The run used no NVD API key, so the NVD data update took 1,775,953 ms. The log warned that an API key is strongly recommended.

Result: BUILD FAILURE. The `dependency-check:check` goal exited non-zero. The Maven log ended with "One or more dependencies were identified with vulnerabilities that have a CVSS score greater than or equal to '7.0'".
So the gate works: it failed the build as designed.

What the scan reported: 93 CVE rows across 5 jars. 58 of them score 7.0 or more: 10 Critical and 48 High. 35 score under 7.0.
Score used below: the score the tool reports, which is the CVSS v4 base score when a v4 score exists, and the CVSS v3 base score when it does not.

| Dependency | CVSS >= 7.0 count | High / Critical CVE ids and CVSS scores |
|------------|-------------------|------------------------------------------|
| h2 1.3.168 | 3 | CVE-2021-42392 9.8 Critical; CVE-2022-23221 9.8 Critical; CVE-2022-45868 7.8 High |
| jackson-databind 2.10.5.1 | 6 | CVE-2026-54512 8.1 High; CVE-2026-54513 8.1 High; CVE-2020-36518 7.5 High; CVE-2021-46877 7.5 High; CVE-2022-42003 7.5 High; CVE-2022-42004 7.5 High |
| netty-transport 4.1.53.Final | 45 | CVE-2026-45674 10.0 Critical; CVE-2026-47691 10.0 Critical; CVE-2026-42581 9.8 Critical; CVE-2026-42579 9.1 Critical; CVE-2026-42584 9.1 Critical; CVE-2026-56820 9.1 Critical. Then 39 more score 7.0 or more |
| org.eclipse.jgit 5.9.0.202009080501-r | 1 | CVE-2023-4759 8.8 High |
| plexus-utils 2.0.6 | 3 | CVE-2017-1000487 9.8 Critical; CVE-2025-67030 8.8 High; CVE-2022-4244 7.5 High |

The netty list is cut at 6 by score, as this document's rule asks. Where scores tie, the lower CVE id is listed first. That cut leaves out 39 entries. One of them is still Critical: CVE-2026-75595 at 9.1, a mutual TLS bypass through SNI. The other 38 are High at 8.7 or less.

Source: the Maven log `/home/user/v2v-logs/depcheck4.log` (gate lines) and the CSV report `/home/user/v2v-logs/depcheck4-report/dependency-check-report.csv`. The two agree: the same 58 CVE ids score 7.0 or more in both, with the same scores.

## Scan scope (DRAFT for Nathan to confirm)

DRAFT. Nathan must confirm this whole section. It changes which findings count as shipped.

Which of these jars actually ship inside the plugin:

| Jar | Ships in the plugin? | Why |
|-----|----------------------|-----|
| jgit 5.9.0 | No, and the version in use is not 5.9.0. | `terra-arch/META-INF/MANIFEST.MF` lists `org.eclipse.jgit` in `Require-Bundle`. So the plugin uses the jgit bundle of the user's Eclipse install. The jgit found by the scan is only the accumulator's build-time copy. |
| h2 1.3.168 | No. | `../terraform-accumulator/accumulator/readme.txt` says H2 is not embedded. |
| jackson-databind 2.10.5.1 | No. | It arrives with the AWS SDK. `readme.txt` says AWS is not embedded. |
| netty-transport 4.1.53.Final | No. | It arrives with the AWS SDK `netty-nio-client`. `readme.txt` says AWS is not embedded. |
| plexus-utils 2.0.6 | No. | It arrives with `maven-artifact`. Nathan says the accumulator backend is not deployed. |

What the plugin does ship: `Bundle-ClassPath` in `MANIFEST.MF` is `.` plus `lib/terraform-parser.jar`. That is all.
What `terraform-parser.jar` contains, from its file listing: 199 classes under `com/javanut/terraform` (parser, model, schema, structure), 349 under `com/javanut/pronghorn` (pronghorn, pipe, struct), and 104 under `com/javanut/json`. Zero classes under `org/eclipse/jgit`, `org/h2`, `com/amazonaws`, `org/slf4j`, `com/fasterxml`, `io/netty`, or `org/codehaus/plexus`. This matches `readme.txt`.
The build log says the same from the other side. Its `shade` step lists every one of these jars as "Excluding … from the shaded jar": `org.codehaus.plexus:plexus-utils:2.0.6` (log line 42), `com.fasterxml.jackson.core:jackson-databind:2.10.5.1` (line 49), `io.netty:netty-transport:4.1.53.Final` (line 69), `org.eclipse.jgit:org.eclipse.jgit:5.9.0.202009080501-r` (line 82), and `com.h2database:h2:1.3.168` (line 86). Only pronghorn and pronghorn-pipes are included (lines 38 and 39).

Two of the "why" entries in that table rest on a link that no file I was allowed to read proves. The only outside files I read were `MANIFEST.MF` and `readme.txt`. So "jackson-databind and netty arrive with the AWS SDK" and "plexus-utils arrives with maven-artifact" are the facts Nathan supplied for this draft. `readme.txt` does prove the part that decides shipping: jgit, H2, AWS and slf4j are not embedded, and the `shade` step in the log excludes every one of those jars. What is left is Nathan's word that the accumulator backend is not deployed.

DRAFT statement for Nathan to confirm or strike:
"The dependency scan runs over the whole accumulator build. Four of the five jars the scan flags, h2, jackson-databind, netty and plexus-utils, arrive only with the accumulator backend (AWS SDK, H2, maven-artifact), which Nathan says is not deployed. The fifth, jgit, is not embedded in terraform-parser.jar; the plugin gets jgit from the Eclipse OSGi runtime through `Require-Bundle: org.eclipse.jgit`, so the jgit version in use is the one in the user's Eclipse, not 5.9.0. On that reading these jars do not ship inside the plugin. Nathan to confirm whether that holds, and whether it lowers any finding below."

Nathan must also settle what the scan covers. See open questions 4 and 5.

## Findings

F1. The Comodo code-signing certificate used by jarsigner is expired. Severity LOW. Nathan decided this on 2026-12-01. It affects B4 (install and update). Eclipse shows the jars as signed by an expired certificate. Integrity still relies on HTTPS. Status: open. Owner: Nathan.

F2 to F6 come from the dependency scan above. Each is DRAFT and waits for Nathan. Severity comes from the highest CVSS score in the group: Critical is 9.0 or more, High is 7.0 to 8.9. All are status open. Each has the five parts the V2V rubric wants for an open High or Critical. The parts are written as placeholders for Nathan, not as answers.

F2. h2 1.3.168. Severity CRITICAL. Affects the scan scope note and the V2V audit cell. Status: open.
- What it is: DRAFT. The H2 database jar in the accumulator build is 1.3.168. The scan reports 3 CVEs at 7.0 or more, 2 of them Critical at 9.8: CVE-2021-42392 (JNDI driver name plus URL leads to remote code execution) and CVE-2022-23221 (remote code execution through a crafted `jdbc:h2:mem` URL). CVE-2022-45868 is High at 7.8. Nathan to confirm this wording and whether these paths are reachable in any build we ship.
- Why the fix waits, and what ends the wait: DRAFT. Nathan to say. Evidence to weigh: `readme.txt` says H2 is not embedded, so a fix may be a version bump in the accumulator backend only. The wait ends when Nathan rules on the scope note and on upgrade or removal, or accepts with a date.
- Control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: Nathan to set.

F3. jackson-databind 2.10.5.1. Severity HIGH. Affects the scan scope note and the V2V audit cell. Status: open.
- What it is: DRAFT. The jackson-databind jar in the accumulator build is 2.10.5.1. The scan reports 6 CVEs at 7.0 or more, all High. The highest are CVE-2026-54512 and CVE-2026-54513 at 8.1, both about a polymorphic type validator allowlist that can be bypassed. The others are 7.5 denial of service, or resource exhaustion: CVE-2020-36518, CVE-2021-46877, CVE-2022-42003, CVE-2022-42004. One further CVE, CVE-2026-50193, is High under CVSS v3 at 7.5 but the tool reports 6.3 under CVSS v4, so it is under the gate. Nathan to confirm this wording and the reachability.
- Why the fix waits, and what ends the wait: DRAFT. Nathan to say. This jar arrives with the AWS SDK, which `readme.txt` says is not embedded. The wait ends when Nathan rules on the scope note and on an upstream upgrade.
- Control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: Nathan to set.

F4. netty-transport 4.1.53.Final. Severity CRITICAL. Affects the scan scope note and the V2V audit cell. Status: open.
- What it is: DRAFT. The netty-transport jar in the accumulator build is 4.1.53.Final. The scan reports 45 CVEs at 7.0 or more. 7 are Critical: CVE-2026-45674 10.0 and CVE-2026-47691 10.0 (DNS resolver bailiwick checks), CVE-2026-42581 9.8 (HTTP/1.0 request smuggling), CVE-2026-42579 9.1 (DNS codec name limits), CVE-2026-42584 9.1 (HTTP client response pairing), CVE-2026-56820 9.1 (OCSP CertificateID not checked), CVE-2026-75595 9.1 (mutual TLS bypass through SNI). The other 38 are High, mostly denial of service from decompression, header, and frame handling. Full list in the table above and in the CSV. Nathan to confirm this wording and the reachability.
- Why the fix waits, and what ends the wait: DRAFT. Nathan to say. This jar arrives with the AWS SDK netty client, which `readme.txt` says is not embedded. The wait ends when Nathan rules on the scope note and on an upstream netty upgrade.
- Control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: Nathan to set.

F5. org.eclipse.jgit 5.9.0.202009080501-r. Severity HIGH. Affects B6 (git fetch of module sources) and the V2V audit cell. Status: open.
- What it is: DRAFT. The scan flags the accumulator's build-time jgit 5.9.0 for CVE-2023-4759 at 8.8 High. That is an arbitrary file write through a symbolic link when a crafted repository is cloned or checked out on a case-insensitive filesystem. That applies to Windows and the default macOS filesystems. A second CVE, CVE-2025-4949, is 5.3 under CVSS v3 and 6.8 under CVSS v4, so it is under the gate. Note that the plugin does not embed jgit. It gets jgit from the user's Eclipse through `Require-Bundle`, so the version in use is the one in that Eclipse, not 5.9.0. Nathan to confirm how this finding should read, and whether the Eclipse jgit version should be pinned or documented.
- Why the fix waits, and what ends the wait: DRAFT. Nathan to say. The plugin's jgit is supplied by the Eclipse runtime, so a fix may be a minimum Eclipse version or a documented requirement, not a jar in this repo. The wait ends when Nathan rules on that.
- Control while open: DRAFT. Nathan to name it. Candidates from the CVE text are a git setting and the B6 path being off by default, but Nathan decides. Not invented here.
- Owner: Nathan.
- Accept-until: Nathan to set.

F6. plexus-utils 2.0.6. Severity CRITICAL. Affects the scan scope note and the V2V audit cell. Status: open.
- What it is: DRAFT. The plexus-utils jar in the accumulator build is 2.0.6. The scan reports 3 CVEs at 7.0 or more: CVE-2017-1000487 9.8 Critical (command injection from double quoted strings), CVE-2025-67030 8.8 High (directory traversal in `Expand.extractFile`), CVE-2022-4244 7.5 High (directory traversal). Nathan to confirm this wording and the reachability.
- Why the fix waits, and what ends the wait: DRAFT. Nathan to say. This jar arrives with `maven-artifact`. The wait ends when Nathan rules on the scope note and on removing the dependency from the build.
- Control while open: DRAFT. Nathan to name it. Not invented here.
- Owner: Nathan.
- Accept-until: Nathan to set.

## Open questions for Nathan

Answered 2026-12-01:

1. The expired Comodo signing certificate is a finding. Severity is LOW. See Findings.
2. The plugin does use git fetch to read remote module sources. That network boundary is B6.
3. Is a dependency scan (OWASP dependency-check) wanted in the build? Yes. It is now an opt-in profile in `../terraform-accumulator/accumulator/pom.xml`. A recorded key-less run on 2026-12-01 at 23:54 CT ended in BUILD FAILURE at the CVSS 7 gate. See the Dependency scan section.

Still open:

4. Scan scope: should the scan cover the whole accumulator build, or only the jars that ship in `terraform-parser.jar`? DRAFT evidence for the second option is in the Scan scope section. Nathan to choose.
5. h2 1.3.168, jackson-databind 2.10.5.1, netty 4.1.53.Final, jgit 5.9.0 and plexus-utils 2.0.6: upgrade each, remove each, or accept each with a date? Nathan to decide per jar. See F2 to F6.
6. Will Nathan get a free NVD API key so the scan can run in the pipeline? Without a key the NVD update took 1,775,953 ms (about 29 minutes) in the recorded run. Nathan to say yes or no.

## Stakeholders

Builders (Nathan Tippy, KMF). Users (Eclipse users who edit Terraform and OpenTofu). Data subjects: none known, the plugin stores no personal data. Governments and regulators: none known.
Nathan to confirm each line.
