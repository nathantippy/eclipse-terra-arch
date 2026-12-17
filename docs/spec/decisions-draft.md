Status: DRAFT for Nathan's review, 2026-12-17. Nothing in this file approves a rule.

This file proposes answers for ten open Spec decisions. Nathan reviews each answer. No answer here changes a rule, the code, or the Spec score. The current Spec row in `docs/v2v/PROGRESS.md` stays 6 until Nathan accepts text and a judge scores it again.

`docs/spec/terraarch.md` has 18 rule ids. Version there is 1.2.0. This draft does not bump that version.

## Summary

| # | Question | Recommended | Main Spec effect |
|---|----------|-------------|------------------|
| 1 | Fix the provider quick fix, or narrow the rule? | Narrow the rule. | Clears a 3.0-first fail for this rule. |
| 2 | What is E? | Six user entry points, not every extension. | Can make `Ee / E = 1.0`. |
| 3 | Step 8 verdict for 18 rules | 10 keep, 7 reword, 1 split, 0 drop. | Rewords clear false behavior claims. |
| 4 | Is the empty list the fallback list? | Yes. | Glossary term gains one meaning. |
| 5 | Add a parse size limit? | Yes, state that no cap exists. No number. | Coverage doubt can close. `Nn / N` stays 1/1 if this rule is not N. |
| 6 | One meaning for module folder | `ModuleFolders.configFolderFor`. | One glossary meaning. Code still differs until a later edit. |
| 7 | Are the two rename menus live commands? | No. Declare the two commands. | Rules stay true after the declaration. |
| 8 | Glossary for 8 terms | Eight entries, two sentences where the code splits a pair. | Needed for `Gg / Gt = 1.0` at row 10.0. |
| 9 | Who runs red-team passes, and when? | Operator challenges. Nathan resolves. Two dated passes. | `P >= 1` for row 8.0. `P >= 2` for row 9.0. |
| 10 | Who bumps the spec version, and when? | Nathan names the number in the same edit as rule text. | Clears `spec.no_version_bump` when text changes. |

Row checks below are from SKILL section 9.2. A check moves only after Nathan accepts the related text or code. This file does not apply those edits.

## 1. quickfix.versions

Question: Fix the provider half in code, or narrow the rule?

Evidence:

- `terra-arch/src/main/java/net/terraarch/quickfix/QuickFixerProviderVersion.java:121` builds an empty list.
- Lines 123-125 leave `storageCache.visitVersions` in comments, so no version is added.
- Lines 127-133 return that empty array.
- `terra-arch/src/main/java/net/terraarch/DeepReview.java:282` sets the marker text. The text names the provider. It names no version number.
- `DeepReview.java:263` is the Terraform marker. It names no version number.
- `QuickFixerTerraformVersion.java:82` returns five fixed strings: `~> 1.0.0`, `~> 0.15.0`, `~> 0.14.0`, `~> 0.13.0`, and `~> 0.12.0`.
- The rule in `docs/spec/terraarch.md:60` says the quick fix sets the version to the value that the marker names.

Options:

1. Restore `visitVersions` and keep the rule text.
2. Narrow the rule to the empty provider list and the five Terraform strings.
3. Change both markers so each names one version, and make both resolvers write that version.
4. Drop `r[quickfix.versions]`.

RECOMMENDED: option 2. The marker does not name a version number, and the provider method returns an empty array. Restoring `visitVersions` still does not make the marker name the version.

Proposed diff, not applied:

```
 r[quickfix.versions]
-A quick fix sets the required Terraform version or the provider version to the value that the marker names.
+A Terraform version quick fix writes one constraint from this list: ~> 1.0.0, ~> 0.15.0, ~> 0.14.0, ~> 0.13.0, ~> 0.12.0.
+A provider version quick fix returns no resolution.
```

Spec rows: The 3.0-first row is "a rule states a behavior that its owner code does not do." The current sentence can fail that row. Option 2 removes that fail for this rule. It does not raise Spec by itself. `T / R`, `P`, and `Qd` still block rows 7.0 through 10.0. Option 4 lowers `R` and can lower `T / R` and `O / R`.

## 2. Definition of E

