# Terra Architect MCP behavior spec

Status: DRAFT, 2026-12-21
Version: 0.1.0

Scope: a local MCP server for Terraform and OpenTofu workspaces. The server has two runtimes. The first runtime is a standalone CLI. The second runtime is an embedded Eclipse mode. Both runtimes share one pure-Java MCP core.

This spec is a draft. No MCP server exists in eclipse-terra-arch or terraform-accumulator today. A search for `mcp`, `MCP`, and `JSON-RPC` in eclipse-terra-arch found no match.

## Goal

An LLM client gets the same facts that a human gets in the Terra Architect IDE. The client also gets structured lists. The human often sees those facts only as paint, markers, or trees.

Default mode is read-only. Mutating tools stay off until the operator opts in.

## Relation to docs/spec/terraarch.md

`docs/spec/terraarch.md` is the approved behavior spec. Status: APPROVED, 2026-12-18. Approved by Nathan Tippy. Version: 1.3.0.

That spec has 20 Tracey rules:

1. `r[editor.file-types]`
2. `r[editor.markers]`
3. `r[parse.full-run]`
4. `r[parse.clean-paint]`
5. `r[parse.no-size-cap]`
6. `r[parse.refuse-unclosed]`
7. `r[parse.deterministic]`
8. `r[parse.no-throw]`
9. `r[parse.known-names]`
10. `r[assist.time-limit]`
11. `r[assist.var-names]`
12. `r[assist.code-only]`
13. `r[assist.lexer-no-throw]`
14. `r[assist.schema-probe]`
15. `r[outline.path-marks]`
16. `r[rename.references]`
17. `r[quickfix.versions]`
18. `r[menu.jump-to-def]`
19. `r[rename.batch]`
20. `r[outline.view]`

This MCP spec adds MCP behavior. This MCP spec does not change the approved `docs/spec/terraarch.md` spec. This MCP spec does not change those 20 Tracey rules.

MCP methods reuse the same parser, index, assist, rename gather, and quick-fix math that those rules already name. When an MCP method maps to a Tracey rule, the acceptance criteria name that rule.

## Dual-mode runtime contract

Both modes share one MCP core. Both modes default to read-only tools. Mutating tools need an explicit opt-in.

| Mode | Transport | Workspace | Live text | Mutate opt-in |
|------|-----------|-----------|-----------|---------------|
| Standalone CLI | MCP JSON-RPC 2.0 over stdio | `--workspace <dir>` | Disk text. Optional `text` overlay from the caller. | `--allow-mutate` |
| Embedded Eclipse | Streamable HTTP on `127.0.0.1` | Open Eclipse workspace | `WorkspaceText` reads the live dirty buffer when the file is open. | Eclipse preference |

### Standalone CLI

The operator starts `terraarch-mcp`. That wrapper finds `java`. It then runs `terraarch-mcp.jar`.

Java 21 is the single runtime dependency. The CLI needs no Eclipse install.

The process speaks MCP JSON-RPC 2.0 over stdio. The CLI opens no listen socket.

Required flag: `--workspace <dir>`. Every file path resolves under that root. A path that leaves the root is rejected.

Optional flag: `--allow-mutate`. Without this flag, mutating tools return `MCP_MUTATE_DISABLED`.

H2 stays a separate jar beside the MCP jar. H2 is not shaded into `terraform-parser.jar`. This matches ADR 0005.

The CLI uses its own H2 file in v1. Example path: `~/.terraarch/mcp/providers.mv.db`. The CLI does not open the Eclipse plugin state file. Separate files avoid an H2 file lock conflict with Eclipse.

The CLI opens H2 with the same local `jdbc:h2:` file URL rules as `ProviderStoreFile.buildJdbcUrl`. The URL rejects `;`, `jdbc:h2:tcp:`, `jdbc:h2:ssl:`, `INIT=`, and `jndi:`.

Schema cache for the CLI lives in a folder beside the MCP state. The cache uses the same binary format as `Schema.java` (MAGIC `TASC`). Probe rules stay the B2 rules from `docs/spec/terraarch.md` rule `r[assist.schema-probe]`.

`terraform-parser.jar` includes `GitUtil` classes. It does not include jgit classes. `module_fetch` needs jgit on the classpath, or the method stays unavailable.

### Embedded Eclipse mode

The plugin starts the MCP server when the workbench starts, or when a preference turns it on. The exact start trigger is a later implementation choice. The transport and the discovery file are locked.

