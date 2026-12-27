---
name: v2v-project-review
description: Scores a project from Vibe to Verified on ten weighted cells and gives one number, one tier letter, the weakest cell, and one next action. Use when you review a project, prepare a release, compare projects, or when the user asks for a V2V score, a quality tier, or a gap list.
disable-model-invocation: true
---

# V2V 2.3 — Vibe to Verified

"Vibe less. Verify more." Version 2.3, rubric v2v-judge/5 (decisions 1 to 26) plus the
2.2 existence floor, 2026-11-15, and the 2.3 declarative coverage rule, 2026-11-29.

**2.3 changelog.** Nathan Tippy approved this change on 2026-11-29. For a
declarative language such as OpenTofu `.tofu`, the Coverage cell uses the
fraction of `resource`, `module`, `variable`, and variable `validation`
blocks in `SRC` exercised by a recorded plan-only mocked test run. The
formula bands are the same as line coverage (`2.0 + 7.6 × ratio`; 10.0
when the ratio is 1.0 and the run is a required check). Coverage still
cannot be declared not applicable. See section 9.7 and
`r[v2v.standard.coverage]`. Rubric `v2v-judge/5` (decision 26).

**2.2 changelog.** A cell is 0.0 only when the capability is completely absent (never
designed, no scripts, targets, or config, and never run). If a system exists and a
stale prior run has usable numbers, score from those numbers with the normal formula
and mark the cell stale (`tier.stale_commit`). 1.0 is only when a system exists but no
usable result can be found at this or any earlier commit. Section 5, rules 7, 8, and 10.

Install: save this file as `.cursor/skills/v2v-project-review/SKILL.md`. Save the one
`bash` block of section 12 as `scripts/v2v/score.sh`, or run it from the block:
`awk '/^```bash$/{f=1;next} /^```$/{f=0} f' SKILL.md > scripts/v2v/score.sh`.
This file is the whole standard. When a script and this file disagree, this file wins.

## 1. Fast score (the default)

A score takes about 1.5 to a few minutes.

1. Pin the commit id.
2. Read the repo. Read the EXISTING results: test logs, coverage output, mutation output,
   fuzz output, and pipeline run logs.
3. Score the ten cells with section 9.
4. Run `scripts/v2v/score.sh` with the ten scores and the cap ids that you found.
5. Give the report block of section 11.

Rules:
- Use read-only commands only: `grep`, `find`, `ls`, `wc`, `git log`, `git diff`, and
  read-only queries such as `tracey query status`.
- Do not clone, build, test, rerun coverage, mutants, or fuzz, or run experiments. Do
  these only when the human asks for a **deep run**.
- Missing evidence scores as missing. Do not make evidence to fill a gap.
- In a table, `\|` is a plain `|`.

## 2. Terms

- **Commit id**: the git commit that you score. All evidence comes from it.
- **Artifact**: a file in the repo at the commit id, or a kept output of a command.
- **Evidence**: one artifact that a check names. A plan, a to-do, or a commit message is
  not evidence.
- **Cell**: one of the ten scored dimensions. Each cell has a weight.
- **Open cell**: a tool or an agent may raise it. **Human cell**: each change starts from
  a human answer (Spec, Security, SystemsDesign, DeliveryPipeline).
- **Judge**: the agent or person that scores. **Machine check**: a yes or no from a
  command output. **Judged check**: a yes or no from the named evidence.
- **Run**: a finished execution of a tool (tests, coverage, mutants, fuzz, properties)
  with its output kept. A **recorded run** is a run whose output is in the repo, in a
  pipeline log, or in a kept file, with its commit id.
- **Stale run**: a finished run at another commit id (section 5, rule 7).
- **Pipeline file** (`PIPE`): `.github/workflows/*.y*ml`, `.gitlab-ci.yml`,
  `azure-pipelines.yml`, `Jenkinsfile`, or `buildspec.yml`.
- **Required check**: a pipeline step that blocks a merge or a release when it fails.
  **Scheduled job**: a pipeline step that runs on a timer.
- **Rule**: one numbered statement in the spec. **Rule id**: its unique name, such as
  `r[auth.login]`. The rule text is the paragraph after the id.
- **Owner**: the code that does what a rule says. **Behavior test**: a test that runs the
  owner and asserts its effect. A test that only reads text and compares strings is not a
  behavior test.
- **Boundary**: a place where data crosses a process, a network, a storage owner, or a
  trust owner.
- **Tenant**: one customer or account whose data must stay apart from other tenants.
- **Stakeholder**: builders, users, data subjects (people whose data the project holds),
  and governments, agencies, or regulators.
- **Declaration**: a signed note that a cell does not apply (section 8).
- **Cap**: a hard limit from a fact. A cap never raises a score (section 7).
- **Dead cell**: a cell at 4.0 or less. **Low cell**: a cell below 7.0.
- **Loss**: `(10 − score) × weight`. **Lift**: how much the overall goes up when one cell
  goes to 10.0 and its caps go away.
- **Doubt**: one point that is unclear to the judge in one rule (section 4.3).
- **STE**: Simplified Technical English (section 10).
- **SRC**: the production source files (section 9).
- **Heavy choice**: a design choice with a lighter choice in the table of section 9.6.

## 3. The loop (how the AI grows the score)

The judge scores all ten cells at all times. No person types or changes a score. This
standard stores nothing from a person: no score, no question, and no answer. The
artifact at the commit id is the only evidence.

1. Score all ten cells (section 1).
2. Run `score.sh`. It prints the weakest cell and the action.
3. The weakest cell is the cell with the largest lift. A cap that does not bind lifts
   nothing, so it does not win. A tie goes to the larger loss, then the lower weight,
   then the name.
4. Name the weakest cell and the next action in one sentence.
5. `Action: work` (open cell): raise that cell. Score again.
6. `Action: ask human` (human cell): ask the human one question with the strategy of
   that cell in section 4. Apply the answer at once as a change to the artifact. Score
   again.
7. Stop when that cell is no longer the weakest cell. Then go to step 3.

Rules:
- Open cells: Tracey, SubsystemsDesign, Properties, Coverage, Mutants, and Fuzz.
- Human cells: Spec, Security, SystemsDesign, and DeliveryPipeline. Do not write or
  rewrite a human artifact without a human answer. Do not answer your own question.
- Ask one question at a time. The human can answer it in one pick or one short reply.
  When choices exist, give two to four options. Mark one as recommended, with the reason.
- An unattended agent puts its one question in one request and waits. It does not move
  to a smaller loss.
- Do not raise a cell above 9.0 while another is below 9.0. Do not work a cell because it
  is easy. One change is one commit, with the overall before and after. One automatic
  change shall not move a project from A to S.

## 4. Human cells: goals and question strategies

Each human cell has its own strategy. A cell is done when its done-when line is true, or
when it is no longer the weakest cell.

### 4.1 DeliveryPipeline — big picture first, then narrow

**Goal.** A deployment that the human is happy with: safe, clear, and in control of who
may deploy.

1. Ask the big-picture topics first, one at a time, in this order: the goal of a deploy,
   the environments, who may deploy to each one, the access roles, what a rollback must
   do, and how a failure is reported. Skip a topic that the pipeline files answer.