Question: Is E every plugin.xml contribution, or only declared commands, menus, and views?

Evidence: `terra-arch/plugin.xml` has 18 extension elements. The lines are 8, 27, 40, 55, 77, 83, 92, and 164. The other lines are 189, 203, 229, 251, 261, 268, 275, 285, 294, and 333. This draft does not find 22 live extensions. Commented blocks are not counted. SKILL 9.2 defines E as public entry points. Those are commands, routes, exported functions, and message types.

The 18 points start with content type, marker type, presentation reconciler, and editor. They continue with marker resolution, preference page, menus, commands, context, and keys. They end with handlers, document setup, two product property blocks, perspective, outline adapter, product, and content assist.

`plugin.xml:172` declares one command, Jump To Definition. `plugin.xml:133` and `plugin.xml:143` are menus. They are not `<command` elements. See decision 7.

Options:

1. E is all 18 extension points.
2. E is declared commands, menus, and views only.
3. E is six entry points that a current rule names: editor, problem marker type, marker resolution, content assist, outline page, and Jump To Definition.
4. E is every public Java method in the parser jar.

RECOMMENDED: option 3. SKILL 9.2 asks for entry points a user or another plugin starts. Keys, content types, handlers, reconcilers, contexts, document setup, and product properties are wiring. They are not extra entry points.

Nathan chose option 3 on 2026-12-17.

The six, and the rule that names each:

1. Terra Architect editor, `plugin.xml:57`, `r[editor.file-types]`.
2. Problem marker type, `plugin.xml:27`, `r[editor.markers]`.
3. Marker resolution, `plugin.xml:78`, `r[quickfix.versions]`.
4. Content assist, `plugin.xml:335`, `r[assist.time-limit]`.
5. Outline page, `plugin.xml:286`, `r[outline.view]`.
6. Command Jump To Definition, `plugin.xml:172`, `r[menu.jump-to-def]`.

Proposed diff, not applied:

```
+## Entry points
+
+E counts six public entry points.
+The six are the Terra Architect editor, the problem marker type, and marker resolution.
+The six also include content assist, the outline page, and the command Jump To Definition.
+The preference page, the perspective, keys, and product text are not entry points.
```

Spec rows: `Ee / E = 1.0` is required at row 7.0. Under option 3 the six rules already name the six points, so that check can pass. Row 7.0 still needs `T / R >= 0.5`. This draft does not measure `T / R`. Option 1 sets E to 18. Only some rules name an extension. `Ee / E` can fall below 0.5, and the 6.0 row can fail. The preference page (`plugin.xml:84`) and the perspective (`plugin.xml:277`) stay out of E here. A judge who counts them makes `Ee / E` less than 1. That doubt stays open. See the doubts list.

## 3. Step 8 review

Question: For each of the 18 rules, is the verdict keep, reword, split, or drop?

Evidence is the rule line in `docs/spec/terraarch.md` and the owner line below. A keep means the sentence matches a code path found in this repo, or no line in this repo contradicts it. Parser behavior that lives only in `terra-arch/lib/terraform-parser.jar` is marked as unproven in the doubts list.

