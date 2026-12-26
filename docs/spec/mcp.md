# Terra Architect MCP behavior spec

Status: APPROVED, 2026-12-21, approved by Nathan Tippy
Version: 0.2.0

Scope: a local MCP server for Terraform and OpenTofu workspaces. The server has two runtimes. The first runtime is a standalone CLI. The second runtime is an embedded Eclipse mode. Both runtimes share one pure-Java MCP core.

This spec is approved. No MCP server exists in eclipse-terra-arch or terraform-accumulator today. A search for `mcp`, `MCP`, and `JSON-RPC` in eclipse-terra-arch found no match.

## Goal

An LLM client gets the same facts that a human gets in the Terra Architect IDE. The client also gets structured lists. The human often sees those facts only as paint, markers, or trees.

Default mode is read-only. Mutating paths stay off until the operator opts in.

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

Both modes share one MCP core. Both modes default to read-only tools. Mutating paths need an explicit opt-in.

| Mode | Transport | Workspace | Live text | Mutate opt-in |
|------|-----------|-----------|-----------|---------------|
| Standalone CLI | MCP JSON-RPC 2.0 over stdio | `--workspace <dir>` | Disk text. Optional `text` overlay from the caller. | `--allow-mutate` |
| Embedded Eclipse | Streamable HTTP on `127.0.0.1` | Open Eclipse workspace | `WorkspaceText` reads the live dirty buffer when the file is open. | Eclipse preference |

### Standalone CLI

The operator starts `terraarch-mcp`. That wrapper finds `java`. It then runs `terraarch-mcp.jar`.

Java 21 is the single runtime dependency. The CLI needs no Eclipse install.

The process speaks MCP JSON-RPC 2.0 over stdio. The CLI opens no listen socket.

Required flag: `--workspace <dir>`. Every file path resolves under that root. A path that leaves the root is rejected.

Optional flag: `--allow-mutate`. Without this flag, `rename` and `quickfix` with `dry_run: false` return `MCP_MUTATE_DISABLED`.

H2 stays a separate jar beside the MCP jar. H2 is not shaded into `terraform-parser.jar`. This matches ADR 0005.

The CLI uses its own H2 file in v1. Example path: `~/.terraarch/mcp/providers.mv.db`. The CLI does not open the Eclipse plugin state file. Separate files avoid an H2 file lock conflict with Eclipse.

The CLI opens H2 with the same local `jdbc:h2:` file URL rules as `ProviderStoreFile.buildJdbcUrl`. The URL rejects `;`, `jdbc:h2:tcp:`, `jdbc:h2:ssl:`, `INIT=`, and `jndi:`.

Schema cache for the CLI lives in a folder beside the MCP state. The cache uses the same binary format as `Schema.java` (MAGIC `TASC`). Probe rules stay the B2 rules from `docs/spec/terraarch.md` rule `r[assist.schema-probe]`.

`terraform-parser.jar` includes `GitUtil` classes. It does not include jgit classes. v1 has no network git clone tool. The standalone CLI does not need jgit on the classpath in v1.

### Embedded Eclipse mode

The plugin starts the MCP server when the workbench starts, or when a preference turns it on. The exact start trigger is a later implementation choice. The transport and the discovery file are locked.

Transport is Streamable HTTP. Bind address is `127.0.0.1` only. Port `0` means the OS picks a free port. A preference may set a fixed port.

Discovery writes `mcp-endpoint.json` under the plugin state location. The file holds `host`, `port`, and a per-session token. File mode is 0600. The server deletes the file on shutdown. A client sends the token on each request. A request with no valid token gets no session.

Live dirty buffer reads use a `WorkspaceText` adapter. If a Terra Architect editor has the file open, `WorkspaceText.read(path)` returns the live buffer text. If the file is not open, it returns disk bytes. This matches `IndexModuleFile.processOpenEditor` and `IndexModuleFile.documentChanged`.

Edits run only when the mutation preference is on. Mutating paths then apply through Eclipse workspace and LTK APIs. `rename` with `dry_run: false` uses `TextFileChange`. `quickfix` with `dry_run: false` uses `IDocument.replace`. Undo and dirty state stay in sync. This matches threat-model boundary B1.