2. Then narrow. Ask the next, smaller question that the last answer opens.
3. Do not offer a finished design before the big-picture topics have answers.

**Done when.** The pipeline files answer the six topics, and the next row is yes.

### 4.2 SystemsDesign — first principles, Socratic

**Goal.** A design from first principles that the human can reason through and defend.

1. Ask questions. Do not lecture or give the answer. Start from the problem: what must
   the system do, and for whom? Which constraints cannot change?
2. For each part, ask why it exists and what breaks without it. Ask what fails, how the
   failure is seen, and what the system does next.
3. Ask for the rejected choices, and why each one lost.
4. When an answer conflicts with an earlier answer or with the code, show both. Ask which
   one is right.
5. Give a fact only when the next question needs it. Name its source.
6. For each unjustified heavy choice, ask which measured need it serves, or which light
   choice can replace it. Do not choose for the human.

**Done when.** `Hj / H = 1.0`, `Dr / D = 1.0`, `Fm = 1`, and the design names nothing
that the code does not have.

### 4.3 Spec — integrity, coverage, clarity

**Goal.** A spec with **integrity** (no rule conflicts with another rule, the code, or the
tests), **coverage** (no hole and no ambiguity in the design), and **clarity** (an engineer
knows exactly what to build). Clarity includes STE (section 10).

1. Read each rule. Check it for integrity, coverage, and clarity.
2. Take the doubt that blocks the next Spec row. Do not guess, fill a gap, or choose a
   meaning for a vague rule.
3. Integrity: ask which rule wins when two rules conflict, whether the code or the rule
   is wrong when they differ, or who owns a rule with no owner.
4. Coverage: ask what must happen for a behavior with no rule, an input edge, an error
   path, a limit, or a security boundary.
5. Clarity: ask for the one meaning of a term with two meanings, or for the number, unit,
   and limit of a vague quality word.
6. Apply the answer as a rule change.

A doubt names one rule id and one property: integrity, coverage, or clarity. `Qd` counts
the doubts that one full pass over every rule finds. A conflict is an integrity doubt
that names both rule ids (or the rule id and the code or test path).

**Done when.** Each check of the Spec 10.0 row is yes, including `Qd = 0`.

### 4.4 Security — one decision for each risk

**Goal.** Every risk is found and controlled from each stakeholder's view. Security covers
break-in, tenant isolation (no tenant reads or writes the data of another tenant: no
cross-mixing), and tamper detection (no bad actor changes stored data unseen). A
single-tenant project declares it in the threat model, with a reason.

1. Take the boundary, finding, or check that blocks the next Security row.
2. A boundary with no control: ask which control closes it. Give the options. The judge
   does not choose a control.
3. No isolation test: ask how tenant A is kept from the data of tenant B, or whether the
   project is single-tenant, and why.
4. No tamper detection: ask how a change to stored data is detected.
5. A stakeholder with no threat model section: ask what that party fears.
6. An open High or Critical finding: ask for the one missing part of its written
   explanation (section 9.3). For a passed date, ask: renew or fix.

**Done when.** `Bc / B = 1.0`, `Bt / B = 1.0`, `He = H`, `Ti = 1`, `Td = 1`, and `Sv = 1`.

## 5. How to score a cell

1. **Evidence.** Quote one artifact per cell: a path with a line, or a command output at
   the commit id.
2. **Blind and separate.** Ignore author, team, and history. Do not score your own text.
3. **Rows.** Start at the top row. The score is the first row whose checks are all yes.
   A row marked **first** is checked before the top row. Each row at 8.0 or above
   includes every check of the row below it.
4. **Labels.** A machine check comes from a command output. A judged check is a yes or no
   from the named evidence. When the evidence cannot answer it, it is no.
5. **Ratios.** A ratio `a / b` with `b = 0` counts as 1.0. Round half up to one decimal.
6. **Formulas.** Coverage and Mutants use `2.0 + 7.6 × ratio`. Tracey uses the formula in
   section 9.1.
7. **Stale and partial runs.** One rule for every run-based cell (Tracey, Properties,
   Coverage, Mutants, Fuzz). A finished run at the commit id counts. A finished run at an
   earlier commit id counts, with its numbers, and adds `tier.stale_commit`. Score that
   stale run with the normal formula from its numbers; do not flatten it to 1.0. Existing
   stale caps still apply. If the output cannot be parsed into a score, use 1.0 (system
   exists, no usable result). A run that did not finish, or whose output does not show
   that it finished, is not a run: use the low band. Mutants is the one exception: a
   partial run counts (section 9.8). Do not rerun in a fast score.
8. **Low bands.** Tracey, Coverage, Mutants, and SystemsDesign use 0.0 (absent) and 1.0
   (named only, a stub or config with no run, or a run that is unusable or failing). The
   other six cells use 0.0 (absent), 1.0 (mention only), 2.0 (a stub), and 3.0 (present
   but wrong or failing). Do not use a score between anchors. **Existence floor (2.2).**
   A cell is 0.0 only when the capability is completely absent: never designed, no
   scripts, targets, or config, and never run. 1.0 is only when a system exists but no
   usable result can be found at this or any earlier commit. If a stale prior run has
   usable numbers, apply rule 7 (do not use 1.0). The same floor applies to every cell,
   including a formula that would clamp to 0.0 while the capability is present (the cell
   is then 1.0).
9. **Exclusions.** Each excluded path needs a reason and a date. Print the count.
10. **Languages.** With two or more shipped languages, score each one. The cell takes the
    lowest. 0.0 only if the repo has no system at all for that cell. A language that
    lacks the system is 1.0 when another language in the repo has a working system.
11. **Skipped tests.** A skipped test that hides a failure applies `cell.skipped_test`.
12. **No gaming.** No skip or bypass flag to make a cell pass. No cache clear. No hand
    edit of a stored score. No cap removal or weight change without a dated decision of
    the rubric owner and a new rubric version.
13. **Calibration.** Score 10% of reviews again with a second judge pass. A cell gap above
    1.0 is a rubric defect: record it and fix the row. Keep a dated calibration set of six
    projects.

## 6. Weights and tiers

| Cell | Weight | Kind |
|------|--------|------|
| Tracey | 14 | open |
| Spec | 13 | human |
| Security | 12 | human |
| SubsystemsDesign | 11 | open |
| Properties | 10 | open |
| SystemsDesign | 9 | human |
| Coverage | 9 | open |
| Mutants | 8 | open |
| DeliveryPipeline | 7 | human |
| Fuzz | 7 | open |

The sum is 100. `overall = sum(score × weight) / 100`, rounded half up to one decimal in
whole tenths, then the caps.

| Tier | Floor | Meaning |
|------|-------|---------|
| S | 9.6 | Very hard to reach. Also needs every cell at 8.0 or more, no cap, and no unbalanced cell. |
| A | 9.0 | Better than much of the industry. |
| B | 8.0 | Shippable. The company bar. Needs every cell at 7.0 or more. |
| C | 7.0 | Below the bar. |
| D/F | below 7.0 | Not shippable. |

A shipped project holds B or above, has no open High or Critical finding without a full
written explanation, and has no unsigned declaration. A and S are earned, not required.

## 7. Caps (the one cap table)

