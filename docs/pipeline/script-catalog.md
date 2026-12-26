# Pipeline script catalog

This catalog names each script that the Maven workflow calls.
The workflow file is `.github/workflows/maven.yml`.

| Script | Workflow step | What it does |
| --- | --- | --- |
| `scripts/ci-spec-status.sh` | Spec status (every rule has an owner and a test) | Runs `tools/spec-status.sh` against terraform-accumulator. |
| `scripts/ci-accumulator-properties.sh` | Run accumulator property tests | Runs the accumulator `*Properties*Test` Maven tests. |
| `scripts/ci-build.sh` | Build with Maven | Runs `mvn -B package` with the download retry setting. |

`scripts/ci-spec-status.sh` calls `tools/spec-status.sh`. That helper is not a workflow step.
