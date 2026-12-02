# Terra Architect — threat model

Status: DRAFT 2, 2026-12-01. Nathan Tippy must approve each boundary and each control.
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

## Findings

F1. The Comodo code-signing certificate used by jarsigner is expired. Severity LOW. Nathan decided this on 2026-12-01. It affects B4 (install and update). Eclipse shows the jars as signed by an expired certificate. Integrity still relies on HTTPS. Status: open. Owner: Nathan.

## Open questions for Nathan

Answered 2026-12-01:

1. The expired Comodo signing certificate is a finding. Severity is LOW. See Findings.
2. The plugin does use git fetch to read remote module sources. That network boundary is B6.

Still open:

3. Is a dependency scan (OWASP dependency-check) wanted in the build? In progress.

## Stakeholders

Builders (Nathan Tippy, KMF). Users (Eclipse users who edit Terraform and OpenTofu). Data subjects: none known, the plugin stores no personal data. Governments and regulators: none known.
Nathan to confirm each line.