The plugin has no `ServerSocket` today (`docs/security/io-scan.md`). Loopback MCP is a new I/O path. Trust Boundary B9 covers that path. See `docs/security/mcp-b9-boundary.md`. `docs/security/threat-model.md` is not changed yet.

### Common file inputs

Tools that read files use these inputs:

- `workspace_root`: absolute path of the workspace root. In CLI mode this is the `--workspace` root. In Eclipse mode this is the open Eclipse workspace. A call may omit this field when the runtime already holds the root.
- `path`: path relative to that root.
- optional `text`: live buffer overlay. If `text` is absent, the server reads disk in CLI mode. In Eclipse mode the server reads the open buffer when the file is open, else disk.
- optional `module_folder`: path of one module folder under the root.

The server rejects `.tfstate` files. The server rejects a path that leaves `workspace_root` after canonical resolve.

Position fields use character offsets in the file text. `start` and `offset` are start offsets. `length` is the span length. `char_start` and `char_stop` are the start and stop offsets of a diagnostic. `line` is the line of the error.

## MCP method catalog

Default mode is read-only. Nine tools are always read-only. Two tools use `dry_run: true` by default.

| Tool | Group | Mode |
|------|-------|------|
| `module_overview` | Understand and Navigate | read-only |
| `dependency_graph` | Understand and Navigate | read-only |
| `references` | Understand and Navigate | read-only |
| `impact_analysis` | Understand and Navigate | read-only |
| `diagnostics` | Validate and Check | read-only |
| `check_draft` | Validate and Check | read-only |
| `provider_schema` | Provider and Module Truth | read-only |
| `provider_versions` | Provider and Module Truth | read-only |
| `module_interface` | Provider and Module Truth | read-only |
| `rename` | Safe Semantic Edits | `dry_run: true` by default |
| `quickfix` | Safe Semantic Edits | `dry_run: true` by default |

`rename` and `quickfix` write files only when `dry_run` is false. That path stays off until `--allow-mutate` or the Eclipse opt-in preference.

Each method below lists name, purpose, inputs, structured output fields, mode, error codes, and acceptance criteria.

JSON-RPC transport errors use the common codes in the next major section. Method tables list the extra codes that the method can return.

### Understand and Navigate

#### `module_overview`

Purpose: return a one-shot summary of a workspace or one module. The summary lists supported files, all declared blocks, unused items, and counts. The LLM orients without reading many files.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `workspace_root` | string | no | Absolute path of the workspace root when the runtime has not set it. |
| `module_folder` | string | no | Limit the summary to one module folder. If absent, summarize the workspace. |
| `overlays` | array | no | Array of `{path, text}` live overlays. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `root` | Canonical workspace root. |
| `mode` | `standalone` or `eclipse`. |
| `module_folders` | Array of module folder paths. |
| `files` | Array of file records. |
| `files[].path` | Path relative to `workspace_root`. |
| `files[].kind` | One of `tf`, `tofu`, `tfvars`, `tpl`, `tftest.hcl`, `tofutest.hcl`, `lock`. |
| `variables` | Variable records. |
| `locals` | Local records. |
| `outputs` | Output records. |
| `modules` | Module records. |
| `resources` | Resource records. |
| `data` | Data source records. |
| `unused` | Array of unused definition records. |
| `counts` | Object with file and block counts. |

Each block record has `name`, `type`, `path`, `start`, and `length`. Unused records also have `unused` true.

Mode: read-only. The method indexes in memory. It does not write workspace files.