Transport is Streamable HTTP. Bind address is `127.0.0.1` only. Port `0` means the OS picks a free port. A preference may set a fixed port.

Discovery writes `mcp-endpoint.json` under the plugin state location. The file holds `host`, `port`, and a per-session token. File mode is 0600. The server deletes the file on shutdown. A client sends the token on each request. A request with no valid token gets no session.

Live dirty buffer reads use a `WorkspaceText` adapter. If a Terra Architect editor has the file open, `WorkspaceText.read(path)` returns the live buffer text. If the file is not open, it returns disk bytes. This matches `IndexModuleFile.processOpenEditor` and `IndexModuleFile.documentChanged`.

Edits run only when the mutation preference is on. Mutating methods then apply through Eclipse workspace and LTK APIs. Rename uses `TextFileChange`. A quick fix uses `IDocument.replace`. Undo and dirty state stay in sync. This matches threat-model boundary B1.

The plugin has no `ServerSocket` today (`docs/security/io-scan.md`). Loopback MCP is a new I/O path. Trust Boundary B9 covers that path. See `docs/security/mcp-b9-boundary.md`. `docs/security/threat-model.md` is not changed yet.

### Common file inputs

File methods take:

- `workspace_root`: absolute path of the workspace root.
- `path`: path relative to that root.
- optional `text`: live buffer overlay. If `text` is absent, the server reads disk, or in Eclipse mode the open buffer.

The server rejects `.tfstate` files. The server rejects a path that leaves `workspace_root` after canonical resolve.

## MCP method catalog

Default mode is read-only. These methods are mutating and stay off until opt-in:

- `rename_apply`
- `rename_batch_apply`
- `quickfix_apply`
- `module_fetch`

Preview methods stay available in read-only mode.

Each method below lists name, purpose, inputs, structured output fields, mode, error codes, and acceptance criteria.

JSON-RPC transport errors use the common codes in the next major section. Method tables list the extra codes that the method can return.

### Workspace and Diagnostics

#### `workspace_open`

Purpose: open a workspace root, index module folders in memory, and report the session mode.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `workspace_root` | yes | Absolute path of the workspace root. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `ok` | true when the root opened. |
| `root` | Canonical workspace root. |
| `module_folders` | Array of module folder paths. |
| `file_count` | Count of Terra Architect files under the root. |
| `mode` | `standalone` or `eclipse`. |

Mode: read-only. The method indexes in memory. It does not write workspace files.

Error codes: `MCP_INVALID_PARAMS`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_INTERNAL`.

Acceptance criteria:

- A valid root returns `ok` true, the canonical `root`, `module_folders`, `file_count`, and `mode`.
- Standalone mode reports `mode` `standalone`. Eclipse mode reports `mode` `eclipse`.
- A missing or unreadable root returns an error. The server does not invent a root.
- Indexing maps to `IndexModuleFile` and `StructureDataModuleManager.indexModuleFolder`.

#### `workspace_list_files`

Purpose: list Terra Architect files in the workspace or in one module folder.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `workspace_root` | yes | Absolute path of the workspace root. |
| `module_folder` | no | Limit the list to one module folder. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `files` | Array of file records. |
| `files[].path` | Path relative to `workspace_root`. |
| `files[].kind` | One of `tf`, `tofu`, `tfvars`, `tpl`, `tftest.hcl`, `tofutest.hcl`, `lock`. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- The list includes files that `r[editor.file-types]` names: extensions `.tf`, `.tofu`, `.tpl`, `.tfvars`, and names `*.tftest.hcl` and `*.tofutest.hcl`.
- The list includes `.terraform.lock.hcl` with kind `lock`.
- The list omits generic `.hcl` files such as `terragrunt.hcl`.
- The list omits `.tfstate` files.
- Kind rules follow `ConfigFiles.isConfigName` and `ConfigFiles.isTestName`.
- A path that leaves the root is rejected.

#### `workspace_read_file`

Purpose: return file text. In Eclipse mode the default is the live dirty buffer when the file is open.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `path` | yes | Path relative to the workspace root. |
| `prefer_live_buffer` | no | Default true in Eclipse mode. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `path` | Path relative to the workspace root. |
| `text` | File text. |
| `source` | `buffer` or `disk`. |
| `dirty` | true when the live buffer differs from disk. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`.

Acceptance criteria:

