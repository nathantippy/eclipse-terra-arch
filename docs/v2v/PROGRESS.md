# V2V wave 1 — progress (local only, no push)
Started 2026-12-01 14:10 CT. Worktrees: plugin/ (eclipse-terra-arch, branch v2v-wave-1 from b3644ad), acc/ (terraform-accumulator, branch v2v-wave-1 from 2d48d76).
- [ ] acc: pom (JUnit 5.11, jqwik, Jazzer, JaCoCo, PIT)
- 14:01 props1 EXIT=1
- 14:01 props2 EXIT=0
- 14:03 fuzz-regress EXIT=0
- 14:05 fuzz-60s EXIT=1
- 14:06 acc-verify EXIT=0
- 14:09 assist-test EXIT=0
- 14:09 outline-unit EXIT=0
- chain-plugin-tests done
- 14:11 acc-pit EXIT=0
- chain-acc done
- 14:12 fuzz-60s-nojacoco EXIT=1
- 14:14 plugin-package EXIT=0
- chain2 done
- 14:15 fuzz-60s-nohook EXIT=1
- 14:17 fuzz-60s-excl EXIT=1
- 14:25 FINAL. plugin a31c779 (4 V2V commits + evidence), acc a6ea215 (5 commits). Tycho package EXIT=0. score.sh: overall 5.6 D/F. Mutants 3.0 (PIT 13%), Coverage 4.6, Fuzz long run crashes in Jazzer hook (see acc/docs/v2v/README.md). No push.
- 14:44 fuzz-60s-fix EXIT=1

## Wave 1 local run 2026-12-01/02 (CT)

Local only. Nothing pushed. Cells below use the HANDOFF baseline (overall 5.6, tier D/F). Coverage, Mutants, Security, and Fuzz are re-judged. Every other cell stays at that baseline. SubsystemsDesign stays 6: `docs/design/heavy-choices.md` DRAFT 2 is a SystemsDesign record (skill section 9.6). The SubsystemsDesign rubric (section 9.4) is file size and the top-of-file comment. This draft does not change either.

### What landed

Plugin `eclipse-terra-arch`, branch `v2v-wave-1`:

- `56c91af` threat model DRAFT 2. F1, the expired Comodo signing certificate, severity LOW (Nathan, 2026-12-01). Boundary B6, git fetch of module sources.
- `e549d68` threat model DRAFT 3. Recorded dependency-check run, scan-scope note, findings F2–F6. The five explanation parts are placeholders for Nathan.
- Tycho `mvn -B package` at `e549d68`, 2026-12-02 00:38–00:40 CT: BUILD SUCCESS, 7 modules, 02:03 min. Only local zips were built. Nothing was uploaded. History: the same command passed at `56c91af` (23:02 min, 7 modules). Later plugin commits are docs only.
- `tools/assist-test`: 51 tests, 2 skipped (`SchemaTest`, no tofu). A skip that hides a failure would apply `cell.skipped_test` (skill section 5, rule 11). These two skips are the missing `tofu` binary. The cap is not applied. The Fuzz cell is re-judged below.

Accumulator `terraform-accumulator`, branch `v2v-wave-1`:

- `6e5ed2c` opt-in OWASP dependency-check-maven 12.2.2, profile `dependency-check`, `failBuildOnCVSS` 7.
- Recorded run 2026-12-01 23:54 CT. Command: `cd accumulator; mvn -B -Pdependency-check verify -DskipTests`. BUILD FAILURE at the CVSS 7 gate. The jars are h2 1.3.168, jackson-databind 2.10.5.1, netty-transport 4.1.53.Final, jgit 5.9.0.202009080501-r, and plexus-utils 2.0.6. Two counts of “CVEs at 7.0 or more”, and they are not the same count:
  - `docs/security/threat-model.md` (Dependency scan) says 58. It uses one printed score per CVE: the CVSS v4 base score when a v4 score exists, otherwise the CVSS v3 base score. Per jar that is h2 3, jackson-databind 6, netty-transport 45, jgit 1, plexus-utils 3. The same section says the Maven log and the CSV agree on those 58 ids and those scores. CVE-2026-50193 is called out there as High under CVSS v3 at 7.5, while the tool prints 6.3 under CVSS v4, so that printed score is under the gate.
  - `terraform-accumulator` `docs/v2v/dependency-check-summary.txt` says 65. It counts each CVE by its highest CVSS score. Per jar that is h2 3, jackson-databind 7, netty-transport 51, jgit 1, plexus-utils 3. The same file says the log prints one score per CVE, the newest one, so a few of those 65 print below 7.0, and counting by the highest score puts them back in the 65. The extra jackson id in that file is CVE-2026-50193. The other six of the seven-id gap are in the netty 51 versus the threat model’s 45. This file also says the CSV has 93 CVE rows (65 at 7.0 or higher by the highest-score count, plus 28 below).
  - Neither count is dropped. The build fails the CVSS 7 gate on either reading. The threat model says none of these jars are inside `terraform-parser.jar`. That scope note is still DRAFT.
- `381b726` heavy-choices DRAFT 2. `iac_tool:terraform` is marked LEGACY, not deployed, with `Measured need: 44`. The same file says `no_local_run` still matches the section 9.6 command and has no `Heavy choice:` record.
- Tests: `daf0312` (37), `113d19c` (119), `1042feb` (40). The `1042feb` `mvn -B verify` (accumulator `docs/v2v/verify-summary.txt`, corpus set aside): 286 tests, 0 failures. JaCoCo accumulator lines 5597/9483 = 0.590214 (`docs/v2v/jacoco-1042feb.csv` in that repo). The same tree before those tests, in this run, was 3241/9483 = 0.341769. HANDOFF had recorded 3473/9483 = 0.366234.
- PIT (`acc-pit-final.log` statistics): 5392 mutants, 2474 killed including timed out. 2474/5392 = 0.458828. HANDOFF baseline was 5391 mutants, 713 killed (0.132), cell 3.0. This run’s earlier rounds were 0.353 then this 0.459 figure.
- Step 6 is done. No parser change. Accumulator commit `2ff5b1e` adds Maven profile `jazzer-fuzz`. `accumulator/pom.xml` activates that profile only when `JAZZER_FUZZ` is set, and its Surefire `systemPropertyVariables` sets `jazzer.trace` to `cov:div:indir:native`. The profile comment states the reason: `disabled_hooks` only drops sanitizer hooks; `TraceCmpHooks` is loaded from `trace=cmp` (the default `all`) and is applied on the full instrumentation path. So the earlier `disabled_hooks` attempt never removed that hook. Its `hs_err` still shows `TraceCmpHooks.arraysEquals`. That failed attempt is the note in accumulator `docs/v2v/fuzz-last-line.txt` (cov 1320 on the 2026-12-01 22:12 CT line). A 60 s run on 2026-12-02 00:46–00:48 CT finished clean: Done 151906 runs in 61 s, cov 1484, no crash, BUILD SUCCESS. Trade-off: compare tracing is off while fuzzing. `ParseState` and `TrieParser` are untouched. The null guard is not needed for step 6.
- Step 7: accumulator `mvn -B verify` on 2026-12-02 00:51 CT: 923 tests (286 committed, from accumulator `docs/v2v/verify-summary.txt` at `1042feb`, plus 637 inputs from the local git-ignored fuzz corpus), 0 failures, BUILD SUCCESS. Evidence: accumulator commit `47987b8`. The plugin Tycho package run is the `e549d68` line above.
- Step 8 has not started. The drafts wait for Nathan.

### Coverage

Skill section 9.7: `2.0 + 7.6 × ratio`, then round half up to one decimal (section 5, rule 5).

