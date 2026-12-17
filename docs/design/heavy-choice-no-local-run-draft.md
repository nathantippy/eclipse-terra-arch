# Heavy choice: no_local_run

Status: APPROVED by Nathan on 2026-12-17.

Nathan chose option (a) on 2026-12-17. Option (a) adds a real local run command to the terraform-accumulator README.

The README line is in `/home/user/git/wt-acc-run/README.md`:

```
./scripts/local-run.sh
```

The script builds the parser. Then it reads the sample `.tf` files in the repo. It prints one line per file. Each line has the file name and the block count. A sample run prints `locals.tf blocks=1` and `variable.tf blocks=1`.

The section 9.6 check on 2026-12-17, run in `/home/user/git/wt-acc-run`:

```
grep -cE 'cargo run|npm (run )?(dev|start)|dotnet run|gradlew? (bootRun|run)|mvn .*run|make (run|dev)|docker compose up|\./scripts/[A-Za-z0-9_/-]*(dev|local|run)' README.md
```

Count: 1.

The pattern matches. The heavy choice `no_local_run` does not fire. No measured need is needed.

Date: 2026-12-17.