- Eclipse mode with an open dirty editor returns `source` `buffer` and the unsaved text.
- A closed file returns `source` `disk`.
- Standalone mode reads disk unless the caller sends `text`.
- A `.tfstate` path returns `MCP_TFSTATE_FORBIDDEN`.
- A path that leaves the root returns `MCP_PATH_OUTSIDE_ROOT`.

#### `diagnostics_file`

Purpose: return parse diagnostics for one file as a structured list.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `path` | yes | Path relative to the workspace root. |
| `text` | no | Live buffer overlay. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `parsed_to_end` | true when the parser reads the file to the end. |
| `diagnostics` | Array of diagnostic records. |
| `diagnostics[].message` | Marker text. |
| `diagnostics[].char_start` | Start character offset. |
| `diagnostics[].char_stop` | Stop character offset. |
| `diagnostics[].line` | Line of the error. |
| `diagnostics[].severity` | Severity of the marker. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`, `MCP_PARSE_FAILED`.

Acceptance criteria:

- Each parse error appears as a diagnostic on the line of the error. This maps to `r[editor.markers]` and `MarkerSpecs.specsFor`.
- Extra or missing braces can add `Syntax error after this point`.
- Invalid characters get a diagnostic.
- `ParseBuffer.tokenizeDocument` does not throw to the caller. This maps to `r[parse.no-throw]`.
- Two calls on the same text give the same diagnostics. This maps to `r[parse.deterministic]`.

#### `diagnostics_module`

Purpose: return one module report, including loops, invalid characters, and missing versions.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `diagnostics` | Array of diagnostic records for the module. Records include loops, invalid characters, missing Terraform `required_version`, and missing provider versions. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- A loop in locals or other references appears as a looping-segment diagnostic. The scan maps to `StructureDataModule.scanForLoop` and `DeepReview.runPrimaryActions`.
- Missing Terraform `required_version` appears as a warning diagnostic.
- Missing provider versions appear as warning diagnostics.
- The method does not write markers to disk. Eclipse marker write stays in `DynamicMarkerSet`. MCP collects records through `DiagnosticSink`.

#### `diagnostics_tokens`

Purpose: return token spans and unknown-name flags. The human sees these as syntax paint and red tokens.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `path` | yes | Path relative to the workspace root. |
| `text` | no | Live buffer overlay. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `spans` | Array of token spans. |
| `spans[].start` | Start offset. |
| `spans[].stop` | Stop offset. |
| `spans[].color` | `TypeColors` name. |
| `spans[].undefined` | true when the color is `TypeColors.UNDEFINED`. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`, `MCP_PARSE_FAILED`.

Acceptance criteria:

- A valid file has no span with `undefined` true. This maps to `r[parse.clean-paint]`.
- The parser does not mark a valid name as undefined. This maps to `r[parse.known-names]`.
- Color ids come from `DocumentTokenMap`, `TypeColors`, and `ThemeColors`.
- A parse that stops early keeps the last good spans after that point, matching editor paint.

### Navigation and Symbols

#### `symbols_module`

Purpose: return the module symbol lists that the outline tree shows.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `overlays` | no | Array of `{path, text}` live overlays. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `variables` | Variable records. |
| `locals` | Local records. |
| `outputs` | Output records. |
| `modules` | Module records. |
| `resources` | Resource records. |
| `data` | Data source records. |

Each record has `name`, `type`, `path`, `start`, and `length`.

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Names come from the `.tf` and `.tofu` files in the module folder.
- An overlay replaces disk text for that path.
- Records map to `ProjectSymbols` and `StructureDataModule`.

#### `outline_module`

Purpose: return outline rows with unused, loop, and path-mark flags.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `active_path` | no | File of the active item. |
| `caret_offset` | no | Caret offset in `active_path`. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `rows` | Array of outline rows. |
| `rows[].type` | Block type. |
| `rows[].name` | Block name. |
| `rows[].category` | Outline category. |
| `rows[].path` | File path. |
| `rows[].start` | Start offset. |
| `rows[].length` | Length. |
| `rows[].unused` | true when the definition has no usage. |
| `rows[].looped` | true when the row is a loop row. |
| `rows[].path_mark` | true when the row is a container on the path to the active item. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Rows map to `OutlineRows` plain `Row` values and to `r[outline.view]`.
- Unused definitions have `unused` true. This maps to `StructureDataModule.hasDefUsages`.
- Loop rows have `looped` true. This maps to `OutlineRows.loopMark`.
- Path marks follow `r[outline.path-marks]`. A loop in the data does not stop the search. The search stops after 150 ms and keeps the marks found so far.