A cap is a hard limit from a fact, not a deduction. Print each cap by its id. `score.sh`
sets the first three caps and `tier.unbalanced` itself. Give it the ids of the other caps
that you find. Add `:<Cell>` to `language_gate` and `cell.skipped_test`.

| Cap id | Applies to | When | Effect |
|--------|------------|------|--------|
| `overall.zero_cell` | Overall | A cell is at 0.0. | Overall 0.0 |
| `overall.dead_cell` | Overall | A cell is at 4.0 or less. | Overall at most 5.9 |
| `overall.low_cell` | Overall | A cell is below 7.0. | Overall at most 7.9 |
| `tier.unbalanced` | Tier | A cell is 2.5 or more below the overall. | No S |
| `systems.unjustified_heavy` | Overall | A heavy choice has no record that names a measured need. | Overall at most 8.9 |
| `tier.stale_commit` | Tier | A cell uses a run at another commit id. | No S |
| `report.unsigned_declaration` | Report | A declaration has no person name. | Report invalid, no tier |
| `report.tool_declaration` | Report | A tool created, inferred, or signed a declaration. | Report invalid, no tier |
| `cell.skipped_test` | Any cell | A skipped test hides a failure. | That cell 0.0 |
| `language_gate` | Spec, Tracey, SubsystemsDesign, DeliveryPipeline | A language-gate sample fails (section 10). | That cell at most 7.9 |
| `tracey.text_verify` | Tracey | A verify tag is on a test that only reads text and compares strings. | Tracey at most 9.4 |
| `tracey.not_required_check` | Tracey | The mapping does not run as a required check. | Tracey at most 9.4 |
| `tracey.language_owner` | Tracey | A shipped language has no owner implementation. | Tracey at most 7.9 |
| `tracey.duplicate_id` | Tracey | Two rules share one id, or a rule has no text. | Tracey at most 5.0 |
| `spec.no_version_bump` | Spec | A rule text changed after the code with no version bump. | Spec at most 7.9 |
| `security.open_finding` | Security | An open High or Critical lacks a part of the written explanation. | Security at most 5.9 |
| `security.expired_finding` | Security | The date of an open High or Critical explanation has passed. | Security at most 5.9 |
| `security.automated_red_team` | Security | An automated red-team pass set a control that no human chose. | Security at most 7.9 |
| `security.no_scan` | Security | No input and dependency scan supports the threat model. | Security at most 7.9 |
| `security.no_isolation_test` | Security | `Ti = 0` and `St = 0`. | Security at most 6.9 |
| `subsystems.hard_file` | SubsystemsDesign | A file in `SRC` is above 36864 bytes. | SubsystemsDesign at most 7.9 |
| `subsystems.module_comment_partial` | SubsystemsDesign | A file in `SRC` has no top comment that says why it exists. | SubsystemsDesign at most 7.9 |
| `subsystems.module_comment_none` | SubsystemsDesign | No file in `SRC` has such a top comment. | SubsystemsDesign at most 6.0 |
| `subsystems.majority_file` | SubsystemsDesign | One file holds more than half of the bytes of `SRC`. | SubsystemsDesign at most 4.0 |
| `mutants.one_module` | Mutants | The recorded run covers one module only. | Mutants at most 6.0 |
| `mutants.manual_run` | Mutants | The run is not a required check and not a scheduled job. | Mutants at most 9.5 |
| `mutants.partial_run` | Mutants | The run tested fewer than all reachable mutants. | Mutants at most 9.4 |
| `properties.fixed_input` | Properties | A property names a core type or codec pair and feeds only fixed inputs. | Properties at most 7.9 |
| `properties.no_invalid_generator` | Properties | A codec pair exists and no generator makes input that a parser must refuse. | Properties at most 7.9 |

## 8. Not-applicable declarations

A declaration applies only to Properties, Mutants, and Fuzz. It needs six lines:
`Dimension:`, `Person:` (full name), `Date:` (YYYY-MM-DD), `Commit:`, `Reason:` (one line:
why the bytes or the code do not exist), and `Substitute:` (the proof that covers the
risk, or "none"). A complete declaration scores 10.0 in that cell. A tool shall not
create, infer, or sign one. Test the claim: if a hostile reviewer can write a target that
reaches a parsing branch in one hour, the declaration is false.

## 9. The ten cells

`SRC` is the list of production source files. Add the extension of each shipped language:

```
find . -type d \( -name target -o -name vendor -o -name node_modules -o -name .git -o -name tests -o -name test -o -name benches -o -name examples -o -name fuzz -o -name dist -o -name build -o -name generated \) -prune -o -type f \( -name '*.rs' -o -name '*.ts' -o -name '*.tsx' -o -name '*.java' -o -name '*.cs' \) -print
```

In each table, the `low` row lists the low-band anchors from high to low, and the `caps`
row lists the caps of that cell. Neither row is a score row.

### 9.1 Tracey — weight 14 — open

**Look at.** The mapping from each rule to the code that owns it and the test that proves
it. Tracey is preferred. Another tool is accepted when it gives, offline at the commit id,
the rule id and text, the owner, a behavior test, and a status that fails when a rule has
no owner or no proof.

- `tracey query validate`: the spec loads, with no duplicate id.
- `tracey query status`: rules, implemented, and verified for each spec group.
- Delete-owner check (deep run, or a kept log at the commit id): in a scratch copy,
  delete one `r[impl ...]` tag and run `tracey query status`. It must fail.
- Required check: `grep -n tracey <PIPE>`.
- Text-verify candidates:
  `grep -rl 'r\[verify' . | while IFS= read -r f; do grep -lE 'read_to_string|include_str!|readFileSync|ReadAllText|Files\.readString' "$f"; done`.
  Judged: confirm that the test only reads text and compares strings.

**Ratio** (machine): rules with an owner and a behavior test, divided by rules, at the
weakest spec group. Do not average groups.

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 10.0 | Ratio 1.0. The status runs as a required check. Each shipped language has an owner reference. A kept delete-owner log fails as it must. | machine |
| formula | A status output at the commit id. Ratio 0.9 or more: `8.0 + 16.0 × (ratio − 0.9)`. Below 0.9: `2.0 + 6.0 × ratio / 0.9`, at most 7.9. | machine |
| low | 1.0: tags or a stub with no usable status, a status that cannot report, or a kept delete-owner log that still passes. 0.0: no rule ids, tags, or mapper config. | machine |
| caps | `tracey.text_verify`, `tracey.not_required_check`, `tracey.language_owner`, `tracey.duplicate_id`, `language_gate` | |

### 9.2 Spec — weight 13 — human

**Look at.** The spec folder (`SPEC`), its glossary, and the red-team record. Grade
integrity, coverage, and clarity (section 4.3).

| Count | Meaning | Label and command |
|-------|---------|-------------------|
| `R` | Rule ids | machine: `grep -rhoE '^r\[[a-z0-9_.+-]+\]' SPEC \| sort -u \| wc -l` |
| `T`, `O` | Rules with a behavior test; rules with an owner | machine: `tracey query status` (verified; implemented) |
| `N`, `Nn` | Rules that limit time, size, memory, rate, or availability; those with a number and a unit | judged: rule text; machine: `grep -E '[0-9]+ ?(ms\|s\|min\|h\|KiB\|MiB\|GiB\|%\|/s)'` on the `N` rules |
| `E`, `Ee` | Public entry points (commands, routes, exported functions, message types); those that a rule names | judged: command help, route table, exported symbols, rule text |
| `P` | Red-team passes with a date, the challenges, and a resolution for each | machine: the dated sections of the red-team record |
| `Cl` | Rules that pass the STE lint | machine: the lint command below |
| `Cf` | Conflicts: each names both rule ids (or a rule id and a code or test path) | judged: one full pass over every rule |
| `Gt`, `Gg` | Terms that rules use with a special meaning; those with one glossary entry | judged: rule text, glossary |
| `Qd` | Doubts from one full pass over every rule | judged: the doubt list |

