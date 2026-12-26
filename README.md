# eclipse-terra-arch
eclipse plugin for terraform support

Plugin in the eclipse marketplace for editing TF files.

* Color syntax
* Auto complete
* No need to wait for save, gives results as you type
* Detects loops in your TF
* Matches nested () in different ranbow colors
* Refactoring rename across all your TF files
* Usage finder to know where something is used or if something is never used.

https://terraarch.net/

## Build and run on your computer

Build, test, and start the standalone product (Linux x86_64, JDK 21, Maven 3.9):

    ./scripts/local-run.sh

Build and test only: `./scripts/local-run.sh --build-only` runs `tools/ui-test-xvfb.sh` (`mvn -B verify` under Xvfb). It then downloads the headless test jars and runs each `tools/*/run-unit-tests.sh`.

## Design and quality documents

* Behavior spec: `docs/spec/terraarch.md`. Rule status: `tools/spec-status.sh ../terraform-accumulator`.
* Threat model (DRAFT): `docs/security/threat-model.md`.
* PGP signing of the p2 update site (optional): `docs/release-pgp-signing.md`.
* V2V score evidence: `docs/v2v/`.

Planned work (no MCP code yet): MCP spec `docs/spec/mcp.md` and ADR 0006 `docs/spec/adr-0006-mcp-server-architecture.md`.