#### `goto_definition`

Purpose: return the declaration span for the name at an offset.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `path` | yes | Path relative to the workspace root. |
| `offset` | yes | Character offset in the file. |
| `text` | no | Live buffer overlay. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `found` | true when a declaration exists. |
| `file_path` | File of the declaration. |
| `start` | Start offset of the declaration. |
| `length` | Length of the declaration. |
| `name` | Declared name. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`.

Acceptance criteria:

- A usage of a declared name returns `found` true and the declaration span. This maps to `r[menu.jump-to-def]` and `JumpToDefLookup.lookup`.
- The lookup returns `JumpToDefLookup.Hit` fields `filePath`, `start`, and `length`.
- The method jumps from a usage to a definition. It does not jump from a definition to usages.
- A name with no declaration returns `found` false.

#### `find_references`

Purpose: return the definition span and each usage of a name. The human IDE has no Find References command. This method uses the outline usage index.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `kind` | yes | Symbol kind. |
| `name` | yes | Symbol name. |
| `category` | no | Optional category. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `definition` | Definition span with `path`, `start`, and `length`. |
| `usages` | Array of usage spans. |
| `usages[].path` | File path. |
| `usages[].start` | Start offset. |
| `usages[].length` | Length. |
| `unused` | true when the definition has no usage. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Usages map to `StructureDataModule.visitDefUsages`.
- An unused definition returns `unused` true and an empty `usages` array.
- The method does not require a Find References Eclipse command. That command does not exist.

#### `hover_symbol`

Purpose: return name, kind, type, and schema docs for the symbol at an offset. The human IDE has no Terraform hover today.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `path` | yes | Path relative to the workspace root. |
| `offset` | yes | Character offset. |
| `text` | no | Live buffer overlay. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `name` | Symbol name. |
| `kind` | Symbol kind. |
| `type` | Type text when known. |
| `description` | Description text when known. |
| `required` | true when the schema marks the attribute required. |
| `schema_state` | Schema load state. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`.

Acceptance criteria:

- Attribute docs come from `Schema.Attr` fields `type`, `description`, `required`, `optional`, and `computed`.
- Local names can use `FileSymbols.Sym` fields `type` and `description`.
- `HoverProvider` is leftover `.project` nature hover. It is not a Terraform hover. This method does not call that class.
- When schema is not ready, `schema_state` reports that state. The method still returns the name when the index knows it.

### Schema and Completion

#### `complete_at`

Purpose: return the same completion names that Ctrl+Space shows, with detail text.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `path` | yes | Path relative to the workspace root. |
| `offset` | yes | Character offset. |
| `text` | yes | Current file text. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `recognized` | true when the engine recognizes a completion site. |
| `replace_start` | Start offset of the replace range. |
| `replace_length` | Length of the replace range. |
| `items` | Array of completion items. |
| `items[].text` | Insert text. |
| `items[].display` | Display text. |
| `items[].detail` | Detail text. |
| `items[].kind` | Item kind. |
| `items[].note` | Optional note. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`.

Acceptance criteria:

- After `var.`, the result lists variable names from the module folder, including unsaved text of the current file. This maps to `r[assist.var-names]`.
- A comment, a plain string, or an argument name returns no proposal. This maps to `r[assist.code-only]`.
- `HclLexer.scan` does not throw for a non-null character sequence. This maps to `r[assist.lexer-no-throw]`.
- The engine is `CompletionEngine.compute(text, offset, file)`.
- IDE content assist returns in 250 ms or less (`r[assist.time-limit]`). MCP `complete_at` uses no 250 ms UI cut unless the caller asks for a time limit.
- Known assist limits stay: function names, block argument names, and `for` loop variables are not completed. Attributes of `var.x.` and `local.x.` are not completed.

#### `schema_status`

Purpose: report provider schema load state for a module folder.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `state` | One of `READY`, `LOADING`, `NOT_INITIALIZED`, `NO_CLI`, `FAILED`. |
| `message` | Status text. |
| `providers` | Map of provider schema status. |

Mode: read-only. The method may start the same B2 probe that the IDE starts.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_SCHEMA_UNAVAILABLE`.

Acceptance criteria:

- State values match `SchemaSource.Result`.
- A folder with no `.terraform` reports `NOT_INITIALIZED`.
- The probe follows `r[assist.schema-probe]`: `tofu providers schema -json`, or `terraform` with the same arguments if tofu is absent. It never runs init, plan, or apply. It does not open the backend or the state of the project.
- Timeout is 180 seconds, matching `AssistService`.

#### `schema_resource`

Purpose: return full attribute docs for one resource or data source type.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `kind` | yes | `resource` or `data`. |
| `type` | yes | Resource or data source type. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `attrs` | Array of attribute records. |
| `attrs[].name` | Attribute name. |
| `attrs[].type` | Attribute type. |
| `attrs[].description` | Description. |
| `attrs[].required` | Required flag. |
| `attrs[].optional` | Optional flag. |
| `attrs[].computed` | Computed flag. |
| `attrs[].nested_blocks` | Nested block records. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_SCHEMA_UNAVAILABLE`.

Acceptance criteria:

- Records map to `Schema.resource` and `Schema.dataSource`.
- Attribute fields match `Schema.Attr`: `type`, `description`, `required`, `optional`, and `computed`.
- When schema is not `READY`, the method returns `MCP_SCHEMA_UNAVAILABLE` or an empty attr list with the current schema state. It does not invent attributes.

#### `schema_refresh`

Purpose: start or wait for the background schema load.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `state` | Schema load state after the call. |
| `message` | Status text. |

Mode: read-only for workspace files. The method runs the B2 subprocess. It does not run init.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_SCHEMA_UNAVAILABLE`.

Acceptance criteria:

- The load maps to `TofuSchemaSource` and `AssistService.warm`.
- Command arguments stay `providers`, `schema`, and `-json` (`TofuSchemaSource.runCli`).
- The command runs in a private probe folder when that folder can be built.
- The method never runs init, plan, or apply.
- The caller can wait for `READY`. The human IDE may complete before the schema arrives. MCP can wait.

### Refactoring and Quick Fixes

#### `rename_preview`

Purpose: compute rename edits without writing files.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `kind` | yes | Symbol kind. |
| `old_name` | yes | Current name. |
| `new_name` | yes | New name. |
| `category` | no | Optional category. |
| `overlays` | no | Live overlays. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `edits` | Array of planned edits. |
| `edits[].path` | File path. |
| `edits[].offset` | Start offset. |
| `edits[].length` | Length to replace. |
| `edits[].new_text` | Replacement text. |
| `warnings` | Array of warning strings. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Edits cover the declaration and each reference in the module folder. This maps to `r[rename.references]` and `RenameFieldGatherParse`.
- Open editor text is used when a file is open.
- The method writes no file.
- `tools/rename-test/README.md` records a module-rename defect. Current `RenameFieldGatherParse.usageModule` guards a null namespace. Headless tests still omit module rename. Preview must not claim module rename is proven by those tests.

#### `rename_batch_preview`

Purpose: compute a combined edit set for a batch of renames, without writing files.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `renames` | yes | Array of `{kind, old_name, new_name, category}`. |
| `overlays` | no | Live overlays. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `edits` | Combined array of planned edits with `path`, `offset`, `length`, and `new_text`. |
| `warnings` | Array of warning strings. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- The plan maps to Batch Rename and `r[rename.batch]`.
- Each rename changes the declaration and each reference in the module folder.
- The method writes no file.

#### `quickfix_list`

Purpose: list version quick-fix offers for a module folder.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `fixes` | Array of fix records. |
| `fixes[].id` | Fix id. |
| `fixes[].path` | File path. |
| `fixes[].label` | Human label. |
| `fixes[].kind` | `terraform_version` or `provider_version`. |
| `fixes[].versions` | Offered version strings. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- A missing Terraform version offers `~> 1.0.0`, `~> 0.15.0`, `~> 0.14.0`, `~> 0.13.0`, or `~> 0.12.0`. This maps to `r[quickfix.versions]`.
- A missing provider version reads `.terraform.lock.hcl` in the module folder or the project root.
- When no lock file names the provider, versions come from `StorageCache`.
- The demo class `QuickFix` is not a live product fix. It does not appear in this list.

#### `quickfix_preview`

Purpose: return the splice that a version quick fix would apply.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `fix_id` | one of two forms | Id from `quickfix_list`. |
| `path` | other form | File path. |
| `kind` | other form | `terraform_version` or `provider_version`. |
| `version` | other form | Chosen version string. |

The caller sends `fix_id`, or sends `{path, kind, version}`.

