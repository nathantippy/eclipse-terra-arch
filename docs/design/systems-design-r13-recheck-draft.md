Status: DRAFT for Nathan

# SystemsDesign r13 recheck

This note rechecks the 8.0 counts at plugin `af5214c` and accumulator `7871921`.
It does not change an approved file.
Nathan decides each open point.

## Commits

Plugin worktree `/home/user/git/wt/r13-design` HEAD is `af5214c3d815db3cab615bbab671207ada88e87b`.
Accumulator `/home/user/git/terraform-accumulator` HEAD is `7871921480c4d54c85687d76f965ae148db89136`.

## Heavy choices (H, Hj)

The section 9.6 commands ran at both repo roots.
Hits in `target`, `.git`, `fixtures`, and `testdata` were ignored, as the skill says.
Test text and `docs/v2v` rubric text were not counted, as earlier rounds did.

Plugin repo:

- `spa`, `cluster`, `relational_db`, `scheduled_work`, `third_party_service`, `other_language`: no counted hit.
- `stateful_server`: `stickiness` hits `terra-arch/src/test/resources/testLarge.json` and `docs/v2v` text. Not counted.
- `idle_compute`: `aws_instance` hits test Java under `tools/`, plus `terra-arch/src/test/resources/testLarge.json` and `docs/v2v`. A search of `terra-arch/src/test` for `aws_instance` in `*.java` finds 0 files. Not counted.
- `iac_tool`: `tools/outline-test/fixtures/deep.tf`. The skill ignores `fixtures`. Not counted.
- `many_deployables`: no `Dockerfile`. Not above 3.
- `no_local_run`: `README.md` lines 20 and 22 match `./scripts/local-run.sh`. Does not fire.

Accumulator repo:

- Same test-text pattern for `aws_instance` and `stickiness`. Not counted.
- `iac_tool:terraform` fires. `git ls-files 'backend-terraform/*.tf' | wc -l` prints 10.
- Test `.tf` files under `accumulator/src/test/resources` and `unit-test-git` are parser data. Earlier rounds did not count them as a second id.
- `many_deployables`: one file, `accumulator/collectProvidersBatch/Dockerfile`. Not above 3.
- `no_local_run`: `README.md` line 28 matches `./scripts/local-run.sh`. Does not fire.
- Justification: `docs/design/heavy-choices.md` line 11 is `Heavy choice: iac_tool:terraform`. Line 14 is `Measured need: 44`.

New files since the last 8.0 score (ADR 0006, MCP spec, PGP scripts, PGP docs) add no new counted heavy-choice hit.

Count if the earlier rules still hold: `H = 1`, `Hj = 1`, `Hj / H = 1.0`.

Doubt: a raw grep still matches the test strings. A judge who counts those hits would set `Hj / H` below 1.0.

## Ds

`Ds = 1` needs a decision record or a readme architecture section, each record readable, and the design names nothing that the code does not have.

ADR 0001 to ADR 0005 and `failure-model.md` still name parts the code has.
The plugin README has no architecture section. Line 24 is `## Design and quality documents`.

ADR 0006 line 7 says: `No MCP server exists in eclipse-terra-arch or terraform-accumulator today.`
The same ADR then names parts the code does not have:

- Line 35: `The shared pure-Java MCP core lives in a new plain Maven module in terraform-accumulator.`
- Line 39: `The standalone CLI uses its own providers.mv.db file in v1, for example ~/.terraarch/mcp/providers.mv.db`
- Line 43: `Embedded Eclipse mode uses Streamable HTTP on 127.0.0.1 with a per-session token stored in a mode-600 mcp-endpoint.json file`
- Line 45: `The standalone CLI speaks MCP JSON-RPC 2.0 over stdio.`

Search command:

```
grep -rlE 'mcp|MCP|json-rpc|JSON-RPC' --include='*.java' --include='*.xml' \
  /home/user/git/wt/r13-design /home/user/git/terraform-accumulator \
  --exclude-dir=target --exclude-dir=.git
```

Result: 0 files.

Finding: ADR 0006 is readable. It also names MCP parts that the code does not have.
The skill 1.0 row says: `the design names a part that the code does not have`.
If a judge counts ADR 0006 as current design, `Ds` is not 1, and the cell falls to the low band.

`docs/spec/mcp.md` is a spec. Skill 9.6 says look at decision records, the readme architecture section, the failure model, and the heavy choices.
A judge could still count `mcp.md` as design, because README line 27 lists it under design documents, and because `mcp.md` line 6 names two runtimes and one MCP core.
`mcp.md` line 8 also says no MCP server exists today.
If a judge counts `mcp.md` as design, the same missing parts appear.

Smallest honest fix, as an option, not a change:

Move ADR 0006 out of `docs/design`, keep its text and approval, and move it back when the MCP code lands. This is a choice for Nathan. See question 1.
The other honest fix is to wait until the named MCP parts exist in code.
Asking the judge to score `Ds` on shipped records only does not fix `Ds`, because the judge reads every design file at the commit.

This draft does not edit ADR 0006.

## Fm

`failure-model.md` line 3 says: `Each row is an external dependency the plugin code uses.`

PGP files:

- `scripts/release-pgp-setup.sh`
- `scripts/release-pgp-build.sh`
- `scripts/release-pgp-restore.sh`
- `docs/release-pgp-signing.md`

Those files call AWS Secrets Manager and, with `--publish`, `keys.openpgp.org`.

Search of plugin and parser product sources:

```
grep -rn --include='*.java' --include='pom.xml' --include='MANIFEST.MF' \
  -iE 'secretsmanager|openpgp' \
  terra-arch terraform-accumulator/accumulator/src/main \
  terraform-accumulator/accumulator/pom.xml
```

Result: no match.

`docs/release-pgp-signing.md` line 9 says signing is optional and a default build does not use it.

Finding: AWS Secrets Manager and `keys.openpgp.org` are dependencies of the release process on the build machine.
They are not dependencies that the plugin code uses.
Under the failure-model scope line, they do not need a product row.
`Fm` stays 1 if that scope line still holds.

If Nathan wants the release process in the failure model, these DRAFT rows come from the script code:

| Dependency | How it fails | How the failure is seen | What the system does next |
| --- | --- | --- | --- |
| AWS Secrets Manager, passphrase secret `terraarch/release/pgp-passphrase`. `release-pgp-build.sh:243` calls `aws secretsmanager get-secret-value`. Setup uses describe, create, and put (`release-pgp-setup.sh:249`, `:277`, `:281`). Restore reads the same secret (`release-pgp-restore.sh:80`). | The `aws` program is missing (`release-pgp-build.sh:241`). The CLI call fails. The secret is empty (`release-pgp-build.sh:251`). Setup finds the secret and `--rotate` is off (`release-pgp-setup.sh:261`). | Build prints the AWS error path by writing the secret fetch to a file. Empty passphrase: `The passphrase file is empty.` Setup: `Could not check whether the AWS secret exists.` or `The secret ... already exists.` Restore: `Could not read the AWS secret`. | The script exits. It does not run the signed Maven build. It does not upload to S3 (`release-pgp-build.sh` header). Local test mode skips AWS (`--local-test-dir`). |
| `keys.openpgp.org`. Setup sends the public key only when `--publish` is set (`release-pgp-setup.sh:308`). The flag is off by default (`release-pgp-setup.sh:43`). | `gpg --send-keys` fails. | Setup prints `Could not send the public key to keys.openpgp.org.` | The script exits. The key may already exist in the local GnuPG home. Publish stays off unless the operator sets the flag. |

These rows are DRAFT. They are not added to `failure-model.md`.

## Dr / D

Earlier 8.0 rounds set `D = 5`: language, wire format, public interface, deploy target, and H2 store.
Each of those five has an ADR with a rejected choice and a reason.

| Choice | ADR | Rejected choice and reason |
| --- | --- | --- |
| Language Java 21 | ADR 0001 | Kotlin, and a Rust parser. Reasons confirmed 2026-12-17. |
| Wire format `ParseBuffer.tokenizeDocument` | ADR 0002 | JSON tree, and parse only on save. Reasons confirmed 2026-12-17. |
| Public interface: 26 parser types | ADR 0003 | Full accumulator jar, and a facade. Reasons confirmed 2026-12-17. Recheck command still prints 26 unique imports. |
| Deploy target: p2 site and product | ADR 0004 | Product only, and p2 site only. Reasons confirmed 2026-12-17. |
| Storage engine H2 as a separate OSGi bundle | ADR 0005 | Shade H2 into the parser jar. Nathan's reason on 2026-12-17. |

The skill also lists each third-party service as a hard-to-undo choice.
The failure model names tofu or terraform, a git remote through jgit, and the Eclipse update site.
ADR 0004 covers the update site as the deploy target.
No ADR covers tofu or terraform as a third-party program.
No ADR covers the git remote as a third-party service.
If a judge adds those two services to `D`, then `Dr / D` is not 1.0.

MCP decisions: ADR 0006 records rejected choices for a planned MCP server.
Those choices are not in the code yet.
They do not add a shipped hard-to-undo choice today.
They will add public interface, wire format (JSON-RPC), and a second H2 file path when the code lands.

PGP key: `release-pgp-setup.sh` makes an RSA 4096 signing key.
That key is a release-process choice.
No ADR covers it.
The plugin code does not use the key.
If `D` counts only shipped product choices, the PGP key does not add to `D`.

## What 9.0 and 10.0 still need

9.0 needs all 8.0 checks, then `Bm = 2` and `Rb = 1`.
This round drafts budgets and a rollback heading.
Those drafts are not approved.
`Bm` and `Rb` stay open until Nathan accepts them.

10.0 needs `Pl = 1` (a dated 12-month plan) and `Cu = 1` (the design names each import between top-level modules).
This round does not write a 12-month plan.
`module-imports-draft.md` lists the imports as a DRAFT.

## 8.0 count at these commits

If the judge keeps the earlier reading:

- `Ds = 1` only if ADR 0006 is not counted as current design, or if planned names are allowed.
- `Hj / H = 1.0` if test text is not counted.
- `Dr / D = 1.0` if `D` stays the five earlier choices.
- `Fm = 1` if the failure model stays scoped to plugin code.

A strict reading of ADR 0006 drops `Ds`.
A strict reading of third-party services drops `Dr / D`.
Nathan decides those two readings.