STE lint (machine). A rule fails when a sentence has more than 25 words, or the rule
uses a vague word. It prints each failing rule id, then `R` and `Cl`:

```
cat SPEC/*.md | awk '
function chk(  s,k,a,j,bad){ if(id=="")return; n++; bad=0; s=t; gsub(/[!?]/,".",s); k=split(s,a,"."); for(j=1;j<=k;j++) if(split(a[j],w," ")>25) bad=1
  if(tolower(t) ~ /(^|[^a-z])(should|may|might|could|appropriate|reasonable|adequate|sufficient|fast|quickly|easily|user-friendly|etc|and\/or|as needed|if possible)([^a-z]|$)/) bad=1
  if(bad) print "lint " id; else c++; id="" }
/^r\[/ {chk(); id=$1; t=substr($0,length($1)+1); next}
NF==0 {chk(); next}
id!="" {t=t" "$0}
END {chk(); print "R=" n+0 " Cl=" c+0}'
```

Integrity shows in `Cf`, `O / R`, and `T / R`. Coverage shows in `Ee / E`, `Nn / N`, and
the coverage doubts. Clarity shows in `Cl / R`, `Gg / Gt`, the language gate, and the
clarity doubts. A conflict blocks 8.0.

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 3.0 first | A rule states a behavior that its owner code does not do, or a recorded verify test fails. | judged: rule, code, test log |
| 10.0 | All 9.0 checks. `T / R = 1.0`. `Gg / Gt = 1.0`. `Qd = 0`. | judged: counts |
| 9.0 | All 8.0 checks. `O / R = 1.0`. `T / R ≥ 0.95`. `Nn / N = 1.0`. `P ≥ 2`. `Cl / R = 1.0`. | judged: counts |
| 8.0 | All 7.0 checks. `T / R ≥ 0.9`. `O / R ≥ 0.9`. `Nn / N ≥ 0.5`. `P ≥ 1`. `Cl / R ≥ 0.9`. `Cf = 0`. | judged: counts |
| 7.0 | `Ee / E = 1.0`. `T / R ≥ 0.5`. | judged: counts |
| 6.0 | `R ≥ 1`. `Ee / E ≥ 0.5`. | judged: counts |
| 5.0 | `R ≥ 1`, or a readme or spec paragraph says what the project does. | judged: readme, spec |
| low | 2.0: a spec file with `R = 0` and no such paragraph. 1.0: a plan or heading names the practice, no spec file. 0.0: no spec file or section. | judged, machine |
| caps | `language_gate`, `spec.no_version_bump` | |

### 9.3 Security — weight 12 — human

**Look at.** The dated threat model (`TM`), the finding list, the secret inventory, the
dependency audit, the red-team report, and the input and output scan. `TESTS` means the
test folders.

| Count | Meaning | Label and command |
|-------|---------|-------------------|
| `B`, `Bc`, `Bt` | Boundaries; those with a named control; those with a test that asserts the side effect did not happen | judged: `TM` and the tests it names |
| `H`, `He` | Open High or Critical findings; those with all five explanation parts and a date not passed | machine: the finding list |
| `A` | 1 when the recorded audit exits 0 with no High or Critical | machine: the output of `cargo audit`, `npm audit --audit-level=high`, `dotnet list package --vulnerable`, or OWASP dependency-check |
| `I` | 1 when a secret inventory lists each secret and where it is stored | judged: the inventory |
| `X`, `Q` | 1 when a dated red-team report exists; 1 when an input and output scan exists and each entry is in `TM` | machine |
| `Ti` | 1 when a cross-tenant read and write test passes | machine candidates: `grep -rliE 'cross[ _-]?tenant\|other[ _-]?tenant\|tenant[ _-]?isolation' TESTS`; judged: the test acts as tenant A, asserts that tenant B data is refused, and passes in a recorded run |
| `Td` | 1 when a test changes stored bytes and asserts that the change is detected | machine candidates: `grep -rliE 'tamper\|integrity' TESTS`; judged: the test and its passing recorded run |
| `Sv` | 1 when `TM` has a section for each of the four stakeholders, with its threats | machine candidates: `grep -niE '^#+ .*(builders?\|users?\|data subjects?\|governments?\|agenc(y\|ies)\|regulators?)' TM`; judged: each section lists threats |
| `St` | 1 when `TM` declares single-tenant (or an in-process library with no tenant model or multi-tenant data store) with a reason, and no code stores data for more than one tenant | judged: `grep -niE -A3 '^#+ .*(single[ -]?tenant\|tenant[ -]?model\|no[ -]?tenants?)' TM`, and the data stores in the code |

With `St = 1`, `Ti` is not applicable: the rows treat it as yes, and
`security.no_isolation_test` does not apply.

**Written explanation.** An open High or Critical needs five parts: what it is, why the
fix waits and what ends the wait, the control while it is open, the person who owns the
risk, and a date after which it is not accepted.

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 3.0 first | `TM` or the audit cannot be parsed or names another system. Or a known Critical is in shipped code with no `TM` and no audit. | judged |
| 10.0 | All 9.0 checks. `Bt / B = 1.0`. | judged: counts |
| 9.0 | All 8.0 checks. `TM` is dated. `X = 1`. `Q = 1`. `B − Bt ≤ 1`. | judged: counts |
| 8.0 | All 7.0 checks. `I = 1`. `Bt / B ≥ 0.8`. `A = 1`. `Ti = 1`. `Td = 1`. `Sv = 1`. | judged: counts |
| 7.0 | `TM` at the commit id. `B ≥ 1`. `Bc / B = 1.0`. `He = H`. | judged: counts |
| 6.0 | `TM` at the commit id with `B ≥ 1`, or an audit output exists. A `TM` with a gap never scores below no `TM`. | judged |
| 5.0 | `TM` or an audit output exists. | machine |
| low | 2.0: `TM` or the audit file is empty. 1.0: a plan or heading names the practice. 0.0: no `TM`, audit, inventory, or red-team record. | machine |
| caps | `security.open_finding`, `security.expired_finding`, `security.automated_red_team`, `security.no_scan`, `security.no_isolation_test` | |

### 9.4 SubsystemsDesign — weight 11 — open

**Look at.** The size of each file in `SRC`, the three largest files, and the top comment
of each file. The size is the smaller of the bytes and 80 bytes per line:
`b=$(( $(wc -c < "$f") )); l=$(( $(wc -l < "$f") * 80 )); [ "$b" -lt "$l" ] && l=$b; echo "$l $f"`,
then `sort -rn`.

Bands: soft is above 20480 bytes up to 28672 (cost 0.3 each). Heavy is above 28672 up to
36864 (cost 0.5 each). Hard is above 36864 (cap `subsystems.hard_file`).

