# Outline path marks: tests

Feature: in the Outline, a row that holds the active item is purple at the top level (old behavior).
Now the rows inside an expanded top-level row also show the trail:
- **bold** = this row has the active item somewhere below it (it is on the path),
- **bold + underline** = this row is a use of the active item (the match).
Top-level rows that reach the active item only through a chain (not directly) are bold, not purple.

Code: `OutlinePathMarks` (no SWT, computes the set of definitions that reach the active item),
`OutlineLabelProvider` (styled text, bold font from the tree font), `TerraArchOutlineView` (owner-draw label provider).

## Unit tests (no Eclipse)
`./run-unit-tests.sh` runs `OutlinePathMarksTest` (JUnit 4, needs ~/.m2 with junit 4.13.2).

## Benchmark of the search
`./run-bench.sh /path/large.tf` or `./run-bench.sh chain 3000`.

## UI tests (private Xvfb only, never on the user's screen)
Scripts `ui-*.sh` start their own Xvfb and Eclipse and need xdotool and ImageMagick. They have
fixed paths under `/home/nate/tmp/ta-outline` (copy `ide/` = an Eclipse with TerraArch installed;
swap `ide/plugins/net.TerraArch.editor_1.2.0.jar` for the build to test; start with `-clean`).
- `ui-start.sh TAG N [light|dark] [-clean]`, `ui-stop.sh TAG` (kills only that Eclipse and Xvfb)
- `ui-drive-outline.sh TAG N`: opens `fixtures/deep.tf`, clicks `var . target`, expand all, screenshots.
- `ui-perf-large.sh TAG N`: opens the 400 KB file, times the outline settling after selecting rows.
