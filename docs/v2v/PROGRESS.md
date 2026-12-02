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