Accumulator-only, on the ratio in accumulator `docs/v2v/verify-summary.txt` and `docs/v2v/jacoco-1042feb.csv` (5597/9483 = 0.590):

`2.0 + 7.6 × 0.590 = 6.484` → **6.5**.

The unrounded count 5597/9483 = 0.590214 gives `2.0 + 7.6 × 0.590214 = 6.485627` → **6.5**. Same cell.

HANDOFF’s combined reading, worked from the numbers HANDOFF printed:

- HANDOFF accumulator ratio 3473/9483 = 0.366234 gives `2.0 + 7.6 × 0.366234 = 4.783381` → 4.8.
- HANDOFF published the cell **4.6**. That cell is the same formula at ratio `(4.6 − 2.0) / 7.6 = 0.342105`.
- Holding covered lines at 3473, the uncovered-line addend that lands on that ratio is `3473 / 0.342105 − 9483 = 668.85` lines.
- The same addend on the new count: `5597 / (9483 + 668.85) = 0.551328`, and `2.0 + 7.6 × 0.551328 = 6.190095` → **6.2**.

That addend is not a measured plugin line count. The only plugin JaCoCo number on record is the assist package, 1232/1360 (`docs/v2v/logs-summary.txt`). Folding those lines in raises the old ratio: `(3473 + 1232) / (9483 + 1360) = 0.433921` → 5.3, which is not the published 4.6. So the assist report is not the adjustment HANDOFF used.

This run’s pre-change JaCoCo is 3241/9483 = 0.341769. `2.0 + 7.6 × 0.341769 = 4.597448` → **4.6**. That matches the recorded baseline cell with no added lines. The same 669-line addend on 3241 scores 4.4, so it does not reproduce the recorded cell on the measurement this wave actually took.

**Cell used: 6.5.** It is the section 9.7 formula on 5597/9483. Applied to this run’s baseline, 3241/9483, that same formula is the recorded 4.6 cell. The HANDOFF combined addend (6.2) is the other candidate. The `score.sh` after run below uses 6.5. The same command with Coverage=6.2 is pasted after it. With Fuzz at 7, both commands print overall 6.0.

### Mutants

Skill section 9.8: ratio is killed (here including timed out, as PIT’s “Killed 2474” and the wave notes both count them) over reachable. No non-viable mutants in that summary. `2.0 + 7.6 × 0.459 = 5.4884` → **5.5**. The exact fraction `2474/5392 = 0.458828` gives `2.0 + 7.6 × 0.458828 = 5.487092` → **5.5**.

`mutants.one_module` and `mutants.manual_run` still apply. Neither pulls 5.5 down (caps are 6.0 and 9.5). The run finished (5392 generated), so `mutants.partial_run` is not added.

### Fuzz

HANDOFF scored this cell **6** with the note “long run still crashes”. The 60 s run on 2026-12-02 00:46–00:48 CT finished (Done 151906 runs in 61 s, cov 1484, BUILD SUCCESS). Skill section 5 rule 8: Fuzz uses the table anchors, so the cell is not a number between rows. HANDOFF says grow slowly and no spikes. The rise is one row, from 6.0 to 7.0. Rows 8.0 and 9.0 fail, so the cell does not jump there. HANDOFF step 5’s “no spike past about 6.5” is the aim for Mutants and Coverage, not this cell.

Rubric lines used (skill section 9.10):

| Score | Checks (all yes) |
|-------|------------------|
| 8.0 | All 7.0 checks. `Ck = 1`. `Qr = 1`. |
| 7.0 | `It / I = 1.0`. |
| 6.0 | `It ≥ 1`. |

Counts from the same section: `I` / `It` are public byte inputs from the kind list, and those with a target that counts. `Ck` is 1 when a corpus folder holds a file. `Qr` is 1 when the run is a required check or a scheduled job. `Gd` (coverage feedback) is a 9.0 check, and 9.0 includes every 8.0 check.

- 6.0 is yes. `It ≥ 1`. `docs/v2v/HANDOFF.md` names `ParseFuzzTest`. `docs/security/threat-model.md` boundary B3 names that test for parser file bytes (“Any bytes”).
- 7.0 is yes. `I = 1`, `It = 1`, so `It / I = 1.0`. The public byte input this evidence names is the library parser’s file bytes (B3). Data files (`.tf`, `.tofu`, `.tfvars`) are those same bytes, not a second input. `ParseFuzzTest` is the target that counts. The finished 60 s run is the recorded run (section 5 rule 7) that removes the HANDOFF crash note.
- 8.0 is no. `Ck = 1`: HANDOFF records 6 seed inputs, and the 00:51 CT verify ran 637 more inputs from the local git-ignored fuzz corpus. `Qr = 0`: `accumulator/pom.xml` profile `jazzer-fuzz` is active only when `JAZZER_FUZZ` is set. It is not a required check and not a scheduled job. One failing check fails the row.
- 9.0 is no because it includes 8.0. The clean run does show `Gd = 1` (cov 1484, and `jazzer.trace` includes `cov`; the earlier crash line in `fuzz-last-line.txt` was cov 1320). That check cannot raise the cell while `Qr` is 0.

**Cell used: 7.0.**

### Security

Row score from section 9.3 is **6.0**. The model at `e549d68` has six boundaries (B1–B6). The 7.0 row also needs `He = H`. `H` is the open High and Critical findings: F2, F3, F4, F5, F6, so `H = 5`. F1 is LOW and stays out of `H`. `He` counts only those with all five explanation parts and a date that has not passed.

The five parts (section 9.3) are: what it is, why the fix waits and what ends the wait, the control while it is open, the person who owns the risk, and a date after which it is not accepted. In `docs/security/threat-model.md`, F2–F6 say those parts are placeholders, not answers. “Why the fix waits” is “Nathan to say.” “Control while open” is “Nathan to name it.” “Accept-until” is “Nathan to set.” Those parts are absent, so `He = 0`. The 7.0 row fails.

`security.open_finding` applies for that reason: an open High or Critical lacks a part of the written explanation. The cap pulls Security to **5.9**. `score.sh` is given the row score 6 and the cap id, and the script applies the cap.

`security.no_scan` does not apply. A recorded dependency-check run supports the threat model. The build failed the CVSS 7 gate on purpose. A failing scan is still a scan. The 58-versus-65 count above does not change this row: both files record the same run and the same gate failure.

`security.expired_finding` does not apply. No accept-until date is set, so no such date has passed. The missing date is the open-finding cap.

`security.no_isolation_test` does not apply. The model declares single-tenant with a reason, so `Ti` is not applicable (section 9.3).

The 3.0-first row does not apply. The model and the audit both parse. The scan-scope section says the five jars are not in the shipped `terraform-parser.jar`. That reading is still DRAFT for Nathan.

### SystemsDesign cap

`systems.unjustified_heavy` stays. `iac_tool:terraform` has `Heavy choice:` and `Measured need: 44`, and DRAFT 2 marks it legacy, not deployed. `no_local_run` still fires, and the draft has no measured-need record for it (skill section 9.6). The SystemsDesign cell stays 5.

### Cells passed to score.sh

| Cell | Before | After (row passed in) |
|---|---|---|
| Tracey | 6.1 | 6.1 |
| Spec | 6 | 6 |
| Security | 6 | 6, then `security.open_finding` → 5.9 |
| SubsystemsDesign | 6 | 6 |
| Properties | 6 | 6 |
| SystemsDesign | 5 | 5 |
| Coverage | 4.6 | 6.5 |
| Mutants | 3.0 | 5.5 |
| DeliveryPipeline | 6 | 6 |
| Fuzz | 6 | 7 |

### score.sh before

Command:

