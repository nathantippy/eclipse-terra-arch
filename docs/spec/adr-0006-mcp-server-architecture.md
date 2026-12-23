Status: Accepted (2026-12-21, approved by Nathan Tippy).

Planned work. No MCP code exists yet. Nathan Tippy chose on 2026-12-23 to keep this ADR in docs/spec until the MCP code lands. Then it moves back to docs/design.

# ADR 0006: MCP server architecture

## Context

No MCP server exists in eclipse-terra-arch or terraform-accumulator today. A search for `mcp`, `MCP`, and `JSON-RPC` in eclipse-terra-arch found no match.

The Eclipse parent `pom.xml` is a Tycho reactor. Packaging is `pom`. Tycho is 4.0.13. Every current module is an Eclipse plugin, feature, test, or product. A Java-only MCP jar does not fit that reactor without a new non-Tycho module.

`terraform-accumulator/accumulator/pom.xml` is a normal Maven Java 21 project. It already builds `terraform-parser.jar`. It already has `LocalRun`, a Java main that reads `.tf` files in one folder.

ADR 0003 says the public interface is the parser types in `com.javanut.terraform`. MCP methods should call those types.

Many IDE brains already have no Eclipse types. They live in the plugin today. Named examples: `CompletionEngine`, `HclLexer`, `FileSymbols`, `ProjectSymbols`, `Schema`, `TofuSchemaSource`, `LockFileVersions`, `JumpToDefLookup`, `MarkerSpecs`, `OutlineRows`, `VersionQuickFixEdit`, `ProviderVersionChoice`, `ModuleFolders`.

H2 is OSGi bundle `com.h2database` 2.5.252. `MANIFEST.MF` `Import-Package` names `org.h2`. `Bundle-ClassPath` is `.` plus `lib/terraform-parser.jar`. The accumulator shade filter does not include `org/h2`. ADR 0005 keeps H2 as a separate OSGi bundle.

`StorageCache` opens `jdbc:h2:` with `MODE=LEGACY` and no `AUTO_SERVER`. `ProviderStoreFile.buildJdbcUrl` uses `MODE=PostgreSQL` and also has no `AUTO_SERVER`. A search for `AUTO_SERVER` in both repos found no match. If Eclipse and a second process open the same `providers.mv.db`, the second open can fail the file lock. `StorageCache` then opens `jdbc:h2:mem:testdb`. That fallback hides the lock error and serves an empty memory store.

The plugin has no `ServerSocket` today. `docs/security/io-scan.md` records that no Socket or ServerSocket call was found. Loopback MCP is a new I/O path.

Humans confirm rename in a wizard today. An LLM should not write files until the operator opts in.

SubsystemsDesign section 9.4 in `docs/v2v/SKILL.md` starts the soft file-size band above 20480 bytes. New MCP source files must stay at or under 20 KB. No source file may exceed 20 KB.

Nathan Tippy approved five locked decisions on 2026-12-21. The behavior contract is `docs/spec/mcp.md`. Trust Boundary B9 is drafted in `docs/security/mcp-b9-boundary.md`. `docs/spec/terraarch.md` and `docs/security/threat-model.md` stay unchanged by this ADR.

Note 2026-12-21: Nathan Tippy approved a revised MCP tool catalog of 11 tools. The catalog lives in `docs/spec/mcp.md` version 0.2.0.

## Decision

Nathan Tippy approved these five decisions on 2026-12-21.

1. The shared pure-Java MCP core lives in a new plain Maven module in terraform-accumulator.

2. H2 stays a separate jar beside the standalone MCP jar. Eclipse keeps `com.h2database` as a separate OSGi bundle, consistent with ADR 0005.

3. The standalone CLI uses its own `providers.mv.db` file in v1, for example `~/.terraarch/mcp/providers.mv.db`, to avoid H2 file lock conflicts with Eclipse.

4. MCP is read-only by default. The tools `rename` and `quickfix` use `dry_run: true` by default. `dry_run: false` needs an explicit opt-in flag (`--allow-mutate`) or an Eclipse preference.

5. Embedded Eclipse mode uses Streamable HTTP on `127.0.0.1` with a per-session token stored in a mode-600 `mcp-endpoint.json` file, deleted on shutdown.