Error codes: `MCP_INVALID_PARAMS`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_FILE_NOT_FOUND`, `MCP_INTERNAL`.

Acceptance criteria:

- A valid root returns the canonical `root`, `module_folders`, `files`, declared blocks, `unused`, `counts`, and `mode`.
- Standalone mode reports `mode` `standalone`. Eclipse mode reports `mode` `eclipse`.
- A missing or unreadable root returns an error. The server does not invent a root.
- The file list includes files that `r[editor.file-types]` names: extensions `.tf`, `.tofu`, `.tpl`, `.tfvars`, and names `*.tftest.hcl` and `*.tofutest.hcl`.
- The file list includes `.terraform.lock.hcl` with kind `lock`.
- The file list omits generic `.hcl` files such as `terragrunt.hcl`.
- The file list omits `.tfstate` files.
- Kind rules follow `ConfigFiles.isConfigName` and `ConfigFiles.isTestName`.
- Names come from the `.tf` and `.tofu` files in the module folder.
- An overlay replaces disk text for that path.
- Block records map to `ProjectSymbols` and `StructureDataModule`.
- Unused definitions have `unused` true. This maps to `StructureDataModule.hasDefUsages`.
- Indexing maps to `IndexModuleFile` and `StructureDataModuleManager.indexModuleFolder`.
- A path that leaves the root is rejected.

#### `dependency_graph`

Purpose: return the real reference graph of resources, locals, variables, outputs, and modules. Also return exact cycle paths from `StructureDataModuleLoops`.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | yes | Module folder path. |
| `overlays` | array | no | Array of `{path, text}` live overlays. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `nodes` | Array of graph nodes. |
| `nodes[].kind` | One of `resource`, `data`, `local`, `variable`, `output`, `module`. |
| `nodes[].name` | Declared name. |
| `nodes[].path` | File path. |
| `nodes[].start` | Start offset. |
| `nodes[].length` | Length. |
| `edges` | Array of reference edges. |
| `edges[].from` | Source node id. |
| `edges[].to` | Target node id. |
| `edges[].path` | File of the usage. |
| `edges[].start` | Start offset of the usage. |
| `edges[].length` | Length of the usage. |
| `cycles` | Array of cycle records. |
| `cycles[].path` | Ordered array of node ids on the cycle. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Nodes come from declared blocks in the module folder.
- Edges map to `StructureDataModule.visitDefUsages`.
- A loop in locals or other references appears in `cycles`. The scan maps to `StructureDataModule.scanForLoop` and `StructureDataModuleLoops`.
- Each cycle path lists the exact nodes on that loop.
- An overlay replaces disk text for that path.
- The method writes no file.

#### `references`

Purpose: return the exact declaration location and every semantic usage of a symbol, such as `var.region` or `aws_s3_bucket.logs`. Each usage names the enclosing block. The result has no grep noise. This tool merges declaration lookup and usage listing.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | yes | Module folder path. |
| `kind` | string | one of two forms | Symbol kind. |
| `name` | string | one of two forms | Symbol name. |
| `category` | string | no | Optional category. |
| `path` | string | other form | Path relative to the workspace root. |
| `offset` | integer | other form | Character offset in the file. |
| `text` | string | no | Live buffer overlay. |
| `overlays` | array | no | Array of `{path, text}` live overlays. |

The caller sends `{kind, name}`, or sends `{path, offset}`.

Structured output fields:

| Field | Meaning |
|-------|---------|
| `found` | true when a declaration exists. |
| `definition` | Definition span with `path`, `start`, `length`, and `name`. |
| `usages` | Array of usage spans. |
| `usages[].path` | File path. |
| `usages[].start` | Start offset. |
| `usages[].length` | Length. |
| `usages[].enclosing_block` | Name of the block that holds the usage. |
| `unused` | true when the definition has no usage. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`.

Acceptance criteria:

- A usage of a declared name returns `found` true and the declaration span. This maps to `r[menu.jump-to-def]` and `JumpToDefLookup.lookup`.
- The lookup returns `JumpToDefLookup.Hit` fields `filePath`, `start`, and `length`.
- Usages map to `StructureDataModule.visitDefUsages`.
- An unused definition returns `unused` true and an empty `usages` array.
- Each usage names the enclosing block.
- The method does not require a Find References Eclipse command. That command does not exist.
- A name with no declaration returns `found` false.
- A `.tfstate` path returns `MCP_TFSTATE_FORBIDDEN`.

#### `impact_analysis`

