# I/O scan

Date: 2026-12-18.
Scope: `~/git/wt/r12-plugin/terra-arch/src/main/java` and `~/git/wt/r12-acc/accumulator/src/main/java`.
Method: grep for file reads and writes, ProcessBuilder and Runtime, URL, URI, Socket and Http, DriverManager and jdbc:h2, Git.cloneRepository and Git.open, Desktop and xdg-open, and Eclipse IFile, TextFileChange, and IDocument.replace.
Each row maps to one boundary in `docs/security/threat-model.md`.

The plugin ships the editor sources and `terraform-parser.jar`. The accumulator backend stages (Accumulator, Fetch*, DBFactory, FetchRuleWeb) are not deployed. They are listed because the scan covered that tree.

No Socket or ServerSocket call was found in either tree.

## Plugin: terra-arch/src/main/java

| Entry | file:line | Kind | Boundary |
|-------|-----------|------|----------|
| Rename reads workspace file bytes | `terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRefactor.java:133` | IFile.getContents | B1 |
| Rename stores a TextFileChange | `terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRefactor.java:187` | TextFileChange | B1 |
| Batch rename reads workspace file bytes | `terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRefactorBatch.java:94` | IFile.getContents | B1 |
| Batch rename stores a TextFileChange | `terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRefactorBatch.java:146` | TextFileChange | B1 |
| Demo quick fix writes the document | `terra-arch/src/main/java/net/terraarch/quickfix/QuickFix.java:70` | IDocument.replace | B1 |
| Terraform version quick fix writes the document | `terra-arch/src/main/java/net/terraarch/quickfix/QuickFixerTerraformVersion.java:64` | IDocument.replace | B1 |
| Provider version quick fix writes the document | `terra-arch/src/main/java/net/terraarch/quickfix/QuickFixerProviderVersion.java:95` | IDocument.replace | B1 |
| Marker code reads workspace file bytes | `terra-arch/src/main/java/net/terraarch/index/DynamicMarkerSet.java:206` | IFile.getContents | B1 |
| Activator checks that a workspace file still reads | `terra-arch/src/main/java/net/terraarch/TerraArchActivator.java:357` | IFile.getContents | B1 |
| File backup copies a local file | `terra-arch/src/main/java/net/terraarch/file/FileUtil.java:63` | Files.copy | B1 |
| Assist trace appends a local file | `terra-arch/src/main/java/net/terraarch/proposals/ContentAssistProcessor.java:121` | Files.write | B1 |
| Schema cache read | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:182` | Files.newInputStream | B2 |
| Schema cache write | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:225` | Files.newOutputStream | B2 |
| Schema cache move into place | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:228` | Files.move | B2 |
| Probe folder drops an old providers link | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:259` | Files.delete | B2 |
| Probe folder reads a providers link | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:263` | Files.readSymbolicLink | B2 |
| Probe folder deletes a stale providers link | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:264` | Files.delete | B2 |
| Probe folder creates a providers link | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:265` | Files.createSymbolicLink | B2 |
| Probe folder creates a providers link when none exists | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:268` | Files.createSymbolicLink | B2 |
| Probe folder copies the lock file | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:275` | Files.copy | B2 |
| Probe folder reads the lock file | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:277` | Files.readAllBytes | B2 |
| Probe folder deletes a copied lock file | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:288` | Files.deleteIfExists | B2 |
| Probe folder writes probe.tf | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:291` | Files.write | B2 |
| Schema process | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:302` | ProcessBuilder | B2 |
| Assist reads a project .tf file | `terra-arch/src/main/java/net/terraarch/assist/ProjectSymbols.java:105` | Files.readAllBytes | B3 |
| Assist reads modules.json | `terra-arch/src/main/java/net/terraarch/assist/ProjectSymbols.java:158` | Files.readAllBytes | B3 |
| Marker parse of file bytes | `terra-arch/src/main/java/net/terraarch/index/DynamicMarkerSet.java:167` | ParseBuffer.tokenizeDocument | B3 |
| Paint parse of file bytes | `terra-arch/src/main/java/net/terraarch/presentation/ReconcilerScanner.java:206` | ParseBuffer.tokenizeDocument | B3 |
| Assist parse of file bytes | `terra-arch/src/main/java/net/terraarch/proposals/ContentAssistProcessor.java:164` | ParseBuffer.tokenizeDocument | B3 |
| Jump parse of file bytes | `terra-arch/src/main/java/net/terraarch/menu/JumpToDefLookup.java:91` | ParseBuffer.tokenizeDocument | B3 |
| Rename parse of file bytes | `terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRefactor.java:197` | ParseBuffer.tokenizeDocument | B3 |
| Batch rename parse of file bytes | `terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRefactorBatch.java:156` | ParseBuffer.tokenizeDocument | B3 |
| Rename handler parse of document bytes | `terra-arch/src/main/java/net/terraarch/menu/RenameHandler.java:66` | ParseBuffer.tokenizeDocument | B3 |
| Browser Desktop check | `terra-arch/src/main/java/net/terraarch/util/BrowserUtils.java:30` | Desktop | B5 |
| Browser Desktop open | `terra-arch/src/main/java/net/terraarch/util/BrowserUtils.java:32` | Desktop.browse and URI | B5 |
| Browser xdg-open | `terra-arch/src/main/java/net/terraarch/util/BrowserUtils.java:39` | ProcessBuilder | B5 |
| Default git checkout temp folder | `terra-arch/src/main/java/net/terraarch/TerraArchActivator.java:285` | Files.createTempDirectory | B6 |
| Quick fix reads .terraform.lock.hcl | `terra-arch/src/main/java/net/terraarch/quickfix/QuickFixerProviderVersion.java:205` | Files.readString | B7 |
| Schema fingerprint names the lock file | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:114` | File of .terraform.lock.hcl | B7 |
| Probe names the project lock file | `terra-arch/src/main/java/net/terraarch/assist/TofuSchemaSource.java:245` | File of .terraform.lock.hcl | B7 |
| Plugin builds the H2 URL | `terra-arch/src/main/java/net/terraarch/ProviderStoreFile.java:46` | jdbc:h2 | B8 |
| Plugin opens the local H2 file | `terra-arch/src/main/java/net/terraarch/ProviderStoreFile.java:62` | DriverManager | B8 |
| Plugin opens StorageCache on providers.mv.db | `terra-arch/src/main/java/net/terraarch/TerraArchActivator.java:100` | StorageCache.instance | B8 |