**Top comment** (judged: `head -15` of each file). The first comment block, before the
first code line, has a sentence that says why the file exists.

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| formula | The list covers every file in `SRC`. `10.0 − 0.3 × soft − 0.5 × heavy`, not below 0.0. When `SRC` is not empty, the section 5 rule 8 existence floor holds the cell at 1.0 if the formula would go to 0.0. | machine |
| low | 3.0: the list cannot be parsed, or the production set is not clear. 2.0: the list covers one package or folder of several. 1.0: each path is a test or generated file. 0.0: `SRC` is empty. | machine |
| caps | `subsystems.hard_file`, `subsystems.majority_file`, `subsystems.module_comment_partial`, `subsystems.module_comment_none`, `language_gate` | |

### 9.5 Properties — weight 10 — open

**Look at.** The property files (`grep -rlE 'proptest!|#\[proptest|fast-check|@Property|FsCheck' .`),
the generators, the kept corpus, and the recorded run.

| Count | Meaning | Label and command |
|-------|---------|-------------------|
| `C`, `Cp` | Core types that an exported function takes or returns; those that a property names | judged: exported signatures, property files |
| `K` | Codec pairs: parse with print, or encode with decode, with the same name stem | machine: `grep -rhoE '(fn\|function)[[:space:]]+(parse\|print\|encode\|decode)[A-Za-z0-9_]*' <SRC> \| sort -u`, then count the stems with both halves |
| `Kp` | Codec pairs with a round-trip property | judged: property files |
| `G` | 1 when each codec pair has a generator of input that the parser must refuse | judged: generator source |
| `Y` | 1 when a corpus folder holds a file | machine: `find . -type d \( -name proptest-regressions -o -name corpus \) -not -empty` |
| `F` | 1 when a commit in the last three release ranges fixes a property failure and names it | machine: `git log --oneline <range>` |
| `Z` | 1 when the property run is a required check | machine: `PIPE` |

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 10.0 | All 9.0 checks. `F = 1`. | judged: counts, run |
| 9.0 | All 8.0 checks. `Z = 1`. `G = 1`. | judged: counts, run |
| 8.0 | All 7.0 checks. `Kp / K = 1.0`. `Y = 1`. | judged: counts, run |
| 7.0 | `Cp / C = 1.0`. A recorded run passes. | judged: counts, run |
| 6.0 | A recorded property run passes. | machine |
| low | 3.0: the recorded run fails or a property file does not compile. 2.0: a property file, no recorded run. 1.0: a plan or note only, or a system exists in the repo (including in another shipped language, or in history) but no usable result can be found. 0.0: no property file in any language, and none in history. | machine |
| caps | `properties.fixed_input`, `properties.no_invalid_generator` | |

### 9.6 SystemsDesign — weight 9 — human

**Look at.** The architecture decision records, the readme architecture section, the
failure model, and the heavy choices. A decision record is one page: the choice, the
rejected choices, the reason, and the date.

**Heavy choices** (machine). Each aspect prefers a light choice. A queue, an event bus, or
a stream is not heavy. Observability is not an aspect. Run each command at the repo root.
Ignore hits in `target`, `node_modules`, `vendor`, `dist`, `build`, `fixtures`, and
`testdata`. `MANIFESTS` means `package.json`, `Cargo.toml`, `pom.xml`, `build.gradle*`,
and `*.csproj`.

| Heavy id | Light choice | Command |
|----------|--------------|---------|
| `spa` | Server pages (HTMX) | `grep -nE '"(react\|vue\|@angular/core\|svelte\|solid-js\|next\|nuxt)"[[:space:]]*:' package.json` |
| `cluster` | Functions (Lambda) | `grep -rnE 'kind:[[:space:]]*(Deployment\|StatefulSet\|DaemonSet)\|aws_(ecs\|eks)_cluster\|AWS::(ECS\|EKS)::Cluster' .` |
| `relational_db` | Key-value first (DynamoDB) | `grep -rnE '^(sqlx\|diesel\|postgres\|tokio-postgres\|mysql\|sea-orm\|rusqlite)[[:space:]]*=\|"(pg\|mysql2\|prisma\|typeorm\|sequelize\|knex)"\|aws_db_instance\|AWS::RDS::\|Npgsql\|EntityFrameworkCore' MANIFESTS` and the infrastructure files |
| `stateful_server` | Stateless compute | `grep -rnE 'StatefulSet\|aws_efs_file_system\|AWS::EFS::\|aws_ebs_volume\|stickiness' .` |
| `idle_compute` | Near-zero idle cost | `grep -rnE 'aws_instance\|AWS::EC2::Instance\|aws_ecs_service\|aws_nat_gateway\|ProvisionedConcurrency\|provisioned_concurrent\|elasticache\|ec2 run-instances' .` |
| `scheduled_work` | Little background work | `grep -rnE 'schedule_expression\|ScheduleExpression\|AWS::Scheduler\|CronJob\|create-schedule' .` |
| `third_party_service:<name>` | No third party | `grep -nowiE 'stripe\|twilio\|sendgrid\|datadog\|sentry\|auth0\|algolia\|launchdarkly\|mongodb\|redis\|firebase\|supabase\|pusher\|mailgun\|okta\|newrelic\|honeycomb' MANIFESTS` |
| `iac_tool:<tool>` | Bash and the cloud CLI | `find . -name node_modules -prune -o \( -name '*.tf' -o -name Pulumi.yaml -o -name cdk.json -o -name 'serverless.y*ml' -o -name '*.bicep' -o -name samconfig.toml \) -print` |
| `other_language:<ext>` | Rust, TypeScript, Java, .NET | `find . \( -name node_modules -o -name vendor -o -name .git \) -prune -o \( -name '*.py' -o -name '*.go' -o -name '*.rb' -o -name '*.php' -o -name '*.kt' -o -name '*.swift' -o -name '*.scala' -o -name '*.cpp' \) -print` |
| `many_deployables` | Three or fewer | the count of `Dockerfile*` files and function definitions is above 3 |
| `many_dependencies` | Forty or fewer direct | `awk '/^\[dependencies\]/{f=1;next} /^\[/{f=0} f&&/=/' Cargo.toml \| wc -l`, or `jq '.dependencies \| length' package.json`, is above 40 |
| `no_local_run` | One documented local run | `grep -nE 'cargo run\|npm (run )?(dev\|start)\|dotnet run\|gradlew? (bootRun\|run)\|mvn .*run\|make (run\|dev)\|docker compose up\|\./scripts/[A-Za-z0-9_/-]*(dev\|local\|run)' README.md` finds nothing |

A heavy choice is **justified** when a Markdown file has the line `Heavy choice: <id>`
and, before the next such line, a line `Measured need:` with a number:
`grep -rn -A20 'Heavy choice: <id>' --include='*.md' . | grep 'Measured need:.*[0-9]'`.

