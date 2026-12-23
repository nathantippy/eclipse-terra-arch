# Trust Boundary B9: MCP local server

Status: DRAFT, 2026-12-21

This file is a formal draft of Trust Boundary B9. Fold it into `docs/security/threat-model.md` later, when MCP code and B9 tests land.

`docs/security/threat-model.md` is not changed yet. That file still lists B1 to B8. Status of that file: ACCEPTED, 2026-12-18. Approved by Nathan Tippy.

No MCP server exists today. The plugin has no `ServerSocket`. `docs/security/io-scan.md` records that no Socket or ServerSocket call was found. B9 is a new I/O path.

The MCP behavior contract is `docs/spec/mcp.md`. ADR 0006 records the locked architecture. The file is `docs/spec/adr-0006-mcp-server-architecture.md`.

The approved v1 catalog has 11 tools. Nine tools are read-only. Mutating paths are `rename` and `quickfix` with `dry_run: false`. Those paths need `--allow-mutate` in the CLI or the Eclipse opt-in preference.

## Boundary

| Id | Boundary | Data that crosses | DRAFT control | Test |
|----|----------|-------------------|---------------|------|
| B9 | MCP local server: CLI stdio and Eclipse loopback Streamable HTTP. An LLM client talks to the local MCP core. | Tool calls in. Structured results out. Optional edits from `rename` or `quickfix` with `dry_run: false`. | DRAFT, 2026-12-21. Bind only `127.0.0.1` in Eclipse mode. Standalone uses stdio only. Origin check plus a per-session bearer token in a mode-600 `mcp-endpoint.json` file. Confine every path to the canonical workspace root. Default tool set is read-only. Mutating paths need explicit opt-in (`--allow-mutate` or an Eclipse preference). Exclude `.tfstate`. Keep secrets out of MCP config, logs, and results. | Planned tests named below. Those tests do not exist yet. |

B9 sits beside the accepted boundaries:

| Id | Boundary (as written in threat-model.md) |
|----|------------------------------------------|
| B1 | Local files: the editor reads and writes `.tf`, `.tofu`, `.tfvars` and test files in the workspace. |
| B2 | Subprocess: the plugin runs `tofu providers schema`. |
| B3 | Parser input: file text from the user or from third-party modules goes into the parser. |
| B4 | Install and update: Eclipse p2 gets the plugin from `https://terraarch.net/update` and the Eclipse Marketplace. |
| B5 | Browser links: the preference page opens web links (terraarch.net, GitHub issues, GitHub sponsors). |
| B6 | Git fetch of module sources (network). |
| B7 | Lock file: the plugin reads `.terraform.lock.hcl` as text. |
| B8 | Local H2 store: `providers.mv.db` via `ProviderStoreFile` and `StorageCache`. |

How MCP uses the existing boundaries:

- B1: MCP reads the same workspace files. Mutating methods write the same files. Eclipse mode must keep undo. Standalone mode writes files only after opt-in. Path confinement is required.
- B2: `provider_schema` with `refresh: true` may run the same `providers schema -json` probe. Same args, same timeout, same private probe folder, never init.
- B3: MCP sends file text into `ParseBuffer` and `HclLexer`. Keep `r[parse.no-throw]`. Keep a time limit on parse when the caller asks for one.
- B4: MCP jars that ship on the update site follow the same signed p2 path. Standalone jars need their own ship path. This draft does not change B4.
- B5: MCP does not open a browser.
- B6: v1 MCP has no network git clone tool. IDE git fetch stays on B6. A later MCP fetch tool would stay default off, with submodules off. That tool is deferred past v1.
- B7: `provider_versions` reads lock text only. No write. No command.
- B8: MCP may read `StorageCache`. It must keep the local embedded URL rules. It must not add tcp or ssl URLs. The CLI uses its own `providers.mv.db` in v1.

## Threats

### Cross-origin and DNS rebinding on localhost

A page in a browser can send HTTP to `127.0.0.1`. DNS rebinding can make a remote name resolve to loopback. Without an Origin check and a session token, that page could call MCP tools.

Standalone CLI uses stdio. It opens no listen socket. This threat applies to Eclipse Streamable HTTP.

### Unauthorized local process access

Any local process that can open the loopback port could send tool calls. A missing or stolen token would let that process read workspace text.

Standalone stdio trusts the parent process that started `terraarch-mcp`. Eclipse mode needs a per-session token.

### Path traversal outside the workspace root

A tool call can pass `../` or an absolute path. Without canonical confinement, MCP could read or write files outside the workspace.

### Unintended file mutation

Mutating tools can rename text or apply a quick fix. An LLM client could write files without a human confirm step.

Humans confirm rename in a wizard today. Default MCP mode is read-only. `rename` and `quickfix` default to `dry_run: true`.

### Secret or `.tfstate` disclosure

Workspace folders can hold `.tfstate`, license keys, and cloud keys. A tool that reads file text could leak those values to the LLM client.