| Rule | Verdict | Reason |
|------|---------|--------|
| `editor.file-types` | keep | `plugin.xml:18` lists extensions `tf,tpl,tfvars,tofu` and patterns `*.tftest.hcl,*.tofutest.hcl`. |
| `editor.markers` | keep | `MarkerSpecs.java:44` adds one spec per error message. `DynamicMarkerSet.java:119` sets the line. |
| `parse.full-run` | split | The return value is `ParseBuffer.tokenizeDocument`. Markers and red tokens are editor paint. |
| `parse.refuse-unclosed` | keep | No line in `terra-arch/src` contradicts it. The method body is in the parser jar. |
| `parse.deterministic` | keep | No line in `terra-arch/src` contradicts it. The method body is in the parser jar. |
| `parse.no-throw` | keep | `ParseBuffer.tokenizeDocument` catches `Throwable`, logs `internal error`, and returns false. |
| `parse.known-names` | keep | No line in `terra-arch/src` contradicts the named cases. The tables are in the parser jar. |
| `assist.time-limit` | keep | `ContentAssistProcessor.java:44` waits 250 ms. Line 74 returns an empty array. Decision 4. |
| `assist.var-names` | reword | `ProjectSymbols.java:55` reads `.tf` and `.tofu` files only, not every file in the folder. |
| `assist.code-only` | reword | `CompletionEngine.java:97` returns no items outside code. `ContentAssistProcessor.java:86` then calls the older path. |
| `assist.lexer-no-throw` | reword | `HclLexer.java:90` calls `text.length()`. A null text throws. |
| `assist.schema-probe` | reword | `TofuSchemaSource.java:298` runs `providers`, `schema`, `-json`. Line 299 uses the project folder when the probe folder is null. |
| `outline.path-marks` | reword | `OutlinePathMarks.java:37` stops the search after 150000000 ns and keeps marks found so far. |
| `rename.references` | reword | The menu label is `Rename Field` at `plugin.xml:135`. The rule says `Rename`. |
| `quickfix.versions` | reword | Decision 1. The provider array is empty and the marker names no version. |
| `menu.jump-to-def` | keep | `JumpToDef.java:61` opens the file. Line 137 selects the span from `JumpToDefLookup.java:108`. |
| `rename.batch` | keep | `RenameRefactorBatch.java:71` builds one `CompositeChange` named `batch rename`. The rule already says Batch Rename. |
| `outline.view` | keep | `TerraArchOutlineView.java:253` selects the editor when the tree has focus. Line 258 calls `selectPositionInEditor`. |

Proposed diff, not applied. Keep rows are omitted.

```
 r[parse.full-run]
-For a valid file, ParseBuffer.tokenizeDocument parses to the end of the file and returns true. It shows no marker and no red token.
+For a valid file, ParseBuffer.tokenizeDocument reads each input byte and returns true.

+r[parse.clean-paint]
+For a valid file, the editor shows no marker and no red token.

 r[assist.var-names]
-After `var.`, content assist lists the variable names of all files in the module folder. This includes the unsaved text of the current file.
+After `var.`, content assist lists variable names from each .tf file and each .tofu file in the module folder.
+This includes the unsaved text of the current file.

 r[assist.code-only]
-Content assist gives no proposal inside a comment, inside a plain string, or at an argument name.
+The completion engine returns no proposal inside a comment, inside a plain string, or at an argument name.
+The processor then calls the older proposal path.

 r[assist.lexer-no-throw]
-The content assist lexer does not throw for any input text.
+HclLexer.scan does not throw for a non-null character sequence.

 r[assist.schema-probe]
-The plugin runs `tofu providers schema` in a private probe folder. It does not open the backend or the state of the project.
+The plugin runs tofu with arguments providers, schema, and -json.
+When tofu is absent, the plugin runs terraform with the same arguments.
+When the probe folder exists, the run uses that folder.
+When the probe folder is not created, the run uses the project folder.

 r[outline.path-marks]
-The outline marks each container on the path from the file to the active item. A loop in the data does not stop the search.
+The outline marks each parent definition on the path to the active item.
+A loop in the data does not stop the search.
+The search stops after 150 ms and keeps the marks it has.

 r[rename.references]
-Rename changes the name at the declaration and at each reference in the module folder.
+The command Rename Field changes the name at the declaration and at each reference in the module folder.

 r[quickfix.versions]
-A quick fix sets the required Terraform version or the provider version to the value that the marker names.
+A Terraform version quick fix writes one constraint from this list: ~> 1.0.0, ~> 0.15.0, ~> 0.14.0, ~> 0.13.0, ~> 0.12.0.
+A provider version quick fix returns no resolution.
```

Spec rows: Rewords aim at the 3.0-first row and at `Cf = 0` for row 8.0. The split adds `r[parse.clean-paint]`. That id has no owner tag and no test in this repo. `O / R` and `T / R` fall until tags exist. Row 9.0 needs both ratios high, so the split has a cost. `outline.path-marks` gains `150 ms`. That sentence is an N rule with a number. `assist.time-limit` is already `250 ms`. If both count, `Nn / N` can be 2/2. Row 9.0 needs `Nn / N = 1.0`. Row 8.0 needs `Nn / N >= 0.5`. No rule is dropped, so `R` does not fall from a drop. `Cl / R` stays a lint result. The proposed sentences were checked against the section 9.2 vague-word list and the 25-word limit.