| Count | Meaning | Label |
|-------|---------|-------|
| `Ds` | 1 when a decision record or readme architecture section exists, each record can be read, and the design names nothing that the code does not have | judged: design files, code tree |
| `H`, `Hj` | Heavy choices; justified heavy choices | machine: the commands above |
| `D`, `Dr` | Hard-to-undo choices (storage engine, wire format, public interface shape, deploy target, language, each third-party service; at least 1); those with a decision record that lists a rejected choice and its reason | judged: manifests, deploy files, records |
| `Fm` | 1 when a failure model lists each external dependency, how it fails, how the failure is seen, and what the system does next | judged: the failure model |
| `Bm` | Memory and processor budgets with a measured number and the command | machine: the design |
| `Rb`, `Pl` | 1 when the design has a rollback section; 1 when a dated 12-month plan exists | machine: `grep -niE '^#+ .*(rollback\|plan)'` |
| `Cu` | 1 when the design names each import between top-level modules | judged: design, import list |

`H = 0` gives `Hj / H = 1.0` but no free score. The score is still the first row whose
checks are all yes.

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 10.0 | All 9.0 checks. `Pl = 1`. `Cu = 1`. | judged: counts |
| 9.0 | All 8.0 checks. `Bm = 2`. `Rb = 1`. | judged: counts |
| 8.0 | `Ds = 1`. `Hj / H = 1.0`. `Dr / D = 1.0`. `Fm = 1`. | judged: counts |
| 7.0 | `Ds = 1`. `Dr / D = 1.0`. `Fm = 1`. | judged: counts |
| 6.0 | `Ds = 1`. `Hj / H = 1.0`. | judged: counts |
| 5.0 | `Ds = 1`. | judged: design, code |
| low | 1.0: the design names a part that the code does not have, a record cannot be read, or only a plan, heading, diagram, or stub exists. 0.0: none of these. | judged, machine |
| caps | `systems.unjustified_heavy` | |

### 9.7 Coverage — weight 9 — open

**Look at.** The recorded coverage output on production code. Prefer region
coverage when the runner gives it, else line coverage. For a declarative
shipped language such as OpenTofu `.tofu` or Terraform `.tf` that has no
region or line runner, use declarative coverage as defined below and in
`r[v2v.standard.coverage]`. Deep-run or pipeline commands: Rust
`cargo llvm-cov nextest --workspace --no-fail-fast --summary-only`; TypeScript
`npx vitest run --coverage` or `npx c8 npm test`; Java the JaCoCo report of `mvn verify`;
.NET `dotnet test --collect:"XPlat Code Coverage"`; OpenTofu a plan-only
mocked `tofu test` (`command = plan` and `mock_provider`, no apply against
a real provider) recorded by the project's coverage runner.

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 10.0 | Ratio 1.0. The coverage run is a required check. | machine |
| formula | A recorded run gives the ratio on `SRC`. `2.0 + 7.6 × ratio`. | machine |
| low | 1.0: a mention or config with no recorded run, an output that cannot be parsed, or a failed runner. 0.0: none of these. | machine |

A skipped test covers no line. A doctest is not coverage. Coverage cannot be declared not
applicable.

**Declarative coverage (decision 26, 2026-11-29).** The unit is a declaration
site in `SRC`: each `resource` block, each `module` block, each `variable`
block, and each variable `validation` block. The ratio is covered sites over
total sites. A recorded run of plan-only mocked tests is required. A site is
covered when at least one passing plan-only test in that run exercises it.
A `resource` or `module` block is exercised when a planned address from that
block appears in a plan. A `variable` block is exercised when a test assigns
it a value or a planned module uses it, including a default. A `validation`
block is exercised when a test evaluates it, including an expected failure
of that variable. The formula bands and the 10.0 row are the same as for
line coverage.

### 9.8 Mutants — weight 8 — open

**Look at.** The recorded mutation output. Ratio is `(killed + explained) / reachable`.
Reachable is all mutants less the unviable ones. An explained survivor has an owner, a
reason, and a date. Deep-run or pipeline commands: Rust `cargo mutants --workspace`;
TypeScript `npx stryker run`; Java `mvn org.pitest:pitest-maven:mutationCoverage`;
.NET `dotnet stryker`. Stale runs follow section 5, rule 7. A partial run counts: score what was tested so far,
so the score rises while the run goes on. Report it as `tested of total` (for example the
count of outcomes over the count in the mutant list).

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 10.0 | Ratio 1.0. The run is a required check or a scheduled job. | machine |
| formula | A recorded run, finished or partial, gives the kill counts. Use only the mutants tested so far. `2.0 + 7.6 × ratio`. Add `mutants.partial_run` if the run is not finished. | machine |
| low | 1.0: a mention, config, or mutant list with no tested mutant, an output that cannot be parsed, or a failed runner. 0.0: no mention, config, mutant list, or historical run. | machine |
| caps | `mutants.one_module`, `mutants.manual_run`, `mutants.partial_run` | |

### 9.9 DeliveryPipeline — weight 7 — human

**Look at.** The pipeline file, the build command, the pipeline run logs, and the
rollback procedure.

| Check | Meaning | Command (machine) |
|-------|---------|-------------------|
| `OC` | One documented command builds and tests from a clean checkout with an empty cache, and exits 0 | fast: a passing pipeline run log at the commit id on a clean runner, or a kept fresh-clone log. Deep: `git clone <url> /tmp/v2v-oc && cd /tmp/v2v-oc && <command>; echo "exit=$?"` |
| `RF` | A rollback procedure file has numbered steps | `grep -rliE rollback --include='*.md' . \| while IFS= read -r f; do grep -lE '^[0-9]+\. ' "$f"; done` |
| `PF` | A pipeline file exists | `ls PIPE` |
| `RH` | A dated rehearsal log of the rollback shows the exit status of each step | `grep -rliE rehears --include='*.md' .`, then read the date and each step status |
| `SC`, `CA`, `NA` | Each pipeline step calls one named script and no other shell line; a catalog names each pipeline script; each pipeline script prints `Next action:` on each failure path | `grep -nA3 'run:' PIPE`; `grep` each script in the catalog; `grep -L 'Next action:' <scripts>` prints nothing |

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 10.0 | All 9.0 checks. `SC`. `CA`. `NA`. | machine |
| 9.0 | All 8.0 checks. At most one pipeline step has shell lines other than one script call. | machine |
| 8.0 | `OC`. `RF`. `PF`. `RH`. | machine |
| 7.0 | `OC`. | machine |
| 6.0 | `PF`. | machine |
| 5.5 | No pipeline file. A kept fresh-clone log of the documented build exits 0. | machine |
| low | 3.0: no pipeline file, and the build fails or misses a step. 2.0: a stub script, no build log. 1.0: a plan or note only. 0.0: no pipeline file or build instructions. | machine |
| caps | `language_gate` | |

### 9.10 Fuzz — weight 7 — open

**Look at.** The fuzz targets, the corpus, and the last recorded run. Fuzz applies to every
project. A target counts only when it reaches a branch that parses input or makes a
fail-closed decision. Find the bytes of each kind that applies: service, command line
tool, library, screen layer, data files, envelope or crypto, state machine (random action
sequences), and two implementations (differential fuzz). Rust: `cargo fuzz list`. Others:
`grep -rliE 'jazzer|sharpfuzz|libfuzzer|fuzz_target!|@FuzzTest|jsfuzz' <PIPE and test dirs>`.
Corpus: `find . -type d -path '*corpus*' -not -empty`.

