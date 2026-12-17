# Headless tests for menu.jump-to-def

These tests cover `JumpToDefLookup.lookup`. `JumpToDef.execute` calls that method. It then calls `TerraArchActivator.getIFile` on the record in the hit. It then opens the editor with `selectPositionInEditor` (`IDE.openEditor` and `selectAndReveal`).

The spec rule says the command opens the file that declares the name at the cursor and selects the declaration. The tests check the file path, the offsets, and the record lookup returns. `hit.sdr.getFile()` is the absolute `a.tf` file in the test module. The tests do not open a file, and they do not select text. That editor half is still not tested headless.

`filePath` is the declaring file's path inside the module folder, so this module's declaration is `a.tf`. `sdr` is the same record whose `lookupDef` matched. `start` and `length` are the whole declaration block the command would select, not the name by itself. For `variable "x"` the block is bytes 0 through 16, and the name `x` is the byte at offset 10.

A cursor on `var` in `var.x` is moved onto `x` before the lookup, and the hit is the same declaration. A cursor inside `data.x` is also moved onto the second part, and the lookup is null: this parser does not treat the two-part form `data.x` as a declaration. An identifier that only ends in `data`, such as `mydata.x`, is not treated as that `data` prefix. A name with no declaration is null.

Run `./run-unit-tests.sh`. It needs Java 21, the parser jar `terra-arch/lib/terraform-parser.jar`, and the cached JUnit 4.13.2 jars in `~/.m2`. Build output goes under `/tmp`. The script deletes only the temp directory it created. The test deletes the module folder and cache file it created.