Structured output fields:

| Field | Meaning |
|-------|---------|
| `edit` | Object with `offset`, `length`, and `new_text`. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- The edit comes from `VersionQuickFixEdit.editFor`.
- The splice matches the edit math that the IDE applies.
- The method writes no file.

#### `rename_apply`

Purpose: apply a rename plan to workspace files.

Inputs: same as `rename_preview`, plus `confirm` true.

Structured output fields:

| Field | Meaning |
|-------|---------|
| `applied` | true when the edits were written. |
| `edits` | Applied edit records. |
| `dirty_paths` | Paths that stayed dirty in Eclipse mode, when that state applies. |

Mode: mutating. Off by default.

Error codes: `MCP_MUTATE_DISABLED`, `MCP_CONFIRM_REQUIRED`, `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Without `--allow-mutate` or the Eclipse mutation preference, the method returns `MCP_MUTATE_DISABLED` and writes no file.
- `confirm` must be true. Otherwise the method returns `MCP_CONFIRM_REQUIRED`.
- Eclipse mode applies through LTK `TextFileChange`, matching `RenameRefactor` and B1.
- Standalone mode writes files only after opt-in.
- The applied names match `r[rename.references]`.

#### `rename_batch_apply`

Purpose: apply a batch rename plan to workspace files.

Inputs: same as `rename_batch_preview`, plus `confirm` true.

Structured output fields:

| Field | Meaning |
|-------|---------|
| `applied` | true when the edits were written. |
| `edits` | Applied edit records. |
| `dirty_paths` | Paths that stayed dirty in Eclipse mode, when that state applies. |

Mode: mutating. Off by default.

Error codes: `MCP_MUTATE_DISABLED`, `MCP_CONFIRM_REQUIRED`, `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Without mutate opt-in, the method returns `MCP_MUTATE_DISABLED` and writes no file.
- `confirm` must be true.
- Eclipse mode applies through workspace and LTK APIs.
- The applied names match `r[rename.batch]`.

#### `quickfix_apply`

Purpose: apply one version quick-fix splice.

Inputs: same as `quickfix_preview`, plus `confirm` true.

Structured output fields:

| Field | Meaning |
|-------|---------|
| `applied` | true when the edit was written. |
| `edit` | Applied edit with `offset`, `length`, and `new_text`. |

Mode: mutating. Off by default.

Error codes: `MCP_MUTATE_DISABLED`, `MCP_CONFIRM_REQUIRED`, `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Without mutate opt-in, the method returns `MCP_MUTATE_DISABLED` and writes no file.
- `confirm` must be true.
- Eclipse mode applies with `IDocument.replace`, matching `QuickFixerTerraformVersion` and B1.
- The written constraint follows `r[quickfix.versions]`.

### Provider and Module Intelligence

#### `lockfile_versions`

Purpose: return structured provider versions from `.terraform.lock.hcl` text.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `project_root` | no | Project root, used when the module lock is absent. |
| `provider` | no | Limit the result to one provider. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `providers` | Array of provider records. |
| `providers[].address` | Provider address. |
| `providers[].version` | Locked version. |
| `providers[].constraints` | Constraint text. |
| `providers[].source` | `module_lock` or `project_lock`. |

Mode: read-only. The method parses text only. It does not write. It does not run a command.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Parse maps to `LockFileVersions.parse` and `LockFileVersions.select`, and to threat-model boundary B7.
- A missing lock file returns an empty `providers` array. It does not start a network fetch.

#### `provider_store_versions`

Purpose: return fallback provider versions from the local H2 store.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `provider` | yes | Provider name. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `versions` | Array of version strings. |
| `h2_available` | true when the H2 driver and the local file opened. |
| `db_path` | Path of the H2 file that this process opened. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_H2_UNAVAILABLE`.

Acceptance criteria:

- Versions map to `StorageCache.visitVersions`.
- Standalone mode reports the CLI file, for example `~/.terraarch/mcp/providers.mv.db`.
- Eclipse mode reports the plugin state file `providers.mv.db`.
- The JDBC URL stays a local embedded `jdbc:h2:` file URL. This maps to B8.
- When H2 is missing, `h2_available` is false. The method does not invent versions.

#### `module_sources`

Purpose: list module blocks, sources, and index state.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `modules` | Array of module records. |
| `modules[].name` | Module name. |
| `modules[].source` | Source string. |
| `modules[].indexed` | true when the module is indexed. |
| `modules[].local_path` | Local path when known. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Records map to module blocks and `moduleIndexed`.
- The method does not clone a git source. Clone is `module_fetch`.