B4 has no Java I/O entry in these two trees. The update URL lives in `terra-arch-feature/feature.xml`. The jarsigner and upload steps live in `pom.xml` and `update-repo/pom.xml`.

## Accumulator library that ships in terraform-parser.jar

| Entry | file:line | Kind | Boundary |
|-------|-----------|------|----------|
| Index reads a module file from disk | `accumulator/src/main/java/com/javanut/terraform/structure/IndexFromDisk.java:19` | FileInputStream | B3 |
| File index reads a structure file | `accumulator/src/main/java/com/javanut/terraform/structure/StructureDataFileIndex.java:31` | FileInputStream | B3 |
| LocalRun reads a file for a parse | `accumulator/src/main/java/com/javanut/terraform/LocalRun.java:69` | Files.readAllBytes | B3 |
| BytesCollector writes parse bytes | `accumulator/src/main/java/com/javanut/terraform/parse/BytesCollector.java:24` | FileOutputStream | B3 |
| ParseState reads a build resource | `accumulator/src/main/java/com/javanut/terraform/parse/ParseStateBuild.java:19` | getResourceAsStream | B3 |
| GitUtil opens an existing clone | `accumulator/src/main/java/com/javanut/terraform/provider/gitfetch/GitUtil.java:59` | Git.open | B6 |
| GitUtil clones a module source | `accumulator/src/main/java/com/javanut/terraform/provider/gitfetch/GitUtil.java:75` | Git.cloneRepository | B6 |
| Module index clones a source URL | `accumulator/src/main/java/com/javanut/terraform/structure/StructureDataModuleProposals.java:238` | GitUtil.clone | B6 |
| StorageCache builds a file jdbc URL | `accumulator/src/main/java/com/javanut/terraform/structure/StorageCache.java:195` | jdbc:h2 | B8 |
| StorageCache opens the file database | `accumulator/src/main/java/com/javanut/terraform/structure/StorageCache.java:199` | DriverManager | B8 |
| StorageCache reads the init script resource | `accumulator/src/main/java/com/javanut/terraform/structure/StorageCache.java:216` | getResourceAsStream | B8 |
| StorageCache memory URL | `accumulator/src/main/java/com/javanut/terraform/structure/StorageCache.java:233` | jdbc:h2:mem | B8 |
| StorageCache opens the memory database | `accumulator/src/main/java/com/javanut/terraform/structure/StorageCache.java:238` | DriverManager | B8 |

## Accumulator backend, not deployed

