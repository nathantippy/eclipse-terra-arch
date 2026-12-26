# Local script runs

Date: 2026-12-23.
Worktree: `/home/user/git/wt/r13-pipe`.
Accumulator: `/home/user/git/terraform-accumulator` at commit `7871921`.
Each Maven command ran under `flock /tmp/ta-heavy.lock`.

## 1. Spec status

Command:

    bash scripts/ci-spec-status.sh /home/user/git/terraform-accumulator

Exit code: 0.
Log: `docs/pipeline/logs/ci-spec-status-2026-12-23.log`.
The workflow default path is `terraform-accumulator` under the repo root. This local run passed the sibling path as the first argument.

## 2. Accumulator property tests

Command:

    flock /tmp/ta-heavy.lock env TERRAFORM_ACCUMULATOR=/home/user/git/terraform-accumulator bash scripts/ci-accumulator-properties.sh

Exit code: 0.
Log: `docs/pipeline/logs/ci-accumulator-properties-2026-12-23.log`.
The workflow does not set `TERRAFORM_ACCUMULATOR`. The default path stays `terraform-accumulator`.

## 3. Maven package

Command:

    flock /tmp/ta-heavy.lock bash scripts/ci-build.sh

Exit code: 0.
Log: `docs/pipeline/logs/ci-build-2026-12-23.log`.
The log ends with BUILD SUCCESS.

## 4. Local rollback rehearsal

Command:

    bash scripts/rehearse-rollback-local.sh

Exit code: 0.
Log: `docs/pipeline/rehearsal-rollback-local-2026-12-23.md`.