Purpose: given a symbol or resource, walk the reverse dependency graph. List every downstream resource, local, output, and module that an edit would affect.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | yes | Module folder path. |
| `kind` | string | yes | Symbol kind. |
| `name` | string | yes | Symbol or resource name. |
| `category` | string | no | Optional category. |
| `overlays` | array | no | Array of `{path, text}` live overlays. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `root` | The named symbol with `kind`, `name`, `path`, `start`, and `length`. |
| `affected` | Array of downstream records. |
| `affected[].kind` | One of `resource`, `data`, `local`, `variable`, `output`, `module`. |
| `affected[].name` | Declared name. |
| `affected[].path` | File path. |
| `affected[].start` | Start offset. |
| `affected[].length` | Length. |
| `affected[].via` | Direct parent node that led to this record. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- The walk starts at the named declaration.
- Each reverse edge maps to `StructureDataModule.visitDefUsages`.
- Downstream resources, locals, outputs, and modules appear in `affected`.
- A symbol with no dependents returns an empty `affected` array.
- The method writes no file.
- The LLM can call this tool before `rename` or another edit.

### Validate and Check

#### `diagnostics`

Purpose: return fast offline parse errors, invalid tokens, loops, unused symbols, and missing version constraints for one file or a whole module. Eclipse mode reads live unsaved editor buffers. CLI mode reads disk. The tool needs no `terraform init`.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `path` | string | one of two forms | Path relative to the workspace root. Use this form for one file. |
| `module_folder` | string | other form | Module folder path. Use this form for a whole module. |
| `text` | string | no | Live buffer overlay for the file form. |
| `overlays` | array | no | Array of `{path, text}` live overlays for the module form. |

The caller sends `path`, or sends `module_folder`.

Structured output fields:

| Field | Meaning |
|-------|---------|
| `parsed_to_end` | true when the parser reads the file to the end. Present on the file form. |
| `diagnostics` | Array of diagnostic records. |
| `diagnostics[].message` | Marker text. |
| `diagnostics[].char_start` | Start character offset. |
| `diagnostics[].char_stop` | Stop character offset. |
| `diagnostics[].line` | Line of the error. |
| `diagnostics[].severity` | Severity of the marker. |
| `diagnostics[].path` | File path. |
| `diagnostics[].kind` | One of `parse`, `invalid_char`, `loop`, `unused`, `missing_version`. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`, `MCP_PARSE_FAILED`.

Acceptance criteria:

- Each parse error appears as a diagnostic on the line of the error. This maps to `r[editor.markers]` and `MarkerSpecs.specsFor`.
- Extra or missing braces can add `Syntax error after this point`.
- Invalid characters get a diagnostic. The scan maps to `StructureDataFile.firstInvalidChar`.
- `ParseBuffer.tokenizeDocument` does not throw to the caller. This maps to `r[parse.no-throw]`.
- Two calls on the same text give the same diagnostics. This maps to `r[parse.deterministic]`.
- A loop in locals or other references appears as a looping-segment diagnostic. The scan maps to `StructureDataModule.scanForLoop` and `DeepReview.runPrimaryActions`.
- Unused symbols appear as unused diagnostics. This maps to `StructureDataModule.hasDefUsages`.
- Missing Terraform `required_version` appears as a warning diagnostic.
- Missing provider versions appear as warning diagnostics.
- Eclipse mode with an open dirty editor uses the unsaved text.
- CLI mode reads disk unless the caller sends `text` or `overlays`.
- The method does not write markers to disk. Eclipse marker write stays in `DynamicMarkerSet`. MCP collects records through `DiagnosticSink`.
- The method does not run `terraform init`.
- A `.tfstate` path returns `MCP_TFSTATE_FORBIDDEN`.

#### `check_draft`

Purpose: validate candidate `.tf` or `.tofu` text in memory before any write to disk. The tool uses `StructureDataModule.indexInMemoryData`. It catches syntax errors, new loops, or broken references before any file changes.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | yes | Module folder path. |
| `path` | string | yes | Path relative to the workspace root. The path names the candidate file. |
| `text` | string | yes | Candidate `.tf` or `.tofu` text. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `ok` | true when the candidate text adds no syntax error, new loop, or broken reference. |
| `parsed_to_end` | true when the parser reads the candidate text to the end. |
| `diagnostics` | Array of diagnostic records for the candidate text. |
| `new_loops` | Array of cycle paths that the candidate text would add. |
| `broken_references` | Array of names that the candidate text uses and the module does not declare. |

Mode: read-only. The method never writes to disk.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_TFSTATE_FORBIDDEN`, `MCP_PARSE_FAILED`.