## 4. assist.time-limit

Question: Is the empty list on timeout the fallback list in the rule?

Evidence:

- The rule says content assist returns the fallback list when work does not stop in 250 ms. `docs/spec/terraarch.md:37`.
- `ContentAssistProcessor.java:44` sets `LIMIT_MS` to 250.
- Line 66 calls `BoundedRunner.call` with fallback `null`.
- `BoundedRunner.java:47` returns that fallback on timeout.
- `ContentAssistProcessor.java:68` treats a null result as too slow. Line 74 returns `new ICompletionProposal[0]`.
- The same empty array is returned at line 89 when the call throws.
- No other list is built on the timeout path.

Options:

1. Yes. The empty array is the fallback list.
2. No. The runner fallback is null, so the rule needs a different list.
3. No. Change the code so the timeout returns a non-empty list.
4. Split the rule into timeout, busy, and throw. Each returns an empty array today.

RECOMMENDED: option 1. The only proposal list on the timeout path has length 0. Call that list the fallback list. The runner stores null. The processor turns null into the empty array before the user sees it.

Proposed diff, not applied. The rule sentence can stay. The glossary sentence is the change.

```
+The fallback list is the empty proposal array from ContentAssistProcessor.
+Content assist returns that array when assist work does not finish in 250 ms.
```

Spec rows: This is clarity. `Gg / Gt` is a row 10.0 check. Defining the term moves that check. It does not by itself move rows 6.0 through 9.0. The rule already has `250 ms`, so it already counts as N and as Nn.

## 5. Parse size or memory limit

Question: Is a size or memory limit rule missing for the parse path, and if yes what number and unit?

Evidence:

- `ParseBuffer.getPow2Buffer` in `terra-arch/lib/terraform-parser.jar` allocates a byte array. The length is the next power of two that can hold the input. The method has no maximum length.
- `ParseBuffer.tokenizeDocument` calls `setDataSizeLimit` with the input array length.
- `ParseState.setDataSizeLimit` stores that integer in field `byteLength`. It does not reject a long file.
- `CompletionEngine.java:69` caps proposals at 400 items. That cap is content assist, not the parse path.
- `OutlinePathMarks.java:37` uses 150 ms. That cap is the outline search, not the parse path.
- No `.java` file under `terra-arch/src/main` sets a maximum byte length for `tokenizeDocument`.

Options:

1. Do not add a rule. Leave the hole as a coverage doubt.
2. Add a rule that states the power-of-two buffer and that there is no maximum length. Add no number.
3. Add a numbered maximum. No such number exists in the code.
4. Reuse 400 items or 150 ms as the parse limit.

RECOMMENDED: option 2. A coverage hole exists. A number would be invented. The code grows a buffer to the next power of two and has no maximum.

Proposed diff, not applied:

```
+r[parse.no-size-cap]
+ParseBuffer.tokenizeDocument copies the file bytes into a buffer.
+The buffer length is the next power of two at or above the file length.
+The method has no maximum byte length.
```

Spec rows: This can close one coverage doubt. `Qd = 0` is required only at row 10.0. If a judge counts this rule as N, it has no number, so `Nn / N` falls below 1.0 and row 9.0 fails that check. The intended reading is that this rule states the absence of a limit. It is not an N rule. `assist.time-limit` remains the size-class N rule until `outline.path-marks` gains `150 ms` under decision 3. Option 3 would state a cap the code does not enforce, which can fail the 3.0-first row.

## 6. Module folder

Question: Does module folder mean the open file's folder, or the root module?

Evidence:

