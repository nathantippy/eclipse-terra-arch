# Local rollback rehearsal

Date and time: 2026-12-23 13:22:15 CST
Commit: af5214c3d815db3cab615bbab671207ada88e87b
This is a local rehearsal on a temporary directory. It is not a production rehearsal.

## Steps

1. Make or find site version A and version B. exit=0
Source: Used two real locally built p2 repositories: /home/user/git/wt/r13-pipe/update-repo/target/repository and /home/user/git/eclipse-terra-arch/update-repo/target/repository.
2. Publish A to the local site and keep a copy of A. exit=0
3. Publish B to the local site and remove files not in B. exit=0
4. Restore the kept copy of A and remove files not in A. exit=0
5. Verify SHA-256 of metadata and jars, and check for extra files. exit=0

Final result: PASS