| Count | Meaning | Label |
|-------|---------|-------|
| `I`, `It` | Public byte inputs from the kind list; those with a target that counts | judged: input list; machine: target list |
| `M`, `Mt` | State machines; those with an action-sequence target | judged: source, targets |
| `Ck`, `Qr` | 1 when a corpus folder holds a file; 1 when the run is a required check or a scheduled job | machine |
| `Gd`, `Di`, `Tb` | 1 for coverage feedback; 1 for a dictionary per input format; 1 for a fixed time budget | machine: the run config |
| `Tr`, `Bf` | 1 when a triage file lists each crash, cause, and fix commit; 1 when a commit fixes a found crash and names the target | machine: triage file, `git log` |

| Score | Checks (all yes) | Label |
|-------|------------------|-------|
| 10.0 | All 9.0 checks. `Mt / M = 1.0`. `Di = 1`. `Tb = 1`. `Tr = 1`. `Bf = 1`. | judged: counts |
| 9.0 | All 8.0 checks. `Gd = 1`. | judged: counts |
| 8.0 | All 7.0 checks. `Ck = 1`. `Qr = 1`. | judged: counts |
| 7.0 | `It / I = 1.0`. | judged: counts |
| 6.0 | `It ≥ 1`. | machine |
| 5.0 | A target exists, and `It = 0`. | machine |
| low | 3.0: a target does not build in a recorded run, or points at a missing entry. 2.0: a placeholder target file. 1.0: a plan or note only, or a system exists in the repo (including in another shipped language, or in history) but no usable result can be found. 0.0: no target file or fuzz config in any language, and none in history. | machine |

## 10. Language gate (Simplified Technical English)

The gate applies to spec rules, comments beside tags, module comments, runbook steps,
operator error text, and command help. Take one sample of each. A sample fails when it
breaks one rule: one idea in each sentence; 20 words or fewer for a step and 25 for a
description; active voice; one term for one thing; numbered steps for a procedure; the
warning before the hazard; no stacked clauses; no abbreviation that hides meaning; no
vague word (section 9.2 lint list). A failed sample applies `language_gate` to that cell.

## 11. Report block

End each review with this block:

```
Tier: <letter> (<overall>) · Mode: <fast | deep>
Cells: Tracey <n> · Spec <n> · Security <n> · Subsystems <n> · Properties <n>
       Systems <n> · Coverage <n> · Mutants <n> · Pipeline <n> · Fuzz <n>
Not applicable: <none, or cell (person, date)>
Caps: <none, or each cap id and its effect>
Dead and unbalanced cells: <none, or each cell and its score>
Missing evidence: <none, or each cell and the artifact that is missing>
Weakest: <cell> (<reason>) · Action: <work | ask human>
Spec: Cl/R = <n> · Cf = <n> · Qd = <n, or not counted>
Next action: <one sentence: one cell and one first step, or the one question for the human>
Evidence: commit <id> · scored <date> · judge <name> · signers <names>
```

## 12. The scorer

Save this block as `scripts/v2v/score.sh` and run `chmod +x scripts/v2v/score.sh`. It
needs bash only (bash 3.2 or later).