```
docs/v2v/score.sh Tracey=6.1 Spec=6 Security=6 SubsystemsDesign=6 Properties=6 SystemsDesign=5 Coverage=4.6 Mutants=3.0 DeliveryPipeline=6 Fuzz=6 subsystems.module_comment_none subsystems.hard_file mutants.one_module mutants.manual_run tracey.not_required_check security.no_scan systems.unjustified_heavy
```

Output:

```
Overall: 5.6
Tier: D/F
Caps: subsystems.module_comment_none (SubsystemsDesign at most 6.0); subsystems.hard_file (SubsystemsDesign at most 7.9); mutants.one_module (Mutants at most 6.0); mutants.manual_run (Mutants at most 9.5); tracey.not_required_check (Tracey at most 9.4); security.no_scan (Security at most 7.9); systems.unjustified_heavy (Overall at most 8.9); overall.dead_cell (Overall at most 5.9); tier.unbalanced (No S): Mutants
Weakest: Mutants (a raise lifts the overall by up to 0.5)
Action: work
```

### score.sh after

Command:

```
docs/v2v/score.sh Tracey=6.1 Spec=6 Security=6 SubsystemsDesign=6 Properties=6 SystemsDesign=5 Coverage=6.5 Mutants=5.5 DeliveryPipeline=6 Fuzz=7 subsystems.module_comment_none subsystems.hard_file mutants.one_module mutants.manual_run tracey.not_required_check security.open_finding systems.unjustified_heavy
```

Output:

```
Overall: 6.0
Tier: D/F
Caps: subsystems.module_comment_none (SubsystemsDesign at most 6.0); subsystems.hard_file (SubsystemsDesign at most 7.9); mutants.one_module (Mutants at most 6.0); mutants.manual_run (Mutants at most 9.5); tracey.not_required_check (Tracey at most 9.4); security.open_finding (Security at most 5.9); systems.unjustified_heavy (Overall at most 8.9); overall.low_cell (Overall at most 7.9)
Weakest: Tracey (a raise lifts the overall by up to 0.5)
Action: work
```

This after run uses Coverage **6.5** and Fuzz **7**. Overall moves from 5.6 to 6.0. Tier stays D/F. `overall.dead_cell` drops because Mutants is 5.5, Coverage is 6.5, and Fuzz is 7, all above 4.0. `overall.low_cell` applies because several cells stay below 7.0.

### score.sh after, Coverage 6.2 candidate

Same cells and caps, with the HANDOFF combined addend (Coverage=6.2) in place of 6.5. Overall is also 6.0. The cell choice between 6.5 and 6.2 does not change the printed overall.

Command:

```
docs/v2v/score.sh Tracey=6.1 Spec=6 Security=6 SubsystemsDesign=6 Properties=6 SystemsDesign=5 Coverage=6.2 Mutants=5.5 DeliveryPipeline=6 Fuzz=7 subsystems.module_comment_none subsystems.hard_file mutants.one_module mutants.manual_run tracey.not_required_check security.open_finding systems.unjustified_heavy
```

Output:

```
Overall: 6.0
Tier: D/F
Caps: subsystems.module_comment_none (SubsystemsDesign at most 6.0); subsystems.hard_file (SubsystemsDesign at most 7.9); mutants.one_module (Mutants at most 6.0); mutants.manual_run (Mutants at most 9.5); tracey.not_required_check (Tracey at most 9.4); security.open_finding (Security at most 5.9); systems.unjustified_heavy (Overall at most 8.9); overall.low_cell (Overall at most 7.9)
Weakest: Tracey (a raise lifts the overall by up to 0.5)
Action: work
```

### Decisions waiting on Nathan

1. Approve or mark up threat model DRAFT 3 (`e549d68`): each boundary, each control, and the four stakeholder lines.
2. Scan scope: the whole accumulator build, or only jars inside `terraform-parser.jar`. The draft says h2, jackson-databind, netty-transport, jgit 5.9.0, and plexus-utils are not in that jar. Nathan confirms or strikes that.
3. F2–F6, one decision per jar (upgrade, remove, or accept): fill the real five parts, including the control and the accept-until date. The placeholders are why `security.open_finding` is on.
4. A free NVD API key for the dependency-check data update, yes or no. The recorded run had no key and spent about 29 minutes on the NVD update.
5. Confirm the `trace=cov:div:indir:native` trade-off is acceptable. Compare tracing is off while fuzzing. Step 6 is done without a parser change.
6. Heavy-choices DRAFT 2 (`381b726`): confirm the legacy wording. For `no_local_run`, say whether it is a real gap, and if so whether the fix is a README line the section 9.6 pattern matches, or a `Heavy choice:` record with a measured need.
7. The 18 spec rules in `docs/spec/terraarch.md`, still DRAFT. Step 8 has not started. No merge to main until Nathan approves the drafts.
8. Confirm the test-scope libraries already on the branch: JUnit 5.11 bom, jqwik, jazzer-junit, JaCoCo, PIT. HANDOFF still lists that confirmation as open.

## Tracey round 2026-12-02 (CT)

Local only. Nothing pushed. No commit was written in this round. This section records what `60f7226` did to the Tracey cell, re-runs the Tracey formula, and re-runs `docs/v2v/score.sh` with only the Tracey cell changed.

### What `60f7226` added

`60f7226` adds `tools/rename-test/`: 9 headless JUnit 4 tests on Java 21. "Headless" means no Eclipse workbench and no display. The run needs only the cached jars in `~/.m2` and `terra-arch/lib/terraform-parser.jar`.

I ran `tools/rename-test/run-unit-tests.sh`. Last lines:

```
JUnit version 4.13.2
.........
Time: 0.227

OK (9 tests)
```

Tag counts, from `rg -n 'r\[verify' tools/rename-test/unit/`:

| Rule | Tagged test methods | Where |
|---|---|---|
| `rename.references` | 5 | `RenameReferencesTest.java:56, 68, 106, 121, 155` |
| `rename.batch` | 3 | `RenameBatchTest.java:206, 214, 225` |

`RenameReferencesTest.java` holds 6 `@Test` methods. The sixth, `missingNameChangesNothing()` at line 196, has no tag, because the rule says nothing about a missing name.

**What the tests really run.** `run-unit-tests.sh` lines 16 to 18 compile three product classes into the test classpath:

- `terra-arch/src/main/java/net/terraarch/refactor/rename/FileChangeVisitor.java`
- `terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRequests.java`
- `terra-arch/src/main/java/net/terraarch/refactor/rename/RenameFieldGatherParse.java`

Each test tokenizes a file with `ParseBuffer.tokenizeDocument`, applies the gathered offset edits from the end of the file, and asserts the result text. So the tests do run the real gather code that owns the rule, and they assert the effect (the edited text), not a copy of the source. That makes them behavior tests under skill section 2: they run the owner and assert its effect.

**What the tests do not run.** `run-unit-tests.sh` does not compile these two files, and no test names them:

- `RenameRefactor.createChange` (`RenameRefactor.java:112`, owner tag `r[impl rename.references]` at line 111)
- `RenameRefactorBatch.createChange` (`RenameRefactorBatch.java:69`, owner tag `r[impl rename.batch]` at line 68)

"LTK" means the Eclipse Language Toolkit (`org.eclipse.ltk.core.refactoring`). `createChange` builds an LTK `Change` and walks the workspace folder for files. Both steps need a running Eclipse workspace. So the tagged tests prove the offset decision on one file, but not the folder walk and not the LTK hand-off.

**Mutation check.** A mutation check by review was done after the hardening, with two changes: a prefix match in the usage and definition guards, and a wrong request list. Both changes were caught. This is a review check, not a kept mutation log at the commit id, so it is not evidence for the Mutants cell and it does not move Mutants.

