# V2V wave 1 — progress (local only, no push)
Started 2026-12-01 14:10 CT. Worktrees: plugin/ (eclipse-terra-arch, branch v2v-wave-1 from b3644ad), acc/ (terraform-accumulator, branch v2v-wave-1 from 2d48d76).
- [ ] acc: pom (JUnit 5.11, jqwik, Jazzer, JaCoCo, PIT)
- 14:01 props1 EXIT=1
- 14:01 props2 EXIT=0
- 14:03 fuzz-regress EXIT=0
- 14:05 fuzz-60s EXIT=1
- 14:06 acc-verify EXIT=0
- 14:09 assist-test EXIT=0
- 14:09 outline-unit EXIT=0
- chain-plugin-tests done
- 14:11 acc-pit EXIT=0
- chain-acc done
- 14:12 fuzz-60s-nojacoco EXIT=1
- 14:14 plugin-package EXIT=0
- chain2 done
- 14:15 fuzz-60s-nohook EXIT=1
- 14:17 fuzz-60s-excl EXIT=1
- 14:25 FINAL. plugin a31c779 (4 V2V commits + evidence), acc a6ea215 (5 commits). Tycho package EXIT=0. score.sh: overall 5.6 D/F. Mutants 3.0 (PIT 13%), Coverage 4.6, Fuzz long run crashes in Jazzer hook (see acc/docs/v2v/README.md). No push.
- 14:44 fuzz-60s-fix EXIT=1
