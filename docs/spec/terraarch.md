# Terra Architect — behavior spec

Status: DRAFT 1, 2026-12-01. Nathan Tippy reviews each rule. Version: 1.2.0.
Scope: the Eclipse plugin (this repo, `terra-arch/src/main`) and the parser library
(repo terraform-accumulator, `accumulator/src/main`, shipped as `terra-arch/lib/terraform-parser.jar`).
Tags: `r[impl <id>]` marks the owner code. `r[verify <id>]` marks a behavior test.
Status command: `tools/spec-status.sh` (see the end of this file).

## Editor and file types

r[editor.file-types]
The plugin opens files with the extensions .tf, .tofu, .tpl, .tfvars, and the names *.tftest.hcl and *.tofutest.hcl, in the Terra Architect editor.

r[editor.markers]
The plugin shows each parse error of a file as a problem marker on the line of the error.

## Parser (terraform-accumulator)

r[parse.full-run]
For a valid file, ParseBuffer.tokenizeDocument parses to the end of the file and returns true. It shows no marker and no red token.

r[parse.refuse-unclosed]
For a block with no closing brace, ParseBuffer.tokenizeDocument returns false or shows one or more markers.

r[parse.deterministic]
Two parses of the same text give the same result, the same markers and the same red tokens.

r[parse.no-throw]
ParseBuffer.tokenizeDocument does not throw to the caller for any byte input. On an internal error it logs the error and returns false.

r[parse.known-names]
The parser does not paint a valid name red. This includes provider names from required_providers, provider aliases, dynamic block iterators, and command = plan or apply in a run block.

## Content assist

r[assist.time-limit]
Content assist returns in 250 ms or less. When the work does not stop in 250 ms, content assist returns the fallback list.

r[assist.var-names]
After `var.`, content assist lists the variable names of all files in the module folder. This includes the unsaved text of the current file.

r[assist.code-only]
Content assist gives no proposal inside a comment, inside a plain string, or at an argument name.

r[assist.lexer-no-throw]
The content assist lexer does not throw for any input text.

r[assist.schema-probe]
The plugin runs `tofu providers schema` in a private probe folder. It does not open the backend or the state of the project.

## Outline, rename and quick fix

r[outline.path-marks]
The outline marks each container on the path from the file to the active item. A loop in the data does not stop the search.

r[rename.references]
Rename changes the name at the declaration and at each reference in the module folder.

r[quickfix.versions]
A quick fix sets the required Terraform version or the provider version to the value that the marker names.

r[menu.jump-to-def]
The command Jump To Definition opens the file that declares the name at the cursor. It selects the declaration.

r[rename.batch]
The command Batch Rename changes a set of names in one operation. It changes each declaration and each reference in the module folder.

r[outline.view]
The Terra Architect outline view shows the blocks of the module as a tree. A selection in the tree selects the block in the editor.

## Status

Run `tools/spec-status.sh <accumulator-repo>`. It prints one line for each rule: the rule id, the owner files, the verify files, and `ok`, `no-owner` or `no-test`.
It exits 1 when a rule has no owner or no test.
