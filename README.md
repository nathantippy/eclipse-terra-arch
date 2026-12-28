# eclipse-terra-arch

[![Vote on 1.3.0 Roadmap](https://img.shields.io/badge/KMF--Leaderboard-Vote%20on%201.3.0%20Roadmap-blue)](https://my.kmf-lab.com/leaderboard/kmf-lab/eclipse-terra-arch) Free to view; $1+/mo GitHub Sponsors vote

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

## 1.3.0 Roadmap and Voting

Which of these proposals should land first in 1.3.0?

- Local Terra Architect MCP Server for AI coding tools (GitHub issues [#8](https://github.com/kmf-lab/eclipse-terra-arch/issues/8) and [#9](https://github.com/kmf-lab/eclipse-terra-arch/issues/9))
- Latest OpenTofu 1.13 and Terraform 1.17 language support (GitHub issues [#5](https://github.com/kmf-lab/eclipse-terra-arch/issues/5) and [#6](https://github.com/kmf-lab/eclipse-terra-arch/issues/6))
- Eclipse UX upgrades: Ctrl+Click navigation, Quick Outline, and offline hover docs (GitHub issues [#10](https://github.com/kmf-lab/eclipse-terra-arch/issues/10), [#11](https://github.com/kmf-lab/eclipse-terra-arch/issues/11), and [#14](https://github.com/kmf-lab/eclipse-terra-arch/issues/14))

Vote on the [voting board](https://my.kmf-lab.com/leaderboard/kmf-lab/eclipse-terra-arch). Free to view; $1+/mo GitHub Sponsors vote

Support this work on [GitHub Sponsors](https://github.com/sponsors/kmf-lab). See the [Sponsor honor roll](https://my.kmf-lab.com/leaderboard/honor/kmf-lab).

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