- `ModuleFolders.java:37` returns the configuration folder for a file.
- For a file that is not a test file, that folder is the parent of the file. Lines 37-45.
- A test file name ends in `.tftest.hcl`, `.tofutest.hcl`, `.tftest.json`, `.tofutest.json`, `.tfmock.hcl`, or `.tofumock.hcl`. Lines 16-19.
- A test file can sit in a folder with no `.tf` file and no `.tofu` file.
- When the folder above that one has a `.tf` file or a `.tofu` file, the method returns the upper folder. Lines 39-43.
- `IndexModuleFile.java:80` indexes that folder. Line 180 asserts it equals `module.moduleFolder`.
- `CompletionEngine.java:137` uses `getParentFile()` only. It does not call `configFolderFor`.
- `ProjectSymbols.java:19` says one Terraform module is one folder. Line 68 lists files in that folder. It does not walk child folders.
- `ProjectSymbols.java:55` keeps `.tf` and `.tofu` files only.
- `CompletionEngine.java:200` uses the words `root module` as the detail text for `path.root`. No scan uses that folder as the module folder.
- `RenameRefactor.java:161` compares `module.moduleFolder` with the open file's parent folder, not with `configFolderFor`. `RenameRefactorBatch.java:120` does the same.

Options:

1. The parent folder of the open file.
2. The folder `ModuleFolders.configFolderFor` returns.
3. The root module of the workspace.
4. Two terms, one for assist and one for rename.

RECOMMENDED: option 2. Index, jump, and `module.moduleFolder` already use that folder. `path.root` is a proposal label, not the scan root. Assist and the rename open-editor check still use the parent folder. They match option 2 for a normal file. They differ for a test file in a folder with no `.tf` or `.tofu` file.

Proposed diff, not applied. Spec text:

```
+The module folder is the folder ModuleFolders.configFolderFor returns for the open file.
+For a file that is not a test file, that folder is the parent of the file.
+A test file name ends in .tftest.hcl, .tofutest.hcl, .tftest.json, .tofutest.json, .tfmock.hcl, or .tofumock.hcl.
+When the test file parent has no .tf or .tofu file, and the folder above it has one, the module folder is that upper folder.
```

Proposed code diff, not applied. This aligns assist and rename with the same folder.

```
 CompletionEngine.java
-		File folder = currentFile == null ? null : currentFile.getAbsoluteFile().getParentFile();
+		File folder = currentFile == null ? null : ModuleFolders.configFolderFor(currentFile);

 RenameRefactor.java and RenameRefactorBatch.java
-					final File thisEditorsParentFolder = inputFile.getRawLocation().toFile().getAbsoluteFile().getParentFile();
+					final File thisEditorsParentFolder = ModuleFolders.configFolderFor(inputFile.getRawLocation().toFile());
```

Spec rows: One meaning raises clarity. `Gg / Gt = 1.0` is a row 10.0 check. Until the code diff lands, a test file can make `assist.var-names` differ from this meaning. That is a conflict. `Cf = 0` is required at row 8.0. Accept the glossary and the code diff together, or the conflict remains.

## 7. Rename Field and Batch Rename

Question: Are Rename Field and Batch Rename live commands?

Evidence:

- `plugin.xml:133` adds menu label `Rename Field` for id `tf.refactor.tools.commands.rename`.
- `plugin.xml:143` adds menu label `Batch Rename` for id `tf.refactor.tools.commands.rename.batch`.
- `plugin.xml:239` sets handler `net.terraarch.menu.RenameHandler` for the first id.
- `plugin.xml:243` sets handler `net.terraarch.menu.RenameHandlerBatch` for the second id.
- `plugin.xml:172` is the only `<command` element. Its id is `tf.refactor.tools.commands.jumpto`.
- A repo search for those two rename ids finds only the menu lines and the handler lines.
- `RenameHandler.java:37` calls `setBaseEnabled(true)`. `RenameHandlerBatch.java:36` does the same.
- This draft did not start Eclipse, so it does not report what the menu shows at runtime.

Options:

1. Yes. Menus plus handlers are enough to call them live.
2. No. Narrow the rules so they do not call these menus commands.
3. No today. Add the two `<command` elements so they become live. Keep the rules.
4. Drop `r[rename.references]` and `r[rename.batch]`.

RECOMMENDED: option 3. The rules name these actions, and the handler classes exist. The plugin does not declare the commands. Declare them so the menus and the rules name the same commands. Do not call them live before that declaration.

Proposed diff, not applied, inside the `org.eclipse.ui.commands` extension after the Jump To Definition command:

