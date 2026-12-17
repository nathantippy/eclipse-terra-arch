# Outline view rows: tests

The outline shows the blocks of a module as a tree.
A selection in the tree selects a span in the editor.

`OutlineRows` computes the rows and the span.
It has no SWT code.
`ContentProviderTopDown` calls it for the tree.
`OutlineNode` calls it for the span length and the span start.

## Unit tests (no Eclipse)

`./run-unit-tests.sh` runs `OutlineRowsTest` (JUnit 4).
It needs Java and JUnit 4.13.2 in `~/.m2`.

The tests build a small module in a temp folder and read the rows.
The SWT tree drawing and the real editor selection are not tested headless.
