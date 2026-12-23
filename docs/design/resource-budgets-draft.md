Status: DRAFT for Nathan

# Resource budgets

This draft records measured memory and processor numbers for two hot paths.
The budget LIMIT is not decided.
A proposed limit is marked `proposed, not decided`.

Reproduce with:

```
flock /tmp/ta-heavy.lock tools/design-bench/measure-budget.sh
```

Raw numbers: `docs/design/measurements/r13-budget-raw.txt`.
Clean table: `docs/design/measurements/r13-budget-raw.csv`.
Summary: `docs/design/measurements/r13-budget-summary.txt`.

## Machine and inputs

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

Command that measured heap and RSS: the reproduce command above.
Heap comes from `MemoryMXBean` in `tools/design-bench/DesignBench.java`.
RSS comes from `/usr/bin/time -v`.

LIMIT: not decided.
Proposed, not decided: peak RSS of this headless JVM stays at or under 256 MB for these inputs.
Reason: the worst measured RSS is 120332 KB, and 256 MB leaves room for load noise.
This proposal does not cover the Eclipse UI process.

## Processor budget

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

LIMIT: not decided.
Proposed, not decided: one index of the `apis` module stays at or under 50 ms wall time on this machine.
Reason: the worst measured wall time is 20.749 ms, and 50 ms leaves room for load noise.
This proposal does not cover content assist, marker update, or schema fetch.

## What was not measured

- Full Eclipse UI process
- Content assist
- Marker update
- Schema fetch with tofu or terraform
- H2 open of `providers.mv.db`
- Git clone of a remote module
- Any `.tf` file larger than 6352 bytes