```
+		<command
+			name="Rename Field"
+			description="Rename the selected field"
+			id="tf.refactor.tools.commands.rename"/>
+		<command
+			name="Batch Rename"
+			description="Rename a set of names"
+			id="tf.refactor.tools.commands.rename.batch"/>
```

Spec rows: Until the commands exist, decision 2 leaves them out of E. After they exist, E grows by two. `r[rename.batch]` already names Batch Rename. `r[rename.references]` names it only after the decision 3 reword to `Rename Field`. Then `Ee / E` can stay 1.0 on the larger set. Option 2 avoids a code edit but makes the current rule sentences false, which can hit the 3.0-first row. Option 4 removes two rules that already have owner tags.

## 8. Glossary

Question: What is the one-sentence definition of each special term, taken from the code?

The eight terms are marker/red token, module folder, block, declaration, quick fix, fallback list, content assist, and parse error. Marker and red token are two paint paths, so that pair has two sentences.

Evidence:

- Marker: `DynamicMarkerSet.java:112` creates marker type `net.terraarch.problemmarker`. Line 119 sets `IMarker.LINE_NUMBER` when the line is greater than or equal to 0.
- Red token: `TypeColors.UNDEFINED` in `terraform-parser.jar` is RGB 255, 0, 0. `ReconcilerScanner.java:72` paints unknown text with that color.
- Module folder: decision 6, `ModuleFolders.java:37`.
- Block: `JumpToDefLookup.java:25` documents `blockPositionStart` and `blockPositionEnd` as the selected span.
- Declaration: `JumpToDefLookup.java:108` uses `blockPositionStart`. Line 109 uses `blockPositionEnd - blockPositionStart` as the length.
- Quick fix: `QuickFixer.java:15` returns resolutions from the marker attribute `QuickFixGenerator`. `plugin.xml:78` binds that generator to the marker type.
- Fallback list: decision 4, `ContentAssistProcessor.java:74`.
- Content assist: `ContentAssistProcessor.java:56` is `computeCompletionProposals`.
- Parse error: `MarkerSpecs.java:45` reads `selectedErrorMessage`. Lines 52-68 add one marker when the parse stops before the end and no error message is set.

Options:

1. Add the eight entries below.
2. Leave the terms in the rules and add no glossary.
3. Define only the terms that already disagree across rules.
4. Copy dictionary meanings and ignore the code.

RECOMMENDED: option 1. Each sentence below matches a code path cited above.

Proposed diff, not applied:

```
+## Glossary
+
+A marker is a problem marker of type net.terraarch.problemmarker on one line of a file.
+A red token is text painted in RGB 255, 0, 0 from TypeColors.UNDEFINED.
+The module folder is the folder ModuleFolders.configFolderFor returns for the open file.
+A block is a group of text that starts with a type name and ends at the matching closing brace.
+A declaration is the block that defines a name.
+Its span is blockPositionStart through blockPositionEnd.
+A quick fix is a marker resolution that edits the open file.
+The fallback list is the empty proposal array from ContentAssistProcessor.
+Content assist is the proposal list that ContentAssistProcessor.computeCompletionProposals returns.
+A parse error is a token block whose selectedErrorMessage is set.
+When the parse stops before the end and no token has that message, the editor adds one marker at the stop.
```

Spec rows: `Gt` is the count of special terms in rules. `Gg` is how many have one glossary entry. Row 10.0 needs `Gg / Gt = 1.0`. These entries cover the eight requested terms. They do not move rows 6.0 through 9.0 by themselves. `Qd` can fall for clarity doubts that were only about these words. `Qd = 0` is a row 10.0 check.

## 9. Red-team passes

Question: Who runs red-team passes for `P >= 2`, and when?

Evidence: SKILL 9.2 defines `P` as red-team passes with a date, the challenges, and a resolution for each. The machine check is the dated sections of the red-team record. Row 8.0 needs `P >= 1`. Row 9.0 needs `P >= 2`. No dated red-team section exists under `docs/spec/` today. `docs/v2v/PROGRESS.md` says step 8 has not started. The cap `security.automated_red_team` is a Security cap. It is not the Spec count `P`.