**Module rename is not tested.** This is a product defect, not a gap in the tests:

- `RenameRequests.addModuleReplacement` (`RenameRequests.java:62-64`) calls `moduleReq.add(new Replacement(null, oldText, newText))`. The namespace field is `null`.
- `RenameFieldGatherParse.usageModule` (`RenameFieldGatherParse.java:40-44`) calls `resource.isEqual(r.namespace)` with that `null`.
- `AppendableBuilderReader.isEqual` then throws `NullPointerException`.

A module rename test would fail on this defect. The code is unchanged in this round and is for Nathan. Data source alias and provider alias renames do run, because those calls pass a block name, not `null`.

### tools/spec-status.sh now

Command: `bash tools/spec-status.sh`. Last 3 lines:

```
rules=18 implemented=18 verified=13 owner_and_test=13 ratio=0.72
plugin=60f7226 accumulator=af92f63
Next action: add an owner or a behavior test for each rule that is not ok.
```

Before this round the line was `rules=18 implemented=18 verified=11 owner_and_test=11 ratio=0.61` (kept in `docs/v2v/spec-status-at-commit.txt:19` and `docs/v2v/HANDOFF.md:39`). The two added rules are `rename.references` and `rename.batch`. They were `no-test` before, because nothing carried `r[verify]` for them.

`verified` is 13 and `owner_and_test` is 13. The rule for this cell uses "a rule with an owner and a behavior test", so the count is 13 of 18.

### Tracey formula (skill section 9.1)

The ratio is rules with an owner and a behavior test, divided by rules, at the weakest spec group. There is one spec file, `docs/spec/terraarch.md`, so that file is the one group and the overall count is the group count.

The row is the `formula` row. Below 0.9 the score is `2.0 + 6.0 × ratio / 0.9`, at most 7.9.

**Before, 11 / 18:**

- `11 / 18 = 0.6111`
- `6.0 × 0.6111 = 3.6667`
- `3.6667 / 0.9 = 4.0741`
- `2.0 + 4.0741 = 6.0741`, rounds half up to one decimal: **6.1**. It is below the 7.9 limit, so the limit does not bind.

`6.1` matches the value already in the earlier Wave 1 section, so the earlier run was correct.

**After, 13 / 18:**

- `13 / 18 = 0.7222`
- `6.0 × 0.7222 = 4.3333`
- `4.3333 / 0.9 = 4.8148`
- `2.0 + 4.8148 = 6.8148`, rounds half up to one decimal: **6.8**. It is below the 7.9 limit, so the limit does not bind.

**What 18 / 18 would give:**

- Ratio `1.0` is at or above 0.9, so the other branch applies: `8.0 + 16.0 × (1.0 − 0.9) = 8.0 + 1.6 = 9.6`.
- The `tracey.not_required_check` cap then pulls it to **9.4**. I confirmed this with `score.sh` at `Tracey=9.6`: the output is identical to `Tracey=9.4`, because the cap sets the cell to 9.4 before the overall is computed.
- The 10.0 row also needs a kept delete-owner log, where one `r[impl]` tag is deleted in a scratch copy and `tracey query status` then fails. No such log exists at this commit. So 18 / 18 gives 9.4, not 10.0.

**Which caps still bind at 18 / 18:**

1. `tracey.not_required_check` (Tracey at most 9.4). This binds. `.github/workflows/maven.yml` has two steps only: "Build with Maven" (`mvn -B package --file pom.xml`) and "Update dependency graph". `rg -n 'tracey|spec-status' .github/workflows/` returns nothing. So the mapping does not run as a required check. I did not edit the workflow. Adding the step is a Nathan decision, because it changes what blocks a merge to `main`.
2. `tracey.text_verify` (Tracey at most 9.4). This does not bind now. The section 9.1 scan `grep -rl 'r\[verify' . | while ... read_to_string|include_str!|Files.readString` prints nothing. It is a trap for the `editor.file-types` rule: a "test" that reads `plugin.xml` as text and compares strings would fire this cap. See below.
3. `tracey.language_owner` (Tracey at most 7.9) and `tracey.duplicate_id` (Tracey at most 5.0): neither applies. All 18 rules have an owner, and `spec-status.sh` exits 0 on load with no duplicate id.

`Tracey` is not a hard cell. It has no entry in the `OVERALL_CAPS` list, so no other cell changes when Tracey changes.

### The 5 rules with no test, and the extraction each one needs

These five stay `no-test` after `60f7226`:

| Rule | Owner | Lines |
|---|---|---|
| `editor.file-types` | `terra-arch/plugin.xml` | content-type at lines 16-24 |
| `editor.markers` | `index/DynamicMarkerSet.java` | 239 |
| `quickfix.versions` | `quickfix/QuickFixerProviderVersion.java`, `quickfix/QuickFixerTerraformVersion.java` | 214, 118 |
| `menu.jump-to-def` | `menu/JumpToDef.java` | 312 |
| `outline.view` | `outline/TerraArchOutlineView.java` | 416 |

Say it plainly: **the logic of all five sits inside Eclipse UI types.** `editor.markers` needs `IFile`, `IMarker` and `Display.getDefault().asyncExec`. `quickfix.versions` needs `IMarker`, `IWorkspaceRoot`, `PlatformUI.getWorkbench()` and `IDocument`. `menu.jump-to-def` needs `ExecutionEvent`, `ITextEditor` and `IDE.openEditor`. `outline.view` needs `TreeViewer`, `Page` and `IWorkbenchPage`. A plain JUnit 4 test cannot construct any of these, so as the code stands today no headless test is possible.

A headless test needs a small pure-function extraction in product code first. "Pure function" means a static method that takes plain values and returns plain values, with no Eclipse object in the signature and no display. **That extraction is a change to product code, so it needs Nathan's yes.**

There is a precedent in this repo, and it is the shape to copy: `net.terraarch.outline.OutlinePathMarks`. Its class comment says it has "no SWT code, so it is easy to unit test", and `tools/outline-test/unit/OutlinePathMarksTest.java` tests it. Note that `outline.path-marks` is the rule that is `ok`, and it became `ok` this way. So the pattern is proven here.

The extraction for each rule, written as input to output:

1. **`editor.markers`** — extract from `DynamicMarkerSet.recordNewMarks`.
   - Input: `byte[] data`, the `DocumentTokenMap` from the parse, and `boolean parsedToEnd`. No `IFile`.
   - Output: `List<MarkerSpec>`, where `MarkerSpec` is `{String message, int charStart, int charStop, int lineNumber}`.
   - Today the method calls `newMarker` directly at three places: line 173 (each token error), lines 191-194 (the synthetic "Syntax error after this point" marker when the parse stops early with no visible error), and lines 209-212 (each looped segment). Those three calls become three `specs.add(...)`. `newMarker` then reads the list.
   - The test asserts three cases: a valid file gives an empty list; a file with an unclosed brace gives one spec with the token error and the right line; a file with an extra `}` gives the synthetic spec at the stop position.
   - Why it is a real behavior test: the line number, the offsets and the "no visible error, so add one" decision are all inside the extracted method.

2. **`quickfix.versions`** — extract from `QuickFixerTerraformVersion.run` and `QuickFixerProviderVersion.run`.
   - Input: `String body`, `String provider` (`null` for the Terraform version fix), `String version`, `boolean useNew`.
   - Output: `Edit {int offset, int length, String newText}`.
   - Both `run` methods already compute exactly this shape, then call `doc.replace(offset, length, newText)`. The find of `"terraform {\n"` and `"required_providers {\n"` and the four branch bodies move into the static method; `doc.replace` stays in `run`.
   - The test asserts the four branches for each fix: no `terraform` block; `terraform` block with no `required_providers`; `terraform` block with `required_providers`; and the old version-12 style. It also asserts the v12 versus v13 provider syntax, which is the `useNew` flag.
   - This is the strongest of the five, because the whole decision is string surgery and nothing else.

