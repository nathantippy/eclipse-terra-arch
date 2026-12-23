Status: decided by Nathan Tippy on 2026-12-23.

# Resource budgets

This file records measured memory and processor numbers for two hot paths.
It also records the two limits that Nathan Tippy chose on 2026-12-23.

Nathan Tippy choices:
- Memory limit: 256 MB for the whole Java process, for parsing and indexing.
- Index time limit: 50 ms for one index pass of the measured apis module.

All other numbers in this file are measurements, unless a line says it is a limit.

This file has two measurement sets. Both sets are busy-PC numbers. Neither set is a quiet-PC run.

Set 1, first run:
Load average at start: `4.78 4.37 2.68`.
Load average at end: `7.66 5.26 3.08`.

Set 2, rerun under the lock, finished 2026-12-23 14:25:12 CT, exit 0:
The PC was still busy during set 2.
Load average at start: `9.54 12.02 12.74`.
Load average at end: `9.58 11.48 12.50`.
The 1-minute load average during the set 2 runs was 7.91 to 9.54, on 8 CPUs.
The 15-minute load average during the set 2 runs was 12.46 to 12.74.

The two sets, side by side (median of 5 runs):

| Case | Set 1 wall ms | Set 2 wall ms | Set 1 RSS KB | Set 2 RSS KB |
| --- | --- | --- | --- | --- |
| parse corpus | 7.216 | 5.857 | 100388 | 100156 |
| parse apis | 9.644 | 9.324 | 112680 | 114640 |
| parse backend-all-tf | 9.918 | 9.571 | 116872 | 116648 |
| index corpus | 6.729 | 8.557 | 114096 | 114060 |
| index apis | 7.704 | 12.633 | 117096 | 119136 |

Worst peak RSS over both sets: 122656 KB (set 2). The limit is 262144 KB. PASS.
Worst index apis wall over both sets: 25.67621768 ms (set 2). The limit is 50 ms. PASS.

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
Rerun raw numbers (set 2): `docs/design/measurements/r13-budget-rerun-raw.txt`.
Rerun summary (set 2): `docs/design/measurements/r13-budget-rerun-summary.txt`.
Rerun limit check (set 2): `docs/design/measurements/r13-budget-rerun-limit-check.txt`.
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

The check command for set 1 is:

```
tools/design-bench/measure-budget.sh --check docs/design/measurements/r13-budget-raw.csv
```

The check command for set 2 is:

```
tools/design-bench/measure-budget.sh --check docs/design/measurements/r13-budget-rerun-raw.txt 262144 50
```

| Limit | Set 1 worst | Set 2 worst | Worst over both sets | Result |
| --- | --- | --- | --- | --- |
| Peak RSS, 262144 KB | 120332 KB | 122656 KB | 122656 KB | PASS |
| Index apis wall, 50 ms | 20.74883934 ms | 25.67621768 ms | 25.67621768 ms | PASS |

Set 1, the existing CSV: worst peak RSS of all runs is 120332 KB.
That value is at or under 262144 KB.
Set 1: worst wall ms per pass for index apis is 20.74883934 ms.
That value is at or under 50 ms.
The recorded set 1 check is in `docs/design/measurements/r13-limit-check.txt`.

Set 2, the rerun raw file: worst peak RSS of all runs is 122656 KB.
That value is at or under 262144 KB.
Set 2: worst wall ms per pass for index apis is 25.67621768 ms.
That value is at or under 50 ms.
The recorded set 2 check is in `docs/design/measurements/r13-budget-rerun-limit-check.txt`.

## What was not measured

- Full Eclipse UI process
- Content assist
- Marker update
- Schema fetch with tofu or terraform
- H2 open of `providers.mv.db`
- Git clone of a remote module
- Larger modules
- Any `.tf` file larger than 6352 bytes
