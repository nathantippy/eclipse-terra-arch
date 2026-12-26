# Fresh clone proof

Date: 2026-12-26.
This proof clones both repos on this machine.
It builds and tests from those clones.
It does not push. It does not deploy.

Plugin commit: `392d2fef19768e39408ba1bdb8b240b15a9dcbec`.
Accumulator commit: `982f664bda33d4e499e9e4f5abee3738b2f05553`.
Compact log: `docs/pipeline/logs/fresh-clone-2026-12-26.log`.
Full logs: `/home/user/v2v-logs/r13-int-fresh-*.log`.

## 1. Did both clones start from empty folders?

Yes.

The compact log line `clone-plugin=0` and line `clone-acc=0` show both clones exited 0.
The clone command was `git clone --no-local --branch v2v-wave-1`.
The clone root was `/tmp/r13-fresh-clone`.
That folder was removed after the proof.

## 2. Did the plugin build use an empty Maven cache?

Yes.

`docs/pipeline/logs/fresh-clone-2026-12-26.log` line 2:
`m2 entries before: 0`

Line 3:
`commit: 392d2fef19768e39408ba1bdb8b240b15a9dcbec`

Line 5:
`command: MVN_ARGS=-Dmaven.repo.local=/tmp/r13-fresh-clone/m2-plugin ./scripts/local-run.sh --build-only`

`/home/user/v2v-logs/r13-int-fresh-plugin.log` line 1 is the same cache count.
Line 2 is the same commit.
Line 1334 is `Tests run: 9, Failures: 0, Errors: 0, Skipped: 0`.
Line 2812 is `EXIT=0`.

The compact log prints these headless results:

- jumpdef `OK (5 tests)`
- markers `OK (5 tests)`
- outline `OK (10 tests)`
- outline-view `OK (4 tests)`
- quickfix `OK (25 tests)`
- rename `OK (11 tests)`
- security `OK (7 tests)`

## 3. Did the accumulator build use an empty Maven cache?

Yes.

Compact log line 38:
`m2 entries before: 0`

Line 39:
`commit: 982f664bda33d4e499e9e4f5abee3738b2f05553`

Line 41:
`command: cd accumulator && mvn -B -Dmaven.repo.local=/tmp/r13-fresh-clone/m2-acc verify`

Line 42:
`Tests run: 907, Failures: 0, Errors: 0, Skipped: 0`

Line 45:
`EXIT=0`

`/home/user/v2v-logs/r13-int-fresh-acc.log` line 1 is `m2 entries before: 0`.
Line 14374 is `Tests run: 907, Failures: 0, Errors: 0, Skipped: 0`.
Line 15045 is `EXIT=0`.

The clean clone ran 907 tests.
The working tree verify ran 1544 tests.
The extra 637 tests are the local git-ignored fuzz corpus.

## 4. Did assist-test and spec-status pass?

Yes.

The assist-test run used the existing Maven cache offline.
Compact log lines 48 to 49:
`Tests run: 174, Failures: 0, Errors: 0, Skipped: 3`
`BUILD SUCCESS`

The 3 skips are the missing `tofu` binary, as in earlier rounds.

Compact log lines 51 to 53:
`rules=20 implemented=20 verified=20 owner_and_test=20 ratio=1.00`
`plugin=392d2fe accumulator=982f664`
`self_check=ok`

## 5. Does the parser jar stay free of H2?

Yes.

Compact log lines 55 to 56:
`50e8749938f5571ac21d428522ce50d6f5070a9bfd18d4b154228550bc562a9b  /tmp/r13-fresh-clone/eclipse-terra-arch/terra-arch/lib/terraform-parser.jar`
`org/h2 entries: 0`

A live `wc -c` on `terra-arch/lib/terraform-parser.jar` prints 1112526.
A live `unzip -l` count of `org/h2` prints 0.
H2 stays the separate OSGi bundle `com.h2database`.

## Gaps

1. The assist-test fresh run used the existing Maven cache. The plugin and accumulator fresh runs used empty caches.
2. The clean accumulator run has no kept JaCoCo CSV. The kept CSV is from the working tree verify.
3. `/tmp/r13-fresh-clone` was removed after the proof. The kept logs remain.
