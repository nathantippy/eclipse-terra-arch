# editor.jar

## What it is

- `terra-arch/editor.jar` is a 2023 jar (653 entries, 1,358,125 bytes, dated 2023-11-18).
- It holds compiled classes of the older editor (`net.terraarch.*`).
- It is not in git (`terra-arch/.gitignore` has `/editor.jar`).

## Rules

- Do NOT remove editor.jar. This is a fixed decision.
- Do NOT commit editor.jar to this public repository.
- The build does not need it. `build.properties` does not include it, and a
  clean clone builds without it (checked 2026-11-27).

## Checksum

- The expected sha256 is in `terra-arch/editor.jar.sha256`:
  `bfb8f77ecc4b6777978d0e82f1d80b980e51be2368481985d704b58c59bc422b`
- To check a copy, run `tools/verify-editor-jar.sh [path-to-editor.jar]`.

## Where copies are

- enoch: `/home/nate/git-2023/eclipse-terra-arch/terra-arch/editor.jar`
- enoch backup: `/home/nate/git-2023/backup-editor-jar-2023/editor.jar.2023-11-18`
- Off enoch: none yet. Both copies are on the same disk.
  Decision for the owner: choose a private place off enoch (for example a
  private bucket or a private repository) and add it to this list.