Acceptance criteria:

- The method indexes the candidate text with `StructureDataModule.indexInMemoryData`.
- The method writes no workspace file.
- A syntax error in the candidate text appears in `diagnostics`. This maps to `r[editor.markers]`.
- `ParseBuffer.tokenizeDocument` does not throw to the caller. This maps to `r[parse.no-throw]`.
- A new loop appears in `new_loops`. The scan maps to `StructureDataModule.scanForLoop`.
- A name with no declaration appears in `broken_references`.
- Clean candidate text returns `ok` true.
- A `.tfstate` path returns `MCP_TFSTATE_FORBIDDEN`.
- After the call, disk files stay unchanged.

### Provider and Module Truth

#### `provider_schema`

Purpose: return exact attributes, nested blocks, types, and required flags for any resource or data source. Data comes from the safe B2 `providers schema -json` cache. Optional `refresh: true` runs the safe B2 probe. The probe never runs init, plan, or apply. This tool merges schema lookup, schema status, and schema refresh.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | yes | Module folder path. |
| `kind` | string | no | `resource` or `data`. Required when `type` is present. |
| `type` | string | no | Resource or data source type. If absent, return schema state only. |
| `refresh` | boolean | no | Default false. When true, run the B2 probe and wait for load. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `state` | One of `READY`, `LOADING`, `NOT_INITIALIZED`, `NO_CLI`, `FAILED`. |
| `message` | Status text. |
| `providers` | Map of provider schema status. |
| `attrs` | Array of attribute records. Empty when `type` is absent. |
| `attrs[].name` | Attribute name. |
| `attrs[].type` | Attribute type. |
| `attrs[].description` | Description. |
| `attrs[].required` | Required flag. |
| `attrs[].optional` | Optional flag. |
| `attrs[].computed` | Computed flag. |
| `attrs[].nested_blocks` | Nested block records. |

Mode: read-only for workspace files. When `refresh` is true, the method runs the B2 subprocess. It does not run init.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_SCHEMA_UNAVAILABLE`.

Acceptance criteria:

- State values match `SchemaSource.Result`.
- A folder with no `.terraform` reports `NOT_INITIALIZED`.
- Records map to `Schema.resource` and `Schema.dataSource`.
- Attribute fields match `Schema.Attr`: `type`, `description`, `required`, `optional`, and `computed`.
- Nested blocks match `Schema.Nested` and `Schema.Block`.
- When schema is not `READY` and `type` is present, the method returns `MCP_SCHEMA_UNAVAILABLE` or an empty attr list with the current schema state. It does not invent attributes.
- The probe follows `r[assist.schema-probe]`: `tofu providers schema -json`, or `terraform` with the same arguments if tofu is absent. It never runs init, plan, or apply. It does not open the backend or the state of the project.
- Command arguments stay `providers`, `schema`, and `-json` (`TofuSchemaSource.runCli`).
- The command runs in a private probe folder when that folder can be built.
- Timeout is 180 seconds, matching `AssistService`.
- The load maps to `TofuSchemaSource` and `AssistService.warm`.
- The caller can wait for `READY` when `refresh` is true. The human IDE may complete before the schema arrives. MCP can wait.
- `refresh` false reads the cache only. It starts no probe.

#### `provider_versions`

Purpose: compare declared `required_providers` constraints, pinned `.terraform.lock.hcl` versions, and cached H2 `providers.mv.db` versions. Flag drift or missing pins. This tool merges lock-file versions and H2 store versions.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | yes | Module folder path. |
| `project_root` | string | no | Project root, used when the module lock is absent. |
| `provider` | string | no | Limit the result to one provider. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `providers` | Array of provider records. |
| `providers[].address` | Provider address. |
| `providers[].constraint` | Declared `required_providers` constraint. |
| `providers[].lock_version` | Locked version from `.terraform.lock.hcl`. |
| `providers[].lock_constraints` | Constraint text from the lock file. |
| `providers[].lock_source` | `module_lock` or `project_lock`. |
| `providers[].h2_versions` | Array of version strings from the H2 store. |
| `providers[].missing_pin` | true when the lock file has no version for this provider. |
| `providers[].drift` | true when the lock version sits outside the declared constraint, or H2 and the lock disagree. |
| `h2_available` | true when the H2 driver and the local file opened. |
| `db_path` | Path of the H2 file that this process opened. |

Mode: read-only. The method parses text and reads H2. It does not write. It does not run a command.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_H2_UNAVAILABLE`.