```bash
#!/usr/bin/env bash
# score.sh — combine the ten V2V cell scores into one overall, one tier, the
# caps, and the weakest cell. It does the fixed math only. The judge scores
# each cell from the V2V 2.3 skill (rubric v2v-judge/5, existence floor, declarative coverage).
#
# Usage: score.sh Tracey=<n> Spec=<n> Security=<n> SubsystemsDesign=<n>
#          Properties=<n> SystemsDesign=<n> Coverage=<n> Mutants=<n>
#          DeliveryPipeline=<n> Fuzz=<n> [cap-id ...] [cap-id:Cell ...]
# Exit codes: 0 scored, 2 bad input.
#
# A score has one decimal place, 0.0 to 10.0. A cap id comes from the cap
# table in the skill, section 7. The caps language_gate and cell.skipped_test
# need the cell name after a colon. The math uses whole tenths, not floats.
# Runs on bash 3.2 (macOS), WSL, and Linux. No Python, no jq.
set -u

# --- Constants. The skill, sections 6 and 7, holds the same values. ---
NAMES=(Tracey Spec Security SubsystemsDesign Properties SystemsDesign Coverage Mutants DeliveryPipeline Fuzz)
WEIGHTS=(14 13 12 11 10 9 9 8 7 7)
HUMAN=" Spec Security SystemsDesign DeliveryPipeline "
TIER_NAMES=(S A B C)
TIER_FLOORS=(96 90 80 70)
BELOW="D/F"
DEAD=40      # a cell at 4.0 or less is dead
LOW=70       # a cell below 7.0 is low
S_MIN=80     # S needs every cell at 8.0 or more
GAP=25       # a cell 2.5 or more below the overall is unbalanced
# id|applies to|value in tenths, or - for no value|effect
CAPS="overall.zero_cell|Overall|0|Overall 0.0
overall.dead_cell|Overall|59|Overall at most 5.9
overall.low_cell|Overall|79|Overall at most 7.9
systems.unjustified_heavy|Overall|89|Overall at most 8.9
tier.unbalanced|Tier|-|No S
tier.stale_commit|Tier|-|No S
report.unsigned_declaration|Report|-|Report invalid, no tier
report.tool_declaration|Report|-|Report invalid, no tier
cell.skipped_test|Any|0|That cell 0.0
language_gate|Spec Tracey SubsystemsDesign DeliveryPipeline|79|That cell at most 7.9
tracey.text_verify|Tracey|94|Tracey at most 9.4
tracey.not_required_check|Tracey|94|Tracey at most 9.4
tracey.language_owner|Tracey|79|Tracey at most 7.9
tracey.duplicate_id|Tracey|50|Tracey at most 5.0
spec.no_version_bump|Spec|79|Spec at most 7.9
security.open_finding|Security|59|Security at most 5.9
security.expired_finding|Security|59|Security at most 5.9
security.automated_red_team|Security|79|Security at most 7.9
security.no_scan|Security|79|Security at most 7.9
security.no_isolation_test|Security|69|Security at most 6.9
subsystems.hard_file|SubsystemsDesign|79|SubsystemsDesign at most 7.9
subsystems.module_comment_partial|SubsystemsDesign|79|SubsystemsDesign at most 7.9
subsystems.module_comment_none|SubsystemsDesign|60|SubsystemsDesign at most 6.0
subsystems.majority_file|SubsystemsDesign|40|SubsystemsDesign at most 4.0
mutants.one_module|Mutants|60|Mutants at most 6.0
mutants.manual_run|Mutants|95|Mutants at most 9.5
mutants.partial_run|Mutants|94|Mutants at most 9.4
properties.fixed_input|Properties|79|Properties at most 7.9
properties.no_invalid_generator|Properties|79|Properties at most 7.9"

die() { echo "score.sh: $*" >&2; exit 2; }
fmt() { printf '%d.%d' $(($1 / 10)) $(($1 % 10)); }
idx() { local i; for ((i = 0; i < ${#NAMES[@]}; i++)); do [ "${NAMES[i]}" = "$1" ] && { echo "$i"; return 0; }; done; return 1; }
case "${1:-}" in -h|--help) awk 'NR==1{next} /^#/{sub(/^# ?/,""); print; next} {exit}' "$0"; exit 0 ;; "") die "no input; see --help" ;; esac

SC=(); for ((i = 0; i < ${#NAMES[@]}; i++)); do SC[i]=-1; done
CAP_IDS=""; NOTES=""; INVALID=""; OVERALL_CAPS=""
RE='^(10|[0-9])(\.([0-9]))?$'
add_note() { NOTES="${NOTES:+$NOTES; }$1"; }

# Pass 1: read the cell scores. Pass 2 reads the caps.
for a in "$@"; do
  case "$a" in
    *=*) n="${a%%=*}"; v="${a#*=}"
      i="$(idx "$n")" || die "unknown cell: $n"
      [ "${SC[i]}" = -1 ] || die "cell given twice: $n"
      [[ "$v" =~ $RE ]] || die "bad score for $n: $v (use one decimal, 0.0 to 10.0)"
      t=$((BASH_REMATCH[1] * 10 + ${BASH_REMATCH[3]:-0}))
      [ "$t" -le 100 ] || die "score above 10.0 for $n: $v"
      SC[i]=$t ;;
    *) CAP_IDS="$CAP_IDS $a" ;;
  esac
done
for ((i = 0; i < ${#NAMES[@]}; i++)); do [ "${SC[i]}" != -1 ] || die "missing cell: ${NAMES[i]}"; done

for c in $CAP_IDS; do
  id="${c%%:*}"; cell=""; [ "$id" = "$c" ] || cell="${c#*:}"
  row="$(printf '%s\n' "$CAPS" | awk -F'|' -v k="$id" '$1 == k')"
  [ -n "$row" ] || die "unknown cap: $id"
  applies="$(echo "$row" | cut -d'|' -f2)"; val="$(echo "$row" | cut -d'|' -f3)"; fx="$(echo "$row" | cut -d'|' -f4)"
  case "$id" in overall.zero_cell|overall.dead_cell|overall.low_cell|tier.unbalanced) die "cap $id is set by the scorer, not by input" ;; esac
  case "$applies" in
    Overall) owner=-2; [ "$id" = systems.unjustified_heavy ] && owner="$(idx SystemsDesign)"
      OVERALL_CAPS="$OVERALL_CAPS $val:$owner" ;;
    Tier) ;;
    Report) INVALID="$id" ;;
    *) if [ -z "$cell" ]; then
         case "$applies" in *" "*|Any) die "cap $id needs a cell: $id:<Cell>" ;; esac
         cell="$applies"
       fi
       i="$(idx "$cell")" || die "unknown cell in cap $c"
       case " $applies " in *" $cell "*|" Any ") ;; *) die "cap $id does not apply to $cell" ;; esac
       [ "${SC[i]}" -gt "$val" ] && SC[i]=$val ;;
  esac
  add_note "$id ($fx)"
done

# Overall in tenths: sum(score x weight) / 100, round half up, then the caps.
# With k >= 0, cell k counts as 10.0 and the overall caps that it owns go away.
overall_at() {
  local k=$1 i s sum=0 zero=0 dead=0 low=0 v c
  for ((i = 0; i < ${#NAMES[@]}; i++)); do
    s=${SC[i]}; [ "$i" -eq "$k" ] && s=100
    sum=$((sum + s * WEIGHTS[i]))
    [ "$s" -eq 0 ] && zero=1
    [ "$s" -le "$DEAD" ] && dead=1
    [ "$s" -lt "$LOW" ] && low=1
  done
  v=$(((sum + 50) / 100))
  if [ "$zero" = 1 ]; then v=0
  elif [ "$dead" = 1 ]; then [ "$v" -gt 59 ] && v=59
  elif [ "$low" = 1 ]; then [ "$v" -gt 79 ] && v=79
  fi
  for c in $OVERALL_CAPS; do
    [ "${c#*:}" = "$k" ] && continue
    [ "$v" -gt "${c%%:*}" ] && v=${c%%:*}
  done
  echo "$v"
}

value="$(overall_at -1)"; below_s=0; zero=0; dead=0; low=0
for ((i = 0; i < ${#NAMES[@]}; i++)); do
  [ "${SC[i]}" -eq 0 ] && zero=1
  [ "${SC[i]}" -le "$DEAD" ] && dead=1
  [ "${SC[i]}" -lt "$LOW" ] && low=1
  [ "${SC[i]}" -lt "$S_MIN" ] && below_s=1
done
if [ "$zero" = 1 ]; then add_note "overall.zero_cell (Overall 0.0)"
elif [ "$dead" = 1 ]; then add_note "overall.dead_cell (Overall at most 5.9)"
elif [ "$low" = 1 ]; then add_note "overall.low_cell (Overall at most 7.9)"
fi

tier="$BELOW"
for ((i = 0; i < ${#TIER_NAMES[@]}; i++)); do [ "$value" -ge "${TIER_FLOORS[i]}" ] && { tier="${TIER_NAMES[i]}"; break; }; done
unbalanced=""
for ((i = 0; i < ${#NAMES[@]}; i++)); do [ $((value - SC[i])) -ge "$GAP" ] && unbalanced="$unbalanced ${NAMES[i]}"; done
[ -n "$unbalanced" ] && add_note "tier.unbalanced (No S):$unbalanced"
if [ "$tier" = S ]; then
  if [ "$below_s" = 1 ] || [ -n "$unbalanced" ] || [ -n "$NOTES" ]; then tier=A; add_note "S refused: S needs every cell at 8.0 or more, no cap, and no unbalanced cell"; fi
fi
[ -n "$INVALID" ] && tier="none (report invalid)"

# Weakest cell: the cell whose raise to 10.0 lifts the overall most. A cap
# that does not bind lifts nothing, so it does not win. A tie goes to the
# larger loss (10 - score) x weight, then to the lower weight, then to the name.
best=-1; bg=-1; bl=-1
for ((i = 0; i < ${#NAMES[@]}; i++)); do
  [ "${SC[i]}" -lt 100 ] || continue
  g=$(( $(overall_at "$i") - value )); l=$(((100 - SC[i]) * WEIGHTS[i]))
  if [ "$best" -lt 0 ] || [ "$g" -gt "$bg" ] || { [ "$g" -eq "$bg" ] && { [ "$l" -gt "$bl" ] || { [ "$l" -eq "$bl" ] && { [ "${WEIGHTS[i]}" -lt "${WEIGHTS[best]}" ] || { [ "${WEIGHTS[i]}" -eq "${WEIGHTS[best]}" ] && [[ "${NAMES[i]}" < "${NAMES[best]}" ]]; }; }; }; }; }; then
    best=$i; bg=$g; bl=$l
  fi
done

echo "Overall: $(fmt "$value")"
echo "Tier: $tier"
echo "Caps: ${NOTES:-none}"
if [ "$best" -lt 0 ]; then echo "Weakest: none (every cell is 10.0)"; echo "Action: none"; exit 0; fi
weak="${NAMES[best]}"
if [ "$bg" -gt 0 ]; then why="a raise lifts the overall by up to $(fmt "$bg")"
else why="largest loss $(fmt "$bl"); no single raise lifts the overall"; fi
echo "Weakest: $weak ($why)"
case "$HUMAN" in *" $weak "*) echo "Action: ask human" ;; *) echo "Action: work" ;; esac
```