3. **`menu.jump-to-def`** — two extractions from `JumpToDef`.
   - First, `isFirstPart(byte[], int)` (line 168) and `moveToSecondPart(byte[], int)` (line 210) are already pure and already take and return only plain values. They are `private` and non-static. Change them to `static` with package visibility. The test asserts the sloppy-selection cases: a cursor on `var` in `var.x`, a cursor inside `data.x`, and an identifier that merely ends in "data".
   - Second, extract the lookup: input `StructureDataModule module`, `byte[] body`, `int cursorPosition`, `boolean collectDefinitions`; output `Hit {String filePath, int start, int length}` or `null`. This runs `GatherInBoundProposals` plus `StructureDataFile.lookupDef`, which is exactly what `execute` does at lines 95-121, and stops before `selectPositionInEditor`.
   - The editor call is left untested, and that is honest: the rule's "It selects the declaration" half needs the editor. The test proves the "opens the file that declares the name" half and the offsets that are selected.

4. **`outline.view`** — extract from `TerraArchOutlineView`.
   - Input: `StructureDataModule module`.
   - Output: `List<Row>`, where `Row` is `{String label, int depth, int blockStart, int blockEnd}`.
   - Today the tree content comes from `ContentProviderTopDown(imf.module)` set at line 216. The extraction builds the same rows from the module without a `TreeViewer`.
   - Second small extraction for the selection half: input `OutlineNode node`; output `{int start, int length, boolean enabled}`, which is the three values `selectPositionInEditor` reads at lines 407-409 (`itemLength()`, `itemStart()`, `editorOffsetPosition >= 0`).
   - The test asserts the row list for a two-block file, and that selecting the second row gives the second block's offsets.

5. **`editor.file-types`** — no extraction is possible, and this one cannot be fixed headless at all.
   - The owner is `terra-arch/plugin.xml` lines 16-24, a declarative `org.eclipse.core.contenttype.contentTypes` extension. There is no Java to extract. `rg -rn 'tfvars|tftest' --glob '!*.md'` finds no Java file that lists the extensions.
   - The only machine proof is a test in a running Eclipse: `Platform.getContentTypeManager()` then `getContentType("terraarch.tf")` and check the extensions and file patterns it returns. That is a UI or plugin test, not headless.
   - A "test" that reads `plugin.xml` as text and compares strings is **not** a behavior test (skill section 2), and it would fire `tracey.text_verify` and hold Tracey at 9.4. Do not take that route.
   - So the honest options for this rule are: a plugin test in a running workbench, or a declaration by Nathan that this cell keeps one rule proved by a workbench test. The count would then be 17 of 18 for headless purposes.

One consequence to note for Nathan: when a pure function moves out of the Eclipse class, the `r[impl ...]` tag may have to move with it, because the tag marks the code that does the work. For `editor.markers` and `quickfix.versions` the tag would go on the new static method. `spec-status.sh` finds the owner by `grep -rlF 'r[impl <id>]'`, so it still finds one file either way, and the count does not change.

### score.sh, before and after (only the Tracey cell changes)

Both commands use the "after" cells of the earlier Wave 1 section, with the same cap ids. Security is 6 with cap `security.open_finding`, Coverage 6.5, Mutants 5.5, Fuzz 7. Only Tracey changes between the two runs.

**Before, Tracey 6.1 (11 of 18):**

```
docs/v2v/score.sh Tracey=6.1 Spec=6 Security=6 SubsystemsDesign=6 Properties=6 SystemsDesign=5 Coverage=6.5 Mutants=5.5 DeliveryPipeline=6 Fuzz=7 subsystems.module_comment_none subsystems.hard_file mutants.one_module mutants.manual_run tracey.not_required_check security.open_finding systems.unjustified_heavy
```

```
Overall: 6.0
Tier: D/F
Caps: subsystems.module_comment_none (SubsystemsDesign at most 6.0); subsystems.hard_file (SubsystemsDesign at most 7.9); mutants.one_module (Mutants at most 6.0); mutants.manual_run (Mutants at most 9.5); tracey.not_required_check (Tracey at most 9.4); security.open_finding (Security at most 5.9); systems.unjustified_heavy (Overall at most 8.9); overall.low_cell (Overall at most 7.9)
Weakest: Tracey (a raise lifts the overall by up to 0.5)
Action: work
```

**After, Tracey 6.8 (13 of 18):**

```
docs/v2v/score.sh Tracey=6.8 Spec=6 Security=6 SubsystemsDesign=6 Properties=6 SystemsDesign=5 Coverage=6.5 Mutants=5.5 DeliveryPipeline=6 Fuzz=7 subsystems.module_comment_none subsystems.hard_file mutants.one_module mutants.manual_run tracey.not_required_check security.open_finding systems.unjustified_heavy
```

```
Overall: 6.1
Tier: D/F
Caps: subsystems.module_comment_none (SubsystemsDesign at most 6.0); subsystems.hard_file (SubsystemsDesign at most 7.9); mutants.one_module (Mutants at most 6.0); mutants.manual_run (Mutants at most 9.5); tracey.not_required_check (Tracey at most 9.4); security.open_finding (Security at most 5.9); systems.unjustified_heavy (Overall at most 8.9); overall.low_cell (Overall at most 7.9)
Weakest: Spec (a raise lifts the overall by up to 0.5)
Action: ask human
```

The overall moves from 6.0 to 6.1. Tier stays D/F, and the cap list is word for word the same, because the Tracey cap does not bind at 6.8.

**The change that matters is the weakest cell.** At Tracey 6.1, Tracey was the weakest cell and the action was `work`. At Tracey 6.8, Tracey is no longer the weakest. The weakest is now **Spec**, and Spec is a human cell, so the action is `ask human`. Skill section 3 step 7 says to stop working Tracey when it is no longer the weakest. So more Tracey work is not the next step. The next step is one question about Spec to Nathan.

Sanity check on the arithmetic: the Tracey gain is `14 × (6.8 − 6.1) = 9.8` points of tenths, which is `9.8 / 100 = 0.098`, and `6.0 + 0.098` rounds half up to 6.1. That matches the script.

**Caveat, stated plainly:** `60f7226` is the commit that made the two rules `ok`, and it is the commit this round is scored at for Tracey. The other cells are the earlier Wave 1 numbers and are not re-judged here. Under skill section 5 rule 7 those are stale runs and the report carries `tier.stale_commit`. This section changes no cell other than Tracey.

### Decisions waiting on Nathan (new in this round)

9. Approve a pure-function extraction in product code for `editor.markers`, `quickfix.versions`, `menu.jump-to-def`, and `outline.view`, to make them headless-testable. The extraction shape for each is named above, and `OutlinePathMarks` is the precedent already in this repo.
10. For `editor.file-types`: accept a workbench test, or accept that this one rule cannot have a headless behavior test. Do not sign off a text-reading test, because it fires `tracey.text_verify` and gains nothing.
11. Add a spec-status or Tracey step to `.github/workflows/maven.yml` as a required check. This lifts `tracey.not_required_check` and is worth 0.2 on Tracey at 18 of 18 (9.6 becomes allowed), but it changes what blocks a merge to `main`. Not edited in this round.
12. The module rename defect: `RenameRequests.java:62-64` stores a null namespace, and `RenameFieldGatherParse.java:40-44` throws `NullPointerException` on it. `rename.references` and `rename.batch` say "each reference in the module folder", so a module reference is in scope for both rules. Nathan to decide the fix.

