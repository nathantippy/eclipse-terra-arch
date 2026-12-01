# V2V wave 1 handoff

Date: 2026-12-01 (America/Chicago). Work for a new bot on another machine (WSL). Do not continue on enoch unless Nathan says so.

## Goal

Raise the TerraArch V2V 2.3 score evenly across all 10 dimensions. Clear every zero. Grow slowly. No spikes. Do not change shipped parse or editor behavior.

Rubric: `docs/v2v/SKILL.md`. Score with `docs/v2v/score.sh`. Progress log: `docs/v2v/PROGRESS.md`. Run notes: `docs/v2v/logs-summary.txt`.

Repos (branch `v2v-wave-1` in both, not merged to main):
- plugin: https://github.com/nathantippy/eclipse-terra-arch
- accumulator: https://github.com/nathantippy/terraform-accumulator

Worktrees that were used on enoch: `/home/nate/tmp/ta-v2v-wave1/{plugin,acc}`. On the new machine, clone both repos and check out `v2v-wave-1`.

## Current score (score.sh, last run)

Overall **5.6**, tier **D/F**. Before wave 1: 0.0 (zero cap).

| Dimension | Before | After |
|---|---|---|
| Tracey | 0 | 6.1 |
| Spec | 5 | 6 |
| Security | 0 | 6 (DRAFT) |
| SubsystemsDesign | 6 | 6 |
| Properties | 0 | 6 |
| SystemsDesign | 5 | 5 |
| Coverage | 0 | 4.6 |
| Mutants | 0 | 3.0 |
| DeliveryPipeline | 6 | 6 |
| Fuzz | 0 | 6 (long run still crashes) |

Caps that bind: `overall.dead_cell` (overall at most 5.9), `subsystems.module_comment_none`, `subsystems.hard_file`, `mutants.one_module`, `mutants.manual_run`, `tracey.not_required_check`, `security.no_scan`, `systems.unjustified_heavy`. Weakest: Mutants.

## What is done (local commits, now on origin/v2v-wave-1)

Plugin, from b3644ad (tag v1.2.0):
- Tracey: DRAFT spec `docs/spec/terraarch.md` (18 rules), `r[impl]` / `r[verify]` tags on existing owners and tests, `tools/spec-status.sh` (11 of 18 have owner and test, ratio 0.61).
- Security: DRAFT threat model `docs/security/threat-model.md` (single-tenant, 5 boundaries).
- Coverage: JaCoCo in `tools/assist-test`. Assist tests 51/51. Outline tests 10/10.
- SystemsDesign: `scripts/local-run.sh` and README sections.
- Tycho `mvn -B package` passed.

Accumulator, from 2d48d76 (tag v1.2.0):
- pom: JUnit 5.11 bom, jqwik 1.9.2, jazzer-junit 0.24.0, JaCoCo 0.8.14, PIT 1.19.1. Test scope only.
- Properties: 3 jqwik tests in `ParsePropertiesTest` (valid and invalid generators), all pass.
- Fuzz: `ParseFuzzTest` plus 6 seed inputs. Regression mode passes (7 tests).
- Coverage: `mvn verify` 278/278, JaCoCo 3473/9483 lines (0.366). Combined with unmeasured plugin code, Coverage 4.6.
- Mutants: PIT 5391 mutants, 713 killed (0.132), score 3.0.
- README.md (left `accumulator/readme.txt` in place) and DRAFT heavy-choice record `docs/design/heavy-choices.md`.
- `junit-platform.properties` tries `jazzer.disabled_hooks=com.code_intelligence.jazzer.runtime.TraceCmpHooks`. Jazzer ignores this file.

## Remaining steps (do these, then stop for Nathan)

1. Threat model: the expired Comodo signing certificate is a finding, LOW severity. Add it.
2. Git fetch is used by the plugin. Add boundary B6 with this call path:
   `IndexModuleFile` / `DeepThought` → `DeepReview.deepReview` (about line 134) → Eclipse Job "Fetch module" → `StructureDataModule.indexModuleFromSource` → `GitUtil.clone` (jgit).
   It clones module sources that start with `git::`, `github.com/` or `https://github.com/` into the checkout folder (a plugin preference, outside the workspace). It checks out `?ref=` when one is given. This is a network boundary.
3. Add an OWASP dependency-check (or similar, Java only) to the Maven build. If it needs a network database, run it detached and keep the log. If the scan is a real recorded run, remove cap `security.no_scan`.
4. `backend-terraform/` is **not deployed**. Update `docs/design/heavy-choices.md` so `iac_tool:terraform` is not a live need (mark it legacy, not deployed). Re-check `systems.unjustified_heavy`.
5. Add real accumulator tests on the parse and structure packages. Aim: Mutants ≥ 5 and Coverage ≥ 5, no spike past about 6.5. Re-run PIT.
6. Fix the Jazzer 60 s crash. A 60 s fuzz run must finish clean.
   - Root cause: `ParseState.finishIdentifierTerm` (about lines 1434 and 1446) calls `Arrays.equals(blockIdentiferStack.get(1), …)`. That element can be null. This is valid Java and returns false. It is not a parser bug.
   - The Jazzer 0.24.0 hook `TraceCmpHooks.arraysEquals` sends the null to native `traceMemcmp`. The JVM dies with SIGSEGV in `jni_GetArrayLength`.
   - Failed already: `-DargLine` for `jazzer.disabled_hooks` and for `jazzer.instrumentation_excludes` (they did not reach the test JVM); and `junit-platform.properties` (Jazzer ignores it).
   - Next: set the disabled-hook property in the Surefire `<systemPropertyVariables>` block, so it reaches the test JVM.
   - Or a minimal null guard before `Arrays.equals` in `ParseState`. **Do not change the TrieParser keystroke parse. That parser change needs Nathan's yes first.**
7. `mvn verify` in the accumulator and Tycho `mvn -B package` in the plugin must pass. Then run `docs/v2v/score.sh` and report the new table.
8. Show Nathan the drafts (threat model and the 18 spec rules). Do not merge to main until he approves those drafts and the remaining changes.

## Hard rules

- No Python on Nathan's machines. Java 21, Maven, Tycho, Bash, or Rust only.
- No cloud agents.
- No push, tag, S3 upload, Marketplace edit, or any other publish without Nathan's yes. This branch may already be on origin. Do not merge to main without his yes.
- No force-push. No `--no-verify`. No `git reset --hard`. No deletes without his yes.
- Never read or print keystores, `local-build.sh`, `keystore-ta-build.sh`, `*.p12`, or secrets.
- NEVER remove `editor.jar`.
- Do not change the TrieParser full-file keystroke parse (it runs on every keystroke on the UI thread; this is fixed).
- Old tree `/home/nate/git/terra-architect` is read-only when you are on enoch.
- Eclipse tests run on a private headless Xvfb. Close every Eclipse you start, unless Nathan asked you to launch it on his screen.
- Long steps run detached (`nohup setsid`) with logs and a progress file, because the network may drop.
- Build must stay green.
- Do not add module header comments that push SubsystemsDesign from 6.0 to 7.9 (a spike).

## Nathan already answered (apply these)

- Expired Comodo cert = finding, LOW.
- `backend-terraform/` is not deployed.
- He wants the drafts shown before merge to main.
- Test-scope library changes still need his confirmation: JUnit 5.0.1 to 5.11.4 (junit-bom), jqwik, jazzer-junit, JaCoCo, PIT.