Options:

1. Nathan writes the challenges and the resolutions in one sitting.
2. The operator writes one challenge per rule. Nathan writes each resolution. Two dated passes.
3. An automated script writes the pass and sets `P`.
4. Wait for a full external audit before any pass counts.

RECOMMENDED: option 2. A pass needs a person who challenges and a person who resolves. Nathan already reviews each rule. He writes resolutions. He does not write the challenges for his own text. A tool does not sign the pass.

Proposed process, not applied. Each step is one action.

1. The challenger writes one challenge for each rule id.
2. Each challenge names a code line or a missing case.
3. Nathan writes one resolution for each challenge.
4. A resolution accepts a text change or rejects the challenge.
5. The record has a date, each challenge, and each resolution.

When:

1. Pass 1 covers the 18 rules before a version bump.
2. Pass 2 covers the rules after Nathan accepts text changes.
3. Spec row 8.0 needs one such pass.
4. Spec row 9.0 needs two such passes.

A section with an open challenge does not count. The record file is not created by this draft.

Spec rows: Zero passes today, so `P = 0`. Row 8.0 stays blocked on `P`. One finished pass can clear `P >= 1`. A second finished pass can clear `P >= 2` at row 9.0. Passes do not change `Ee / E`, `Nn / N`, or `Cl / R`.

## 10. Spec version bumps

Question: Who bumps the `docs/spec` version, and what trigger respects `spec.no_version_bump`?

Evidence: `docs/spec/terraarch.md:3` says `Version: 1.2.0` and that Nathan Tippy reviews each rule. SKILL section 7 says `spec.no_version_bump` applies when rule text changed after the code and the version did not change. The effect is Spec at most 7.9. This draft changes no rule text, so it does not bump the version.

Options:

1. The editor of the spec bumps the version in a later commit.
2. Nathan names the new number. The same edit that changes rule text sets that number.
3. Never bump while the spec is DRAFT.
4. Bump on every code commit, even when rule text is unchanged.

RECOMMENDED: option 2. The cap cares that rule text and the version move together when the text follows the code. Nathan reviews each rule, so Nathan names the number. The person who edits the file writes that number in the same edit.

Proposed process, not applied:

1. Nathan accepts a change to rule text.
2. The same edit sets a new Version number.
3. A wording-only change bumps the patch number.
4. A change that adds or removes a behavior bumps the minor number.
5. Nathan chooses the number.

Example only, not applied, if a later edit adds a behavior:

```
-Status: DRAFT 1, 2026-12-01. Nathan Tippy reviews each rule. Version: 1.2.0.
+Status: DRAFT 2, <date Nathan accepts>. Nathan Tippy reviews each rule. Version: 1.3.0.
```

Spec rows: The cap limits Spec to 7.9 even when a row says 8.0, 9.0, or 10.0. A bump in the same edit as the rule text clears the cap. The bump does not raise the row score. Option 3 leaves the cap on after the first accepted text change. Option 4 bumps when the cap does not ask for a bump.

## Doubts left open

These points are not resolved by this draft.

1. `parse.refuse-unclosed`, `parse.deterministic`, and `parse.known-names` are keep verdicts without a run of the parser. The bodies are in the jar. A contradicting line there would change the verdict.
2. A judge can put the preference page and the perspective into E. Then `Ee / E` is below 1 under decision 2.
3. A judge can count `r[parse.no-size-cap]` as N with no number. Then `Nn / N` is below 1.
4. `HclLexer.scan` has no `throw` keyword. Only the null case at line 90 is shown. Other inputs were not executed.
5. `ContentAssistProcessor.java:86` calls the older proposal path. This draft does not show whether that path returns items inside a comment.
6. Eclipse was not started. The runtime menu for an undeclared command id was not observed.
7. `ParseBuffer` and `ParseState.setDataSizeLimit` show no maximum length. Another class in the jar can still cap input. No such cap was found in `terra-arch/src/main`.
8. `valid file` is still undefined. It is not one of the eight glossary terms.
9. Accepting the module-folder glossary without the code diff leaves a conflict for test files.
10. The number 22 does not match the 18 `<extension` elements in `plugin.xml`.