## 2026-12-17

Nathan overrode HANDOFF line 85 on 2026-12-17. The top comments from branch v2v-subsys (75 files here, 121 files in terraform-accumulator) are merged.

Nathan accepted the B1 to B6 controls in threat model DRAFT 4 on 2026-12-17. He approved the design records in docs/design on 2026-12-17. He chose to fix the provider quick fix in code for r[quickfix.versions].

The rule texts are still open. The public entry point list is still open.

## 2026-12-17 entry decisions

Nathan confirmed each rejected-choice reason in adr-0001, adr-0002, adr-0003, and adr-0004 on 2026-12-17. He approved the date line in each of those four records.

Nathan approved the no_local_run record on 2026-12-17. The local run he chose is in the section "2026-12-17 local run" below.

Nathan chose option 3 on 2026-12-17. The six public entry points are in `docs/spec/entry-points.md`. This choice closes the open entry point list named above. The rule texts stay DRAFT.

Nathan decided to ship H2 in terraform-parser.jar.

Nathan decided to add a comment-only top comment to ParseState.java. This note does not change that file.

Nathan rejected the H2 ship on 2026-12-17. The parser jar and H2 must stay independent. They have stayed independent for years. The H2 merge was reverted in both repos. eclipse-terra-arch reverted 71d269c. terraform-accumulator reverted 6d5bcb7. terraform-parser.jar is 1075879 bytes again. It has 0 org/h2 entries. The provider version quick fix still has no version list at plugin run time. This stays true until Nathan picks a design that keeps H2 separate.

## 2026-12-17 local run

Nathan chose option (a) on 2026-12-17 for `no_local_run` on terraform-accumulator. The README line is `./scripts/local-run.sh`. The section 9.6 command `grep -cE` on that README printed 1 on 2026-12-17. The heavy choice does not fire. No measured need is needed.

## 2026-12-17 round 7

Plugin 594069c. Accumulator 269f625. Fast score from docs/v2v/SKILL.md sections 5, 7, and 9. Details are in docs/v2v/measure-2026-12-17.md under "Round 7 re-measure".

H2 option B. The parser jar stays free of H2 (1075879 bytes, 0 org/h2 entries). The feature ships OSGi bundle com.h2database 2.5.252. Provider versions come from the local `.terraform.lock.hcl` when that file names the provider. With no lock file, the provider marker still names no version.

Local run option (a) holds. Both README files match `./scripts/local-run.sh`. The heavy-choice id `no_local_run` does not fire. No section 9.6 id fires for the H2 bundle or for ProviderStoreFile. The H2 store is counted as a hard-to-undo choice with no decision record, so SystemsDesign is 6.0.

score.sh overall 7.3, tier C. Caps: subsystems.module_comment_partial, subsystems.hard_file, mutants.manual_run, tier.stale_commit, overall.low_cell. Weakest: Spec. Action: ask human.

One line per cell: Tracey 9.6. Spec 7.0. Security 7.0. SubsystemsDesign 7.9. Properties 7.0. SystemsDesign 6.0. Coverage 6.5. Mutants 6.9. DeliveryPipeline 6.0. Fuzz 7.0.

Mutants: 6.9. Log line `ratio: 4114/6352 (0.6477)`. Accumulator 5409 mutants (KILLED 3324, SURVIVED 843, NO_COVERAGE 1206, TIMED_OUT 35, RUN_ERROR 1). Assist-test 943 mutants (KILLED 790, SURVIVED 122, NO_COVERAGE 10, TIMED_OUT 21). Both modules finished at 2026-12-17 14:11 CT, accumulator 269f625 and eclipse-terra-arch 594069c. mutants.one_module does not apply. mutants.manual_run applies and does not cut 6.9. mutants.partial_run does not apply. 7.0 needs 66 more kills (4180 of 6352).

## 2026-12-17 round 8

Plugin 99bfe24. Accumulator 3ccfb6a. Fast score from docs/v2v/SKILL.md sections 5, 7, and 9. Details are in docs/v2v/measure-2026-12-17.md under "Round 8 re-measure".

ADR 0005 records the H2 store. Nathan decided Option B on 2026-12-17. Rejected choice 1 quotes his reason. Rejected choice 3 is still proposed. That open line does not remove choice 1. SystemsDesign is 8.0 because Dr / D is 1.0, Fm is 1, and Hj / H is 1.0. There is no memory budget and no rollback section, so the cell is not 9.0.

The rule texts stay DRAFT.

score.sh overall 7.6, tier C. Caps: subsystems.module_comment_partial, subsystems.hard_file, mutants.manual_run, tier.stale_commit. Weakest: Spec. Action: ask human.

One line per cell: Tracey 9.6. Spec 7.0. Security 7.0. SubsystemsDesign 7.9. Properties 7.0. SystemsDesign 8.0. Coverage 7.9. Mutants 7.1. DeliveryPipeline 7.0. Fuzz 7.0.

Mutants: 7.1. Log line `ratio: 4288/6352 (0.6751)`. Accumulator 5409 mutants (KILLED 3498, SURVIVED 823, NO_COVERAGE 1048, TIMED_OUT 39, RUN_ERROR 1). Assist-test 943 mutants (KILLED 790, SURVIVED 122, NO_COVERAGE 10, TIMED_OUT 21). Assist-test finished at 2026-12-17 15:18 CT. mutants.one_module does not apply. mutants.manual_run applies and does not cut 7.1. mutants.partial_run does not apply. The next tenth, 7.2, needs 17 more kills (4305 of 6352).

Coverage is 7.9 from the clean JaCoCo ratio 7363/9518 at accumulator 3ccfb6a. The CSV sum is 235 rows, missed 2155, covered 7363. 2.0 + 7.6 x that ratio rounds half up to 7.9. The run is fresh at the scored commit. DeliveryPipeline is 7.0. The kept fresh-clone log at 99bfe24 has m2 entries before 0 and EXIT=0, so OC is 1. Properties is fresh. The six property classes passed in that same accumulator log. Tracey and Fuzz still use earlier runs. tier.stale_commit still applies. No cell is below 7.0, so overall.low_cell does not apply.

## 2026-12-17 round 9

Plugin d0b09ff. Accumulator f4dae2d. Fast score from docs/v2v/SKILL.md sections 5, 7, and 9. Details are in docs/v2v/measure-2026-12-17.md under "Round 9 re-measure".

The accumulator split puts the eight large source files into same-package helpers. SRC is 78 plugin Java files and 148 accumulator Java files, 226 in total. The size check finds 0 soft files, 0 heavy files, and 0 hard files. 226 of 226 files have a top comment before the package line. The formula is 10.0. subsystems.module_comment_partial does not apply. subsystems.hard_file does not apply.

Coverage is 7.8 from the clean JaCoCo ratio 7534/9843 at accumulator f4dae2d. The CSV sum is 256 rows, missed 2309, covered 7534. 2.0 + 7.6 x that ratio rounds half up to 7.8. The run is fresh at the scored commit. DeliveryPipeline is 7.0. The kept fresh-clone log at d0b09ff has m2 entries before 0 and EXIT=0, so OC is 1. Properties is fresh. The six property classes passed in that same accumulator log. Mutants and Fuzz still use earlier runs. tier.stale_commit still applies. No cell is below 7.0, so overall.low_cell does not apply.

Command:

    docs/v2v/score.sh Tracey=9.6 Spec=7.0 Security=7.0 SubsystemsDesign=10.0 Properties=7.0 SystemsDesign=8.0 Coverage=7.8 Mutants=7.1 DeliveryPipeline=7.0 Fuzz=7.0 mutants.manual_run tier.stale_commit