The standalone CLI speaks MCP JSON-RPC 2.0 over stdio. Java 21 is the single runtime dependency. The CLI requires `--workspace <dir>`.

The approved v1 catalog has 11 tools. Nine tools are read-only. `rename` and `quickfix` default to `dry_run: true`. v1 has no `module_fetch` tool. The standalone CLI does not need jgit in v1.

## Rejected choices

Proposal: put the shared MCP core in a new Tycho module in eclipse-terra-arch. Reason: the Eclipse parent is Tycho. The standalone CLI must not need Eclipse. terraform-accumulator is already plain Maven Java 21 and already emits `terraform-parser.jar`.

Proposal: put MCP classes inside `terra-arch/src/main/java` only. Reason: that path cannot ship a Java-only CLI. The shared core must serve both the CLI and Eclipse.

Proposal: shade H2 into `terraform-parser.jar`. Reason: ADR 0005 keeps H2 independent of the parser jar. Nathan said on 2026-12-17 that the two should stay independent for maximum reusability.

Proposal: run MCP with no H2 and use lock files only. Reason: lock files stay the first version source (`r[quickfix.versions]`). H2 stays the fallback when no lock file names the provider.

Proposal: share the Eclipse state `providers.mv.db` with the CLI and leave the URL unchanged. Reason: today's URL has no `AUTO_SERVER`. A second open can fail. `StorageCache` then falls back to memory.

Proposal: share the file and add `AUTO_SERVER=TRUE`. Reason: v1 keeps separate files. A later share would need `AUTO_SERVER=TRUE` or a read-only second open, and would need to stop the silent memory fallback for that path.

Proposal: turn all MCP tools on, including `rename` and `quickfix` with `dry_run: false`. Reason: humans confirm rename in a wizard today. An LLM should not write files until the operator opts in. Preview with `dry_run: true` stays available.

Proposal: ship no mutating tools in v1. Reason: preview plus explicit opt-in keeps the human confirm step and still lets an operator apply edits.

Proposal: include `module_fetch` in v1. Reason: network git clone stays out of v1. The standalone CLI then needs no jgit.

Proposal: use SSE on `127.0.0.1` as the Eclipse transport. Reason: Streamable HTTP is the current MCP HTTP shape. SSE was an acceptable second choice. Nathan locked Streamable HTTP.

Proposal: use stdio only, even inside Eclipse. Reason: stdio is right for the CLI. Eclipse needs a local port so an outside LLM client can attach.

## Consequences

The shared MCP core lives in terraform-accumulator as a plain Maven module. The Eclipse plugin calls the same pure Java classes. Standalone start needs Java 21 and no Eclipse.

H2 stays out of `terraform-parser.jar`. The standalone layout puts the H2 jar beside the MCP jar. Eclipse keeps `Import-Package: org.h2` and feature plugin `com.h2database`. ADR 0005 still holds.

The CLI opens its own `providers.mv.db`. Eclipse keeps `providers.mv.db` in the plugin state folder. v1 does not add `AUTO_SERVER`.

Default MCP tools are read-only. `rename` and `quickfix` stay on `dry_run: true` until `--allow-mutate` or the Eclipse preference is on. `dry_run: false` then may write files.

Eclipse MCP binds `127.0.0.1`. Discovery uses `mcp-endpoint.json` with mode 0600 and a per-session token. The plugin deletes that file on shutdown.

Trust Boundary B9 covers CLI stdio and Eclipse loopback Streamable HTTP. The draft is `docs/security/mcp-b9-boundary.md`. `docs/security/threat-model.md` is not changed until MCP code and B9 tests land.

`docs/spec/terraarch.md` and its 20 Tracey rules stay unchanged. `docs/spec/mcp.md` adds MCP behavior.

New MCP source files stay at or under 20 KB. Soft size starts above 20480 bytes. Transport, method table, and workspace I/O live in separate files. Each new file has a top comment that says why the file exists.

v1 has no `module_fetch` tool. jgit is not needed in the standalone CLI in v1. `terraform-parser.jar` includes `GitUtil` classes and does not include jgit classes.

## Date

2026-12-21 (accepted by Nathan Tippy on 2026-12-21). Catalog revised to 11 tools on 2026-12-21, approved by Nathan Tippy.