#### `module_outputs`

Purpose: list outputs of a named module, as content assist does after `module.net.`.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `module_name` | yes | Module name. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `outputs` | Array of output names. |
| `note` | Text when the module is not initialized. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_MODULE_NOT_INDEXED`.

Acceptance criteria:

- When the module is indexed, `outputs` lists the output names.
- When the module is not initialized, `note` says so. The method does not fetch the module.

#### `module_fetch`

Purpose: fetch and index a remote module source, the same way the IDE job `Fetch module` does.

Inputs:

| Field | Required | Meaning |
|-------|----------|---------|
| `module_folder` | yes | Module folder path. |
| `module_name` | yes | Module name. |
| `confirm` | yes | Must be true. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `ok` | true when fetch and index succeeded. |
| `checkout_path` | Checkout folder path. |
| `indexed` | true when the module is indexed after the fetch. |

Mode: mutating. The method writes a checkout folder and may use the network. Off by default.

Error codes: `MCP_MUTATE_DISABLED`, `MCP_CONFIRM_REQUIRED`, `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_MODULE_NOT_INDEXED`, `MCP_FETCH_UNAVAILABLE`.

Acceptance criteria:

- Without mutate opt-in, the method returns `MCP_MUTATE_DISABLED` and starts no clone.
- `confirm` must be true.
- Git sources follow `StructureDataModuleProposals.gitURL`: `git::`, `github.com/`, and `https://github.com/`.
- `GitUtil.clone` keeps submodules off. This maps to B6.
- Eclipse checkout uses `getCheckoutFolder`: saved `checkout-folder` or temp folder `terraarch_working`.
- Standalone `module_fetch` needs jgit on the classpath. Without jgit, the method returns `MCP_FETCH_UNAVAILABLE`.

## Common error codes

JSON-RPC 2.0 transport codes:

| Code | Name | When |
|------|------|------|
| -32700 | Parse error | The request is not valid JSON. |
| -32600 | Invalid Request | The JSON is not a valid JSON-RPC request. |
| -32601 | Method not found | The method name is unknown. |
| -32602 | Invalid params | A required field is missing or has the wrong type. |
| -32603 | Internal error | The server failed inside a method. |

MCP application codes. The server returns these as JSON-RPC error `data.code` strings:

| Code | When |
|------|------|
| `MCP_INVALID_PARAMS` | A field value is present but not usable. |
| `MCP_WORKSPACE_NOT_OPEN` | A method needs an open workspace and none is open. |
| `MCP_PATH_OUTSIDE_ROOT` | A path leaves the workspace root after canonical resolve. |
| `MCP_FILE_NOT_FOUND` | The path is inside the root and the file or folder is absent. |
| `MCP_TFSTATE_FORBIDDEN` | The path names a `.tfstate` file. |
| `MCP_MUTATE_DISABLED` | A mutating method ran without `--allow-mutate` or the Eclipse preference. |
| `MCP_CONFIRM_REQUIRED` | A mutating method ran without `confirm` true. |
| `MCP_PARSE_FAILED` | Parse could not produce a result. The parser still does not throw (`r[parse.no-throw]`). |
| `MCP_SCHEMA_UNAVAILABLE` | Schema is not `READY` and the method needs schema attributes. |
| `MCP_H2_UNAVAILABLE` | The H2 driver or the local store file is not available. |
| `MCP_MODULE_NOT_INDEXED` | The named module is not indexed. |
| `MCP_FETCH_UNAVAILABLE` | `module_fetch` cannot run because jgit is absent. |
| `MCP_UNAUTHORIZED` | Eclipse mode request has no valid per-session token. |
| `MCP_ORIGIN_REJECTED` | Eclipse mode request failed the Origin check. |

Standalone stdio has no Origin header and no bearer token. `MCP_UNAUTHORIZED` and `MCP_ORIGIN_REJECTED` apply to Eclipse Streamable HTTP.

## Non-goals in v1