Output:

    Overall: 7.9
    Tier: C
    Caps: mutants.manual_run (Mutants at most 9.5); tier.stale_commit (No S)
    Weakest: Spec (a raise lifts the overall by up to 0.4)
    Action: ask human

score.sh overall 7.9, tier C. Caps: mutants.manual_run, tier.stale_commit. Weakest: Spec. Action: ask human.

One line per cell: Tracey 9.6. Spec 7.0. Security 7.0. SubsystemsDesign 10.0. Properties 7.0. SystemsDesign 8.0. Coverage 7.8. Mutants 7.1. DeliveryPipeline 7.0. Fuzz 7.0.

Mutants stays 7.1 from r8-mutants.log line `ratio: 4288/6352 (0.6751)`. That run is at 99bfe24 and 3ccfb6a. Fuzz stays 7.0 from the 2026-12-02 log. tier.stale_commit still applies. Tracey is fresh at ratio 1.00. Properties is fresh. The six property classes passed in r9-oc-acc.log (Tests run 9, 7, 4, 1, 12, and 3, Failures 0).

## 2026-12-18 round 10

Plugin 0e0ee77. Accumulator 7b83c46. Fast score from docs/v2v/SKILL.md sections 5, 7, and 9. Details are in docs/v2v/measure-2026-12-17.md under "Round 10 re-measure".

The plugin diff from 96ef25f adds one required workflow step, "Run accumulator property tests". The accumulator diff from f4dae2d adds CodecAndCorpusPropertiesTest, 14 corpus files, and eight coverage tests. NodeProcessorFlow.java changes only the top comment. Commit 7d1669e makes the build-age assertion independent of the UTC build stamp.

Properties is 9.0. C is 27 and Cp / C is 1.0. The machine codec grep on SRC prints nothing, so K is 0 and Kp / K is 1.0. Y is 1 because accumulator/src/test/resources/corpus holds 14 files. G is 1. Z is 1 from maven.yml lines 38 to 39. F is 0, so the cell is not 10.0. properties.fixed_input does not apply. properties.no_invalid_generator does not apply.

Coverage is 8.9 from the clean JaCoCo ratio 8931/9843 at accumulator 7b83c46. The CSV sum is 256 rows, missed 912, covered 8931. 2.0 + 7.6 x that ratio rounds half up to 8.9. The run is fresh at the scored commit. DeliveryPipeline is 7.0. The kept fresh-clone log at 0e0ee77 has m2 entries before 0 and EXIT=0, so OC is 1. Tracey is fresh at ratio 1.00. SubsystemsDesign stays 10.0. SRC is still 78 plugin Java files and 148 accumulator Java files. Soft, heavy, hard, and missing top comments are 0. Mutants and Fuzz still use earlier runs. tier.stale_commit still applies. No cell is below 7.0, so overall.low_cell does not apply.

Command:

    docs/v2v/score.sh Tracey=9.6 Spec=7.0 Security=7.0 SubsystemsDesign=10.0 Properties=9.0 SystemsDesign=8.0 Coverage=8.9 Mutants=7.1 DeliveryPipeline=7.0 Fuzz=7.0 mutants.manual_run tier.stale_commit

Output:

    Overall: 8.2
    Tier: B
    Caps: mutants.manual_run (Mutants at most 9.5); tier.stale_commit (No S)
    Weakest: Spec (a raise lifts the overall by up to 0.4)
    Action: ask human

score.sh overall 8.2, tier B. Caps: mutants.manual_run, tier.stale_commit. Weakest: Spec. Action: ask human.

One line per cell: Tracey 9.6. Spec 7.0. Security 7.0. SubsystemsDesign 10.0. Properties 9.0. SystemsDesign 8.0. Coverage 8.9. Mutants 7.1. DeliveryPipeline 7.0. Fuzz 7.0.

Doubts: the property workflow checks out accumulator master, and origin/master has no *Properties*Test files. The codec grep finds no stems, so K is 0. invalidConstraintText appends ` @`. Mutants and Fuzz still use earlier runs.

## 2026-12-18 round 11

Plugin cc71b55. Accumulator fa3d9ec. Fast score from docs/v2v/SKILL.md sections 5, 7, and 9. Details are in docs/v2v/measure-2026-12-17.md under "Round 11 re-measure".

Round 11 applies the Spec decisions that Nathan approved on 2026-12-18. docs/spec/terraarch.md line 3 is Version 1.3.0, Status APPROVED, approved by Nathan Tippy. The plugin merge takes r11-plugin 58a1ad6. The accumulator merge takes r11-acc 44bb90a. The plugin diff from d1f69a3 adds AssistProposalPath.java, two spec rules, eight entry points, two red-team passes, and the ADR 0005 confirmation. The accumulator diff from 7b83c46 adds the parse.no-size-cap owner tag and ParseSizeCapVerifyTest.

Spec is 10.0. R is 20. STE lint prints R=20 Cl=20. spec-status prints owner_and_test=20 ratio=1.00. Ee / E is 8/8. N is 2 and Nn is 2. P is 2. Cf is 0. Gg / Gt is 10/10. Qd is 0. The version bump is in the same commit as the rule edits, so spec.no_version_bump does not apply.

Tracey is 10.0. Ratio is 1.00. spec-status runs in maven.yml as a required step. The kept delete-owner log prints parse.clean-paint no-owner and ratio=0.95. Earlier rounds kept 9.6 because that log was absent.

Coverage is 8.9 from the clean JaCoCo ratio 8929/9843 at accumulator fa3d9ec. The CSV sum is 256 rows, missed 914, covered 8929. 2.0 + 7.6 x that ratio rounds half up to 8.9. The run is fresh at the scored commit. DeliveryPipeline is 7.0. The kept fresh-clone log at cc71b55 has m2 entries before 0 and EXIT=0, so OC is 1. Properties stays 9.0. The property classes passed in r11-oc-acc.log with Failures 0. SubsystemsDesign stays 10.0. SRC is 79 plugin Java files and 148 accumulator Java files. Soft, heavy, hard, and missing top comments are 0. SystemsDesign stays 8.0. ADR 0005 now records that Nathan confirmed the reason "no new network trust boundary and no license key" on 2026-12-18. The 9.0 row still needs a memory budget and a rollback section. Mutants and Fuzz still use earlier runs. tier.stale_commit still applies. No cell is below 7.0, so overall.low_cell does not apply.

Command:

    docs/v2v/score.sh Tracey=10.0 Spec=10.0 Security=7.0 SubsystemsDesign=10.0 Properties=9.0 SystemsDesign=8.0 Coverage=8.9 Mutants=7.1 DeliveryPipeline=7.0 Fuzz=7.0 mutants.manual_run tier.stale_commit

Output:

    Overall: 8.6
    Tier: B
    Caps: mutants.manual_run (Mutants at most 9.5); tier.stale_commit (No S)
    Weakest: Security (a raise lifts the overall by up to 0.4)
    Action: ask human

score.sh overall 8.6, tier B. Caps: mutants.manual_run, tier.stale_commit. Weakest: Security. Action: ask human.

One line per cell: Tracey 10.0. Spec 10.0. Security 7.0. SubsystemsDesign 10.0. Properties 9.0. SystemsDesign 8.0. Coverage 8.9. Mutants 7.1. DeliveryPipeline 7.0. Fuzz 7.0.

Doubts: the property workflow checks out accumulator master, and origin/master has no *Properties*Test files. AssistProposalPath gives no proposal for a nested block type name inside a block. The rename module folder change has no direct behavior test. The assist-code-only test calls AssistProposalPath.choose. Mutants and Fuzz still use earlier runs. ParseFuzzTest ran 7 tests in this round and 644 in the Round 10 working-tree log.