| Entry | file:line | Kind | Boundary |
|-------|-----------|------|----------|
| Accumulator reads a source file | `accumulator/src/main/java/com/javanut/terraform/Accumulator.java:105` | FileInputStream | B3 |
| Accumulator builds a registry URL | `accumulator/src/main/java/com/javanut/terraform/Accumulator.java:140` | new URL | B6 |
| Accumulator builds a TFS URL | `accumulator/src/main/java/com/javanut/terraform/Accumulator.java:147` | new URL | B6 |
| Accumulator opens a random access file | `accumulator/src/main/java/com/javanut/terraform/Accumulator.java:150` | RandomAccessFile | B3 |
| Accumulator writes uniqueRepos.txt | `accumulator/src/main/java/com/javanut/terraform/Accumulator.java:207` | FileOutputStream | B3 |
| CollectProviders clones a repo | `accumulator/src/main/java/com/javanut/terraform/CollectProviders.java:126` | GitUtil.clone | B6 |
| CollectProviders reads a provider file | `accumulator/src/main/java/com/javanut/terraform/CollectProviders.java:322` | FileInputStream | B3 |
| CollectProviders reads a csv resource | `accumulator/src/main/java/com/javanut/terraform/CollectProviders.java:514` | getResourceAsStream | B3 |
| LookupProviders opens an HTTPS URL | `accumulator/src/main/java/com/javanut/terraform/provider/LookupProviders.java:43` | HttpsURLConnection | B6 |
| GenerateProviderList writes github-providers.csv | `accumulator/src/main/java/com/javanut/terraform/provider/gitfetch/GenerateProviderList.java:148` | FileOutputStream | B3 |
| GenerateProviderList writes knownProviderAuthors.csv | `accumulator/src/main/java/com/javanut/terraform/provider/gitfetch/GenerateProviderList.java:161` | FileOutputStream | B3 |
| GenerateProviderList clones a provider repo | `accumulator/src/main/java/com/javanut/terraform/provider/gitfetch/GenerateProviderList.java:205` | GitUtil.clone | B6 |
| GenerateProviderList opens an HTTPS URL | `accumulator/src/main/java/com/javanut/terraform/provider/gitfetch/GenerateProviderList.java:306` | HttpsURLConnection | B6 |
| FetchFromGitStage writes knownModuleAuthors.csv | `accumulator/src/main/java/com/javanut/terraform/stage/FetchFromGitStage.java:277` | FileOutputStream | B3 |
| FetchFromGitStage opens a local git folder | `accumulator/src/main/java/com/javanut/terraform/stage/FetchFromGitStage.java:490` | Git.open | B6 |
| FetchFromGitStage lists a local folder | `accumulator/src/main/java/com/javanut/terraform/stage/FetchFromGitStage.java:558` | Files.newDirectoryStream | B3 |
| FetchFromGitStage opens a local git folder again | `accumulator/src/main/java/com/javanut/terraform/stage/FetchFromGitStage.java:567` | Git.open | B6 |
| FetchFromGitStage clones a repo | `accumulator/src/main/java/com/javanut/terraform/stage/FetchFromGitStage.java:661` | Git.cloneRepository | B6 |
| FetchFilesWithPatternStage reads files | `accumulator/src/main/java/com/javanut/terraform/stage/FetchFilesWithPatternStage.java:234` | RandomAccessFile | B3 |
| RequestSourceStage writes module_uris.txt | `accumulator/src/main/java/com/javanut/terraform/stage/RequestSourceStage.java:180` | FileOutputStream | B3 |
| FetchRuleFileJoin reads an index file | `accumulator/src/main/java/com/javanut/terraform/inputs/FetchRuleFileJoin.java:18` | RandomAccessFile | B3 |
| FetchRuleWeb builds a page URL | `accumulator/src/main/java/com/javanut/terraform/inputs/FetchRuleWeb.java:102` | new URL | B6 |
| FetchRuleWeb opens HTTPS | `accumulator/src/main/java/com/javanut/terraform/inputs/FetchRuleWeb.java:115` | HttpsURLConnection | B6 |
| FetchRuleWeb builds a test URL | `accumulator/src/main/java/com/javanut/terraform/inputs/FetchRuleWeb.java:291` | new URL | B6 |
| FetchRuleWeb opens the test URL | `accumulator/src/main/java/com/javanut/terraform/inputs/FetchRuleWeb.java:292` | HttpsURLConnection | B6 |
| DBFactory reads schema.sql | `accumulator/src/main/java/com/javanut/terraform/db/DBFactory.java:32` | getResourceAsStream | B8 |
| DBFactory memory URL | `accumulator/src/main/java/com/javanut/terraform/db/DBFactory.java:48` | jdbc:h2:mem | B8 |
| DBFactory opens memory H2 | `accumulator/src/main/java/com/javanut/terraform/db/DBFactory.java:50` | DriverManager | B8 |
| DBFactory file URL | `accumulator/src/main/java/com/javanut/terraform/db/DBFactory.java:79` | jdbc:h2 | B8 |
| DBFactory opens file H2 | `accumulator/src/main/java/com/javanut/terraform/db/DBFactory.java:84` | DriverManager | B8 |
| HereDocTable reads a here-doc file | `accumulator/src/main/java/com/javanut/terraform/db/HereDocTable.java:34` | FileReader | B3 |

## Map of every boundary

| Boundary | I/O that crosses it |
|----------|---------------------|
| B1 | Workspace `.tf` reads and writes through IFile, TextFileChange, and IDocument.replace. Local backup and assist trace files. |
| B2 | Schema cache files, private probe folder files, and ProcessBuilder for `providers schema -json`. |
| B3 | File bytes that enter ParseBuffer, plus disk reads that load those bytes. |
| B4 | No Java I/O in the two source trees. Update site files are outside this scan. |
| B5 | Desktop.browse, URI, and ProcessBuilder xdg-open in BrowserUtils. |
| B6 | GitUtil.clone, Git.open, Git.cloneRepository, checkout temp folder, and backend HTTPS fetches. |
| B7 | Read of `.terraform.lock.hcl` text. The lock parse itself does no I/O. |
| B8 | jdbc:h2 and DriverManager for providers.mv.db, plus StorageCache. |
