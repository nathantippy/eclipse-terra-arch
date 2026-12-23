Status: DRAFT for Nathan

# SystemsDesign r13 questions

These questions are asked one at a time.
Do not treat a later question as answered by an earlier one.
Each question has one recommended answer.
The reason uses the r13 recheck and the r13 measurements.

No 12-month plan is written here.
The plan questions come after the 9.0 choices.


## Question 1. Ds and ADR 0006

ADR 0006 names MCP parts that the code does not have.
A search of `*.java` and `*.xml` finds 0 MCP files.
Skill 9.6 says `Ds = 1` only when the design names nothing that the code does not have.

What should happen to ADR 0006 until MCP code exists?

A. Move ADR 0006 out of docs/design, for example to docs/spec next to docs/spec/mcp.md, and keep its text and approval. Move it back when the MCP code lands. Recommended.
B. Leave ADR 0006 in docs/design and accept that a strict judge can fail Ds until the MCP code lands.
C. Add a status line to ADR 0006 that marks the MCP parts as planned, not built, and leave it in docs/design.
D. Build the MCP core first, then score SystemsDesign again.

Recommended: A.
Reason: ADR 0006 line 7 already says no MCP server exists today. The judge reads the design files at the commit, so asking the judge to skip ADR 0006 does not fix Ds. Option A keeps the approved decisions and removes the planned parts from docs/design. Option C still leaves the names in docs/design, so a strict judge can still fail Ds. Option D is real work that Nathan has not scheduled.

## Question 2. Fm and the signing services

`failure-model.md` says each row is an external dependency the plugin code uses.
Plugin and parser product sources have no `secretsmanager` or `openpgp` match.
The PGP scripts call AWS Secrets Manager. `--publish` can call `keys.openpgp.org`.

Should the failure model add rows for those signing services?

A. No. Keep the failure model scoped to plugin code. Recommended.
B. Yes. Add the DRAFT rows from the r13 recheck for Secrets Manager and `keys.openpgp.org`.
C. Yes, but only for AWS Secrets Manager, because `--publish` is off by default.
D. Expand the failure model to every script in the repo.

Recommended: A.
Reason: the approved failure-model scope line names plugin code. The signing scripts run on the build machine. A default build does not use them.

## Question 3. Memory budget limit

The headless parse and index runs measured worst peak RSS 120332 KB and worst peak heap used 41278600 bytes.
Those numbers include the JVM baseline.
The Eclipse UI process was not measured.

What memory LIMIT should the budget use for this headless hot path?

A. Peak RSS at or under 256 MB. Proposed, not decided. Recommended.
B. Peak heap used at or under 64 MB. Proposed, not decided.
C. No numeric LIMIT until the Eclipse UI process is measured.
D. Peak RSS at or under 128 MB. Proposed, not decided.

Recommended: A.
Reason: worst RSS is 120332 KB. 256 MB leaves room for the load noise seen in the 5 runs. Heap alone hides native JVM memory.

## Question 4. Processor budget limit

Worst wall time was 20.749 ms for one index of the `apis` module (6 files, 16101 bytes).
Median wall time for that case was 7.704 ms.
Content assist and marker update were not measured.

What processor LIMIT should the budget use for one index of that module?

A. 50 ms wall time on this machine. Proposed, not decided. Recommended.
B. 25 ms wall time on this machine. Proposed, not decided.
C. 100 ms wall time on this machine. Proposed, not decided.
D. No numeric LIMIT until a larger real module is measured.

Recommended: A.
Reason: 50 ms is above the 20.749 ms worst run, and the inputs on this machine are small. A tighter 25 ms limit sits close to the worst run under load.

## Question 5. Rollback behavior

Current code leaves `providers.mv.db`, preferences, `schema-cache`, and the checkout folder in place.
The code has no H2 file-format version check.
p2 downgrade behavior is not verified in this repo.
MCP state does not exist.

When a user goes back one plugin version, what should happen to plugin state?

A. Leave H2, preferences, schema-cache, and the checkout folder in place. Recommended.
B. Delete the plugin state location on downgrade.
C. Keep H2 and preferences. Delete `schema-cache` and the checkout temp folder.
D. Write a migrate-down step for `providers.mv.db` before any downgrade.

Recommended: A.
Reason: current code already reuses a non-empty H2 file and `CREATE TABLE IF NOT EXISTS`. A delete or migrate step is new behavior. It needs a human choice and a later code change.

## Question 6. Module definition for Cu

`Cu = 1` needs the design to name each import between top-level modules.
The repo has seven Maven modules, a parser jar, H2, and Eclipse bundles.

Which definition of top-level module should `Cu` use?

A. The seven Maven modules, plus `terraform-parser.jar`, plus `com.h2database`, plus each bundle in `MANIFEST.MF` `Require-Bundle`. Recommended.
B. Only the seven Maven modules in parent `pom.xml`.
C. Java packages under `net.terraarch`.
D. Only runtime pieces: plugin, parser jar, H2, and jgit.

Recommended: A.
Reason: the real import files are `pom.xml`, `MANIFEST.MF`, `feature.xml`, and the Java imports of `com.javanut.terraform`. That set matches how the plugin is built and loaded.

## Question 7. Items for the dated 12-month roadmap

This question asks what the later plan must cover.
It does not write the plan.

Which items must the dated 12-month plan include?

A. MCP implementation, budget limits, rollback rule, and the next release of the Eclipse plugin. Recommended.
B. Only MCP implementation.
C. Only the next Eclipse plugin release and the update site.
D. A full product roadmap, including the undeployed accumulator backend.

Recommended: A.
Reason: 10.0 needs a dated plan. The open design work after 9.0 is MCP, the budget limits, and rollback. The backend is marked legacy and not deployed.
