# Terra Architect — threat model

Status: DRAFT 1, 2026-12-01. Nathan Tippy must approve each boundary and each control.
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

## Open questions for Nathan

1. The signing certificate is expired. Is this a finding? If yes, what is its severity?
2. The parser jar contains git fetch and provider client classes. Does the plugin use them to read remote module sources (a network boundary)?
3. Is a dependency scan (OWASP dependency-check) wanted in the build?

## Stakeholders

Builders (Nathan Tippy, KMF). Users (Eclipse users who edit Terraform and OpenTofu). Data subjects: none known, the plugin stores no personal data. Governments and regulators: none known.
Nathan to confirm each line.
