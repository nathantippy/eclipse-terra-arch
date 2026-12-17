# Mutation runs

`tools/mutants.sh` runs PIT on two modules.

1. The accumulator module. The default path is `../terraform-accumulator`, next to this repo. You can pass another path as the first argument. The command runs in the `accumulator` folder.
2. `tools/assist-test`. This project compiles the classes in `net.terraarch.assist`.

The Maven command in each folder is `mvn -B test-compile org.pitest:pitest-maven:mutationCoverage`.

For each module the script prints generated, killed, survived, no coverage, and timed out. It then prints one ratio. The ratio is killed divided by (generated minus non viable). With `--only-assist` the accumulator is skipped, and the ratio uses the assist module only.

The timing test `PerformanceTest` is not part of the assist mutation run. PIT slows the code, so that test fails its time limit. `mvn test` still runs it.

## How to run

From the repo root:

```
tools/mutants.sh
tools/mutants.sh /path/to/terraform-accumulator
tools/mutants.sh --only-assist
```

You need Java 21 and Maven. The script uses `mvn` on PATH. If that command is missing, it uses `/home/user/tools/maven/bin/mvn` when that file exists.

A failed run prints `Next action:` and exits with a non-zero status.

## Not a required check

This script is a manual run. It is not a scheduled job. It is not a required check. The cap `mutants.manual_run` stays.