## 2026-12-18 round 12

Plugin 8d59792. Accumulator 7871921. Fast score from docs/v2v/SKILL.md sections 5, 7, and 9. Details are in docs/v2v/measure-2026-12-17.md under "Round 12 re-measure".

Round 12 applies the Security records that Nathan accepted on 2026-12-18. docs/security/threat-model.md line 3 is Status ACCEPTED, approved by Nathan Tippy. The plugin merge takes r12-plugin 1e496ba. The accumulator merge takes r12-acc 0d07640. The plugin diff from 01059a2 adds BrowserUrlGuard.java, the B5 https guard, five offline boundary tests, SecurityBoundaryWorkbenchTest, and the security docs. The accumulator diff from fa3d9ec adds GitBoundaryTest and StorageTamperIntegrityTest.

Security is 10.0. B is 8. Bc / B is 1.0. Bt is 8. B2 is tested offline by SchemaProbeArgsTest.schemaCommandUsesProvidersSchemaJsonAndTheProbeFolder. That test passed in ~/v2v-logs/r12-assist-test.log with 0 skips. It asserts that the command uses only providers, schema, and -json in the private probe folder. It also asserts that the command never uses init, plan, apply, or the project folder. Bt / B is 1.0. H is 0. A is 1. I is 1. X is 1. Q is 1. St is 1. Td is 1. Sv is 1. The 10.0 row needs Bt / B = 1.0.

Tracey stays 10.0. r12-spec-status.log prints ratio=1.00 at plugin 8d59792 and accumulator 7871921. The kept delete-owner log is r11-delete-owner.log. Spec stays 10.0. Version 1.3.0 is unchanged. Coverage is 8.9 from the clean JaCoCo ratio 8929/9843 at accumulator 7871921. The CSV sum is 256 rows, missed 914, covered 8929. 2.0 + 7.6 x that ratio rounds half up to 8.9. DeliveryPipeline is 7.0. The kept fresh-clone log at 8d59792 has m2 entries before 0 and EXIT=0, so OC is 1. Properties stays 9.0. The seven property classes passed in r12-oc-acc.log with Failures 0. SubsystemsDesign stays 10.0. SRC is 80 plugin Java files and 148 accumulator Java files. Soft, heavy, hard, and missing top comments are 0. SystemsDesign stays 8.0. Mutants and Fuzz still use earlier runs. tier.stale_commit still applies. No cell is below 7.0, so overall.low_cell does not apply.

Command:

    docs/v2v/score.sh Tracey=10.0 Spec=10.0 Security=10.0 SubsystemsDesign=10.0 Properties=9.0 SystemsDesign=8.0 Coverage=8.9 Mutants=7.1 DeliveryPipeline=7.0 Fuzz=7.0 mutants.manual_run tier.stale_commit

Output:

    Overall: 9.0
    Tier: A
    Caps: mutants.manual_run (Mutants at most 9.5); tier.stale_commit (No S)
    Weakest: Mutants (a raise lifts the overall by up to 0.2)
    Action: work

score.sh overall 9.0, tier A. Caps: mutants.manual_run, tier.stale_commit. Weakest: Mutants. Action: work.

One line per cell: Tracey 10.0. Spec 10.0. Security 10.0. SubsystemsDesign 10.0. Properties 9.0. SystemsDesign 8.0. Coverage 8.9. Mutants 7.1. DeliveryPipeline 7.0. Fuzz 7.0.

Doubts: SchemaTest.schemaNeverOpensTheBackendOfTheProject skipped (2 skips in SchemaTest) because tofu and terraform are not installed on this host, so B2 is proved offline by SchemaProbeArgsTest. StorageTamperIntegrityTest overwrites 8,192 bytes, and StorageCache can swallow a JDBC open exception. The OWASP scan is from 2026-12-17 at bfde438. The property workflow checks out accumulator master. AssistProposalPath gives no proposal for a nested block type name inside a block. Mutants and Fuzz still use earlier runs.

## 2026-12-26 round 13

Plugin 392d2fe. Accumulator 982f664. Deep score from docs/v2v/SKILL.md sections 5, 7, and 9. Details are in docs/v2v/measure-2026-12-26.md. Fresh clone proof is in docs/pipeline/fresh-clone-2026-12-26.md.

Round 13 integrates mutation tests, design records, pipeline records, and fuzz work after Round 12. Later changes after Round 12 also include PGP scripts, the MCP spec, ADR 0006, and draft B9. terraform-accumulator v2v-wave-1 fast-forwarded to r13-mut-acc f8cf676 and merged r13-fuzz-acc a8af593. eclipse-terra-arch v2v-wave-1 merged r13-mut-plugin 67df96b, r13-design 25ba343, and r13-pipe b428d6d. Plugin 392d2fe refreshed terraform-parser.jar from accumulator 982f664. The jar has 0 org/h2 entries.

The green gate passed. Accumulator verify ran 1544 tests, 0 failures. Plugin Tycho tests ran 9/9. Headless runners all printed OK. assist-test ran 174 tests, 0 failures, 3 skipped. spec-status printed 20/20 and self_check=ok.

The fresh clone used empty Maven caches for the plugin and the accumulator. Both exited 0. Compact log: docs/pipeline/logs/fresh-clone-2026-12-26.log.

Tracey stays 10.0. Spec stays 10.0 on the 20 r[] rules. Security stays 10.0 on B1 to B8. B9 stays a draft. SubsystemsDesign stays 10.0. SRC is still 80 plugin Java files and 148 accumulator Java files. Properties stays 9.0. SystemsDesign is 9.0 because resource-budgets.md and rollback.md now exist. Coverage is 9.2 from 9331/9860. Mutants is 8.8 from CSV KILLED 6010/6684 at f8cf676 and 67df96b. That count is 5117 + 893. tools/mutants.sh counts only status KILLED. Round 8 used 4288/6352, which is 3498 + 790, status KILLED only. Round 13 mutation work also counted KILLED only. PIT's own log also counts timeouts and the run error. This round does not use that count for the score. DeliveryPipeline is 10.0. OC, RF, PF, and RH are yes. Each maven.yml run step calls one named script. Fuzz primary score is 7.0. The literal scheduled job is a PIPE step on a timer. The Windows task reading gives Fuzz 9.0.

Command:

    docs/v2v/score.sh Tracey=10.0 Spec=10.0 Security=10.0 SubsystemsDesign=10.0 Properties=9.0 SystemsDesign=9.0 Coverage=9.2 Mutants=8.8 DeliveryPipeline=10.0 Fuzz=7.0 mutants.manual_run tier.stale_commit

Output:

    Overall: 9.4
    Tier: A
    Caps: mutants.manual_run (Mutants at most 9.5); tier.stale_commit (No S)
    Weakest: Fuzz (a raise lifts the overall by up to 0.2)
    Action: work

score.sh overall 9.4, tier A. Caps: mutants.manual_run, tier.stale_commit. Weakest: Fuzz. Action: work.

One line per cell: Tracey 10.0. Spec 10.0. Security 10.0. SubsystemsDesign 10.0. Properties 9.0. SystemsDesign 9.0. Coverage 9.2. Mutants 8.8. DeliveryPipeline 10.0. Fuzz 7.0.

If the Windows scheduled task counts, Fuzz is 9.0 and score.sh prints overall 9.6, tier A. S is refused because caps remain.

Doubts: Coverage CSV is from the working tree, not a kept clean-clone CSV. Mutants and Fuzz runs are stale. RegistryJsonFuzzTest long-key overflow remains open. The property workflow still checks out accumulator master. mcp.md describes a server that does not exist. ADR 0006 stays in docs/spec until MCP code lands.