The threat model says the plugin stores no personal data of another person. MCP must not add a secret store. MCP must not return license keys, cloud keys, or state files. MCP must not read `.tfstate`.

The Eclipse discovery token is a local session secret. It is not a cloud secret. Logs must not print it. The token file must not live in the workspace.

### H2 lock contention

`StorageCache` opens a local `jdbc:h2:` file URL with no `AUTO_SERVER`. A second process that opens the same `providers.mv.db` can fail the H2 file lock. `StorageCache` then falls back to an in-memory database. That fallback hides the lock error and serves an empty memory store.

If Eclipse and the standalone CLI shared one file, `provider_versions` could return an empty H2 list after a silent fallback.

## Mandatory controls

These controls are required before B9 can move from DRAFT to the threat model.

1. Bind `127.0.0.1` only in Eclipse mode. Do not bind `0.0.0.0` or a remote address. Standalone mode uses stdio only and opens no listen socket.

2. Check the HTTP Origin on Eclipse Streamable HTTP. Require a per-session bearer token on each request. Store the token in `mcp-endpoint.json` with mode 0600 under the plugin state location. Delete that file on shutdown. Reject a request with no valid token. Reject a request that fails the Origin check.

3. Confine every path to the canonical workspace root. Resolve the path. Reject a result that leaves the root. Standalone mode takes `--workspace <dir>` as that root.

4. Keep MCP read-only by default. Mutating paths are `rename` and `quickfix` with `dry_run: false`. Those paths need `--allow-mutate` or an Eclipse preference. Preview with `dry_run: true` stays available.

5. Exclude `.tfstate`. File reads in MCP tools return `MCP_TFSTATE_FORBIDDEN` for a `.tfstate` path. Do not return license keys or cloud keys in MCP results.

6. Give the standalone CLI its own `providers.mv.db` in v1, for example `~/.terraarch/mcp/providers.mv.db`. Do not open the Eclipse state file from the CLI. Keep the B8 local embedded `jdbc:h2:` URL rules.

7. Keep schema probe on the B2 rules: `providers`, `schema`, `-json`, private probe folder, timeout, never init, never open backend or state.

8. Keep v1 MCP off the B6 git clone path. Network module fetch is deferred past v1. If a later version adds that path, keep default off, submodules off, and the checkout folder as the IDE uses.

## B9 automated test plan

These tests do not exist yet. Names below are the planned test names.

| Planned test | What it proves |
|--------------|----------------|
| `B9LoopbackBindTest` | Eclipse MCP binds `127.0.0.1` only. A bind to another address fails closed. |
| `B9StdioNoSocketTest` | Standalone CLI opens no listen socket. Transport is stdio JSON-RPC 2.0. |
| `B9OriginCheckTest` | Eclipse mode rejects a request whose Origin is not allowed. |
| `B9DnsRebindOriginTest` | Eclipse mode rejects a request that arrives after a rebinding Origin. |
| `B9SessionTokenRequiredTest` | Eclipse mode rejects a request with no token and a request with a wrong token. |
| `B9EndpointFileModeTest` | `mcp-endpoint.json` is mode 0600, holds host, port, and token, and is deleted on shutdown. |
| `B9TokenNotLoggedTest` | Logs and MCP results do not contain the session token. |
| `B9PathConfinementTest` | A path with `..` or an absolute path outside the root returns `MCP_PATH_OUTSIDE_ROOT`. |
| `B9CanonicalRootTest` | A symlink that leaves the workspace root is rejected after canonical resolve. |
| `B9ReadOnlyDefaultTest` | `rename` and `quickfix` with `dry_run: false` return `MCP_MUTATE_DISABLED` without opt-in and write no file. Default `dry_run: true` writes no file. |
| `B9MutateOptInTest` | With `--allow-mutate` or the Eclipse preference, `rename` or `quickfix` with `dry_run: false` may run. |
| `B9DryRunDefaultTest` | A `rename` or `quickfix` call with no `dry_run` field, or with `dry_run: true`, writes no file. |
| `B9TfstateExclusionTest` | A `.tfstate` path returns `MCP_TFSTATE_FORBIDDEN`. The result body has no state text. |
| `B9SecretRedactionTest` | MCP results and logs do not contain license keys or cloud keys from workspace files. |
| `B9H2SeparateFileTest` | The CLI opens its own `providers.mv.db`. It does not open the Eclipse state file. |
| `B9H2LocalUrlTest` | MCP H2 open keeps the B8 local `jdbc:h2:` rules and rejects tcp and ssl URLs. |
| `B9SchemaProbeArgsTest` | `provider_schema` with `refresh: true` uses `providers schema -json` and never runs init. |
| `B9ModuleFetchDeferredTest` | v1 MCP exposes no network git clone tool. Module fetch stays deferred past v1. |

When these tests land, copy the B9 row into `docs/security/threat-model.md` and point the Test column at the real test classes.

## Status

DRAFT, 2026-12-21. `docs/security/threat-model.md` is not changed yet.
