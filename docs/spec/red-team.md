# Red team record

## Pass 1 (2026-12-18, review before Version 1.3.0)

This pass challenged the 18 rules of Version 1.2.0. Nathan resolved each challenge.

Challenge: quickfix.versions said the quick fix sets the version to the value that the marker names, but the markers name no version.
Resolution: reword the rule to match live code. The Terraform quick fix writes 5 fixed constraints. The provider quick fix reads .terraform.lock.hcl, then StorageCache.

Challenge: parse.full-run mixed the parser result and the editor paint, and the spec said nothing about file size.
Resolution: split the editor paint into parse.clean-paint and add parse.no-size-cap.

Challenge: "module folder" was not defined, and CompletionEngine, RenameRefactor and RenameRefactorBatch used getParentFile while indexing used ModuleFolders.configFolderFor.
Resolution: define module folder as ModuleFolders.configFolderFor and update the three classes.

Challenge: Rename Field and Batch Rename had menu items and handlers but no command elements, and entry points listed 6.
Resolution: declare both command elements and list 8 entry points.

Challenge: Parser rules were thought unproven because the parser shipped as a jar.
Resolution: cite the live terraform-accumulator source and the Round 10 tests. Keep E = 8 and document the excluded preference page and perspective. parse.no-size-cap states that no size cap exists, so it is not an N limit rule. N stays 2 (250 ms and 150 ms).

## Pass 2 (2026-12-18, verification of Version 1.3.0)

This pass challenged the 20 rules of Version 1.3.0.

Challenge: The two new rules raise the rule count to 20 and need real owners and real behavior tests.
Resolution: add impl tags and verify behavior tests for both. spec-status must show 20/20.

Challenge: The schema probe falls back to the project folder when it cannot create the probe folder. Does that open the backend or state?
Resolution: the command providers schema -json only reads installed provider binaries and never runs init, plan, or apply. A test checks the exact arguments.

Challenge: STE lint and glossary completeness.
Resolution: STE lint shows R=20 Cl=20 and the glossary defines all 10 terms.

Open challenges: 0.
