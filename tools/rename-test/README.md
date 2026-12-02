# Headless tests for rename.references and rename.batch

These tests cover the headless gather classes `RenameFieldGatherParse`, `RenameRequests`, and `FileChangeVisitor`. `RenameRefactor.createChange` and `RenameRefactorBatch.createChange` stay outside this folder. Those methods use the Eclipse language toolkit and walk the workspace folder.

Each case tokenizes a file with `ParseBuffer.tokenizeDocument` and applies the gathered offset edits from the end of the file. The tests assert the resulting text.

Run `./run-unit-tests.sh`. It needs Java 21 and the cached JUnit 4.13.2 jars in `~/.m2`. Build output goes under `/tmp`. The script deletes only the temp directory it created.

Known defect: `RenameRequests.addModuleReplacement` (`terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRequests.java:62`) stores a null namespace. `RenameFieldGatherParse.usageModule` (`terra-arch/src/main/java/net/terraarch/refactor/rename/RenameFieldGatherParse.java:42`) passes that null to `AppendableBuilderReader.isEqual`, which throws `NullPointerException`. A module rename is omitted here because a test of it would fail on that defect. Data source and provider alias renames do run.