Acceptance criteria:

- Lock parse maps to `LockFileVersions.parse` and `LockFileVersions.select`, and to threat-model boundary B7.
- A missing lock file returns empty lock fields. It does not start a network fetch.
- H2 versions map to `StorageCache.visitVersions`.
- Standalone mode reports the CLI file, for example `~/.terraarch/mcp/providers.mv.db`.
- Eclipse mode reports the plugin state file `providers.mv.db`.
- The JDBC URL stays a local embedded `jdbc:h2:` file URL. This maps to B8.
- When H2 is missing, `h2_available` is false. The method does not invent versions.
- A provider with a declared constraint and no lock version has `missing_pin` true.
- A lock version that the declared constraint does not allow has `drift` true.

#### `module_interface`

Purpose: return a child module source, required and optional input variables with defaults, and outputs. The LLM wires module blocks from this result. This tool merges module source listing and module output listing.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | yes | Module folder path. |
| `module_name` | string | no | Child module name. If absent, list every module block in the folder. |

Structured output fields:

| Field | Meaning |
|-------|---------|
| `modules` | Array of module records. |
| `modules[].name` | Module name. |
| `modules[].source` | Source string. |
| `modules[].indexed` | true when the module is indexed. |
| `modules[].local_path` | Local path when known. |
| `modules[].variables` | Array of input variable records. |
| `modules[].variables[].name` | Variable name. |
| `modules[].variables[].required` | true when the variable has no default. |
| `modules[].variables[].default` | Default value text when present. |
| `modules[].outputs` | Array of output names. |
| `note` | Text when a named module is not initialized. |

Mode: read-only.

Error codes: `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`, `MCP_MODULE_NOT_INDEXED`.

Acceptance criteria:

- Records map to module blocks and `moduleIndexed`.
- When the module is indexed, `variables` lists required and optional inputs with defaults, and `outputs` lists the output names.
- When the module is not initialized, `note` says so. The method does not fetch the module.
- The method does not clone a git source. v1 has no network git clone tool.
- A named module that is not indexed returns `MCP_MODULE_NOT_INDEXED` or a `note`. It does not invent variables or outputs.

### Safe Semantic Edits

#### `rename`

Purpose: run a single or batch semantic rename across all module files. When `dry_run` is true, return an exact edit plan and write no file. When `dry_run` is false, apply that plan. This tool merges single rename preview, batch rename preview, single rename apply, and batch rename apply.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | yes | Module folder path. |
| `kind` | string | one of two forms | Symbol kind for a single rename. |
| `old_name` | string | one of two forms | Current name for a single rename. |
| `new_name` | string | one of two forms | New name for a single rename. |
| `category` | string | no | Optional category for a single rename. |
| `renames` | array | other form | Array of `{kind, old_name, new_name, category}` for a batch rename. |
| `overlays` | array | no | Live overlays. |
| `dry_run` | boolean | no | Default true. False applies the plan. |

The caller sends `{kind, old_name, new_name}`, or sends `renames`.

Structured output fields:

| Field | Meaning |
|-------|---------|
| `dry_run` | true when the call returned a plan and wrote no file. |
| `edits` | Array of planned or applied edits. |
| `edits[].path` | File path. |
| `edits[].offset` | Start offset. |
| `edits[].length` | Length to replace. |
| `edits[].new_text` | Replacement text. |
| `warnings` | Array of warning strings. |
| `applied` | true when the edits were written. |
| `dirty_paths` | Paths that stayed dirty in Eclipse mode, when that state applies. |

