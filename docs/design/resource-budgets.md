Status: decided by Nathan Tippy on 2026-12-23.

# Resource budgets

This file records measured memory and processor numbers for two hot paths.
It also records the two limits that Nathan Tippy chose on 2026-12-23.

Nathan Tippy choices:
- Memory limit: 256 MB for the whole Java process, for parsing and indexing.
- Index time limit: 50 ms for one index pass of the measured apis module.

All other numbers in this file are measurements, unless a line says it is a limit.

The numbers below are busy-PC numbers.
Load average at start: `4.78 4.37 2.68`.
Load average at end: `7.66 5.26 3.08`.
The rerun under the lock is pending.
`/tmp/r13-design/rerun.log` shows `wait_start` and no finished rerun.
`/tmp/r13-design/rerun-raw.txt` is absent.

Reproduce with:

```
flock /tmp/ta-heavy.lock tools/design-bench/measure-budget.sh
```

Limit check of the existing CSV, without a new benchmark:

```
tools/design-bench/measure-budget.sh --check docs/design/measurements/r13-budget-raw.csv
```

Raw numbers: `docs/design/measurements/r13-budget-raw.txt`.
Clean table: `docs/design/measurements/r13-budget-raw.csv`.
Summary: `docs/design/measurements/r13-budget-summary.txt`.
Limit check record: `docs/design/measurements/r13-limit-check.txt`.

## Machine and inputs

These lines are measurements.

Machine: DESKTOP-BP6PHOP, WSL, 8 CPUs, Intel Core i7-8650U.
JDK: OpenJDK 21.0.13.1.
Parser jar: `terra-arch/lib/terraform-parser.jar`.
Load average at start: `4.78 4.37 2.68`.
Load average at end: `7.66 5.26 3.08`.

Small input: copy of `accumulator/src/test/resources/corpus`, 12 `.tf` files, 981 bytes.
Large module input: copy of `backend-terraform/apis`, 6 `.tf` files, 16101 bytes.
Parse-only extra input: all 10 `backend-terraform` `.tf` files, 24328 bytes. That folder is not one Terraform module.
No `.tf` file in the two repos is larger than 6352 bytes (`backend-terraform/apis/main.tf`).
No module was downloaded.
No synthetic scaled input was used.

Each case ran 5 times in separate JVM runs.
Each JVM ran 20 warm-up passes, then 50 timed passes.

## Memory budget

These heap and RSS lines are measurements.

Measured peak heap used, median of 5 runs, includes JVM heap after class load:

- parse corpus: 37543304 bytes
- parse apis: 38853144 bytes
- parse all backend `.tf` files: 40230136 bytes
- index corpus: 40852512 bytes
- index apis: 40426008 bytes

Worst peak heap used: 41278600 bytes (parse of all backend `.tf` files).

Measured peak RSS, median of 5 runs, whole JVM process from `/usr/bin/time -v`:

- parse corpus: 100388 KB
- parse apis: 112680 KB
- parse all backend `.tf` files: 116872 KB
- index corpus: 114096 KB
- index apis: 117096 KB

Worst peak RSS: 120332 KB (index of `apis`).

The memory number is peak RSS of the headless JVM from `/usr/bin/time -v`.

Command that measured heap and RSS: the reproduce command above.
Heap comes from `MemoryMXBean` in `tools/design-bench/DesignBench.java`.
RSS comes from `/usr/bin/time -v`.

LIMIT: Nathan Tippy chose 256 MB for the whole Java process, for parsing and indexing.
256 MB is 262144 KB.
Worst measured RSS 120332 KB is at or under 256 MB.
This limit covers the headless Java process used for parsing and indexing.
The full Eclipse UI process was not measured.

## Processor budget

These processor lines are measurements, except the LIMIT line.

Processor metric used here: wall time per pass, and current-thread CPU time per pass.
Wall time is the number for the budget, because a user waits on wall time.

Measured wall ms per pass, median of 5 runs:

- parse corpus: 7.216 ms
- parse apis: 9.644 ms
- parse all backend `.tf` files: 9.918 ms
- index corpus: 6.729 ms
- index apis: 7.704 ms

Worst wall ms per pass: 20.749 ms (index of `apis`, run 2).

Measured CPU ms per pass, median of 5 runs:

- parse corpus: 5.012 ms
- parse apis: 5.598 ms
- parse all backend `.tf` files: 7.787 ms
- index corpus: 6.122 ms
- index apis: 6.517 ms

Worst CPU ms per pass: 12.629 ms (parse of all backend `.tf` files).

Command that measured processor time: the reproduce command above.

LIMIT: Nathan Tippy chose 50 ms for one index pass of the measured apis module.
Worst measured apis index wall 20.749 ms is at or under 50 ms.
This limit covers one index pass of that measured apis module.
Content assist, marker update, and schema fetch were not measured.

## Limit check of the busy-PC numbers

The check command is:

```
tools/design-bench/measure-budget.sh --check docs/design/measurements/r13-budget-raw.csv
```

On the existing CSV, worst peak RSS of all runs is 120332 KB.
That value is at or under 262144 KB.
Worst wall ms per pass for index apis is 20.74883934 ms.
That value is at or under 50 ms.
The recorded check is in `docs/design/measurements/r13-limit-check.txt`.

## What was not measured

- Full Eclipse UI process
- Content assist
- Marker update
- Schema fetch with tofu or terraform
- H2 open of `providers.mv.db`
- Git clone of a remote module
- Larger modules
- Any `.tf` file larger than 6352 bytes