- No formatter. No `format_document` method. The product has no formatter class, no format command, and no `ISourceViewer` format action.
- No generic `.hcl` language. Files such as `terragrunt.hcl`, Packer, and Nomad are outside this language.
- No shared H2 `AUTO_SERVER`. Eclipse and the CLI do not share one `providers.mv.db` in v1.
- No remote network bind. Eclipse mode binds `127.0.0.1` only. Standalone mode uses stdio only.
- No new Terraform project wizard. That wizard does not exist in the plugin.
- No change to `docs/spec/terraarch.md` or to its 20 Tracey rules.
- No change to `docs/security/threat-model.md` until MCP code and B9 tests land.

## Pure-Java decoupling plan

The shared MCP core lives in a new plain Maven module in terraform-accumulator. MCP methods call parser types in `com.javanut.terraform`. ADR 0003 names that public interface.

Many IDE brains already have no Eclipse types. They live in the plugin today. The MCP module depends on `terraform-parser.jar` and compiles those pure Java classes, moved or copied with tests. The Eclipse plugin then calls the same classes.

Classes that already sit in the parser jar, or that are pure Java in the plugin:

- Parser and paint data: `ParseBuffer`, `DocumentTokenMap`, `TypeColors`, `ThemeColors`.
- Index: `ConfigFiles`, `IndexFromDisk`, `StructureDataModule`.
- Store: `StorageCache`.
- Git helper classes: `GitUtil`. jgit itself is not inside `terraform-parser.jar`.
- Assist and schema: `CompletionEngine`, `HclLexer`, `FileSymbols`, `ProjectSymbols`, `Schema`, `SchemaSource`, `TofuSchemaSource`, `ModuleFolders`, `AssistProposalPath`, `BoundedRunner`.
- Lookup and markers: `JumpToDefLookup`, `MarkerSpecs`, `OutlineRows`.
- Quick fix math: `LockFileVersions`, `ProviderVersionChoice`, `VersionQuickFixEdit`.
- Rename gather: `RenameFieldGatherParse`.

Small interfaces that keep Eclipse types out of the core:

| Interface | Role | Eclipse side today |
|-----------|------|--------------------|
| `WorkspaceText` | `read(path)` returns live buffer text when the file is open, else disk bytes. | `IndexModuleFile` implements `IDocumentListener` and uses `IFile`. |
| `DiagnosticSink` | Accepts `MarkerSpec` records. | `DynamicMarkerSet` writes `IMarker`. |
| `RenamePlan` | Lists file path, offset, length, and new text. | `RenameRefactor` uses LTK `Refactoring` and `TextFileChange`. |
| `TokenSpan` | List of `start`, `stop`, `colorId`, and `style` with no SWT `Color`. | `ReconcilerScanner`, `TokenProvider`, `LocalRGB`. |
| `ModuleFetch` | Takes source bytes and a checkout folder. | Eclipse `Job` named `Fetch module`. |
| `SchemaSource` | `get(folder)` already exists. | `AssistService` reads Eclipse prefs and state location. |

`CompletionEngine.compute(text, offset, file)` already exists. `JumpToDefLookup.Hit` already holds `filePath`, `start`, and `length`. `OutlineRows` already returns plain `Row` values. `VersionQuickFixEdit.Edit` already holds the splice.

A file-kind function maps a path to the same content type, with no Eclipse types. Name rules in `ConfigFiles` and `ModuleFolders` are already pure Java.

New MCP source files stay at or under 20 KB. Soft size in SubsystemsDesign starts above 20480 bytes. Split transport, method table, and workspace I/O into separate files. Each new file has a top comment that says why the file exists.

## Locked decisions

Nathan Tippy approved these decisions on 2026-12-21:

1. The shared pure-Java MCP core lives in a new plain Maven module in terraform-accumulator.
2. H2 stays a separate jar beside the standalone MCP jar. Eclipse keeps `com.h2database` as a separate OSGi bundle, consistent with ADR 0005.
3. The standalone CLI uses its own `providers.mv.db` file in v1, for example `~/.terraarch/mcp/providers.mv.db`, to avoid H2 file lock conflicts with Eclipse.
4. MCP is read-only by default. Mutating tools (`rename_apply`, `rename_batch_apply`, `quickfix_apply`, `module_fetch`) need an explicit opt-in flag (`--allow-mutate`) or an Eclipse preference.
5. Embedded Eclipse mode uses Streamable HTTP on `127.0.0.1` with a per-session token stored in a mode-600 `mcp-endpoint.json` file, deleted on shutdown.

ADR 0006 records these decisions.

## Status

This spec is DRAFT, version 0.1.0, dated 2026-12-21. No MCP code exists yet. Acceptance criteria in this file become tests when the MCP core lands.
