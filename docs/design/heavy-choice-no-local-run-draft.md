Status: APPROVED by Nathan on 2026-12-17.

# Heavy choice draft: no_local_run

This page is a proposal. Nathan approved this record on 2026-12-17.

The section 9.6 pattern is a search of `README.md` for a local run line. The pattern includes `mvn .*run` and `./scripts/` plus `dev`, `local`, or `run`.

The plugin README matches. `README.md:20` is `./scripts/local-run.sh`. `README.md:22` has the same script name.

The accumulator README does not match. The file is `/home/user/git/terraform-accumulator/README.md`. Lines 9 to 11 are:

```
cd accumulator
mvn -B verify
```

`mvn -B verify` does not contain `run` after `mvn`. Line 16 is `mvn -B org.pitest:pitest-maven:mutationCoverage`. Line 20 is `JAZZER_FUZZ=1 mvn -B test -Djacoco.skip=true -Dtest=ParseFuzzTest`. A search of that README with the section 9.6 pattern finds nothing.

The accumulator pom sets `mainClass` to `com.javanut.terraform.Accumulator` at `accumulator/pom.xml:241`. That line is the assembly manifest for `uberaccumulator`. The README does not document a `java` command for that class.

## Proposal block

Nathan chooses (a) or (b). Until he approves one, this block is only a proposal.

```
Heavy choice: no_local_run
Measured need: 0 matching lines
Command on 2026-12-17: grep -cE 'cargo run|npm (run )?(dev|start)|dotnet run|gradlew? (bootRun|run)|mvn .*run|make (run|dev)|docker compose up|\./scripts/[A-Za-z0-9_/-]*(dev|local|run)' README.md in /home/user/git/terraform-accumulator. Output: 0.
```

The measured need line has a number. The command and the date are on the next line of the block. The code in these two repos shows no measured number for this choice.

## Option (a): add a local run line

Add one line to `/home/user/git/terraform-accumulator/README.md` under the heading `Build and run locally`.

The command that the README already runs is:

```
mvn -B verify
```

That text is already at lines 10 to 11. It does not match the pattern.

This new line matches the pattern. The shell still runs `mvn -B verify`. The words after `#` are a comment.

```
mvn -B verify # local run
```

Nathan confirmed this line on 2026-12-17.

## Option (b): keep the record

Keep the proposal block above as the record for `no_local_run` on the accumulator README. Do not add a local run line. The measured number is in the proposal block.

This file does not edit the accumulator README. The plugin README already has `./scripts/local-run.sh`.

## Date

2026-12-17 (draft).