Mode: `dry_run: true` by default. That path is read-only. `dry_run: false` is mutating and stays off until opt-in.

Error codes: `MCP_MUTATE_DISABLED`, `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- Default `dry_run` true writes no file and returns the edit plan.
- Edits cover the declaration and each reference in the module folder. This maps to `r[rename.references]` and `RenameFieldGatherParse`.
- A batch plan maps to Batch Rename and `r[rename.batch]`.
- Each batch rename changes the declaration and each reference in the module folder.
- Open editor text is used when a file is open.
- Without `--allow-mutate` or the Eclipse mutation preference, `dry_run: false` returns `MCP_MUTATE_DISABLED` and writes no file.
- Eclipse mode with opt-in applies through LTK `TextFileChange`, matching `RenameRefactor` and B1.
- Standalone mode writes files only after opt-in.
- The applied names match `r[rename.references]` or `r[rename.batch]`.
- `tools/rename-test/README.md` records a module-rename defect. Current `RenameFieldGatherParse.usageModule` guards a null namespace. Headless tests still omit module rename. The plan must not claim module rename is proven by those tests.

#### `quickfix`

Purpose: list, preview, or apply Terra Architect version fixes from `.terraform.lock.hcl` or H2. List and preview use `dry_run: true`. Apply uses `dry_run: false`. This tool merges quick-fix list, quick-fix preview, and quick-fix apply.

Inputs:

| Field | Type | Required | Meaning |
|-------|------|----------|---------|
| `module_folder` | string | list form | Module folder path. Required when the caller lists fixes. |
| `fix_id` | string | one of two apply forms | Id from a prior list result. |
| `path` | string | other apply form | File path. |
| `kind` | string | other apply form | `terraform_version` or `provider_version`. |
| `version` | string | other apply form | Chosen version string. |
| `dry_run` | boolean | no | Default true. False applies the splice. |

The caller lists with `module_folder`. The caller previews or applies with `fix_id`, or with `{path, kind, version}`.

Structured output fields:

| Field | Meaning |
|-------|---------|
| `fixes` | Array of fix records on a list call. |
| `fixes[].id` | Fix id. |
| `fixes[].path` | File path. |
| `fixes[].label` | Human label. |
| `fixes[].kind` | `terraform_version` or `provider_version`. |
| `fixes[].versions` | Offered version strings. |
| `dry_run` | true when the call wrote no file. |
| `edit` | Object with `offset`, `length`, and `new_text`. |
| `applied` | true when the edit was written. |

Mode: `dry_run: true` by default. List and preview write no file. `dry_run: false` is mutating and stays off until opt-in.

Error codes: `MCP_MUTATE_DISABLED`, `MCP_INVALID_PARAMS`, `MCP_WORKSPACE_NOT_OPEN`, `MCP_PATH_OUTSIDE_ROOT`, `MCP_FILE_NOT_FOUND`.

Acceptance criteria:

- A missing Terraform version offers `~> 1.0.0`, `~> 0.15.0`, `~> 0.14.0`, `~> 0.13.0`, or `~> 0.12.0`. This maps to `r[quickfix.versions]`.
- A missing provider version reads `.terraform.lock.hcl` in the module folder or the project root.
- When no lock file names the provider, versions come from `StorageCache`.
- The demo class `QuickFix` is not a live product fix. It does not appear in this list.
- The edit comes from `VersionQuickFixEdit.editFor`.
- The splice matches the edit math that the IDE applies.
- Default `dry_run` true writes no file.
- Without mutate opt-in, `dry_run: false` returns `MCP_MUTATE_DISABLED` and writes no file.
- Eclipse mode with opt-in applies with `IDocument.replace`, matching `QuickFixerTerraformVersion` and B1.
- The written constraint follows `r[quickfix.versions]`.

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
| `MCP_WORKSPACE_NOT_OPEN` | A method needs a workspace root and none is set. |
| `MCP_PATH_OUTSIDE_ROOT` | A path leaves the workspace root after canonical resolve. |
| `MCP_FILE_NOT_FOUND` | The path is inside the root and the file or folder is absent. |
| `MCP_TFSTATE_FORBIDDEN` | The path names a `.tfstate` file. |
| `MCP_MUTATE_DISABLED` | `rename` or `quickfix` ran with `dry_run: false` without `--allow-mutate` or the Eclipse preference. |
| `MCP_PARSE_FAILED` | Parse could not produce a result. The parser still does not throw (`r[parse.no-throw]`). |
| `MCP_SCHEMA_UNAVAILABLE` | Schema is not `READY` and the method needs schema attributes. |
| `MCP_H2_UNAVAILABLE` | The H2 driver or the local store file is not available. |
| `MCP_MODULE_NOT_INDEXED` | The named module is not indexed. |
| `MCP_UNAUTHORIZED` | Eclipse mode request has no valid per-session token. |
| `MCP_ORIGIN_REJECTED` | Eclipse mode request failed the Origin check. |

Standalone stdio has no Origin header and no bearer token. `MCP_UNAUTHORIZED` and `MCP_ORIGIN_REJECTED` apply to Eclipse Streamable HTTP.

## Non-goals in v1

- Excluded tools: `workspace_open`, `workspace_list_files`, `workspace_read_file`, `diagnostics_tokens`, `complete_at`, `hover_symbol`, `module_fetch`, and `format_document`.
- `workspace_open`, `workspace_list_files`, and `workspace_read_file` stay out because coding agents already list and read files. `workspace_open` is an unneeded stateful step. Pass `--workspace` at startup, or pass an optional module path per call.
- `diagnostics_tokens` stays out because token spans are for SWT highlighting, not for LLMs.
- `complete_at` and `hover_symbol` stay out because they serve a human cursor at one position. LLMs get better data from `provider_schema` and `module_overview`.
- `module_fetch` stays out because v1 leaves out network git clone.
- `format_document` stays out because no formatter exists. The product has no formatter class, no format command, and no `ISourceViewer` format action.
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
- Git helper classes: `GitUtil`. jgit itself is not inside `terraform-parser.jar`. v1 MCP does not clone remote modules.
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
| `SchemaSource` | `get(folder)` already exists. | `AssistService` reads Eclipse prefs and state location. |

`CompletionEngine.compute(text, offset, file)` already exists. `JumpToDefLookup.Hit` already holds `filePath`, `start`, and `length`. `OutlineRows` already returns plain `Row` values. `VersionQuickFixEdit.Edit` already holds the splice.

A file-kind function maps a path to the same content type, with no Eclipse types. Name rules in `ConfigFiles` and `ModuleFolders` are already pure Java.

New MCP source files stay at or under 20 KB. Soft size in SubsystemsDesign starts above 20480 bytes. Split transport, method table, and workspace I/O into separate files. Each new file has a top comment that says why the file exists.

## Locked decisions

Nathan Tippy approved these decisions on 2026-12-21:

1. The shared pure-Java MCP core lives in a new plain Maven module in terraform-accumulator.
2. H2 stays a separate jar beside the standalone MCP jar. Eclipse keeps `com.h2database` as a separate OSGi bundle, consistent with ADR 0005.
3. The standalone CLI uses its own `providers.mv.db` file in v1, for example `~/.terraarch/mcp/providers.mv.db`, to avoid H2 file lock conflicts with Eclipse.
4. MCP is read-only by default. The tools `rename` and `quickfix` use `dry_run: true` by default. `dry_run: false` needs an explicit opt-in flag (`--allow-mutate`) or an Eclipse preference.
5. Embedded Eclipse mode uses Streamable HTTP on `127.0.0.1` with a per-session token stored in a mode-600 `mcp-endpoint.json` file, deleted on shutdown.

ADR 0006 records these decisions. The file is `docs/spec/adr-0006-mcp-server-architecture.md`.

## Status

This spec is APPROVED, 2026-12-21, approved by Nathan Tippy. Version: 0.2.0. No MCP code exists yet. Acceptance criteria in this file become tests when the MCP core lands.
