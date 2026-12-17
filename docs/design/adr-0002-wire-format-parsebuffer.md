Status: DRAFT for Nathan's review, 2026-12-17. Nathan approves or changes each choice and reason.

# ADR 0002: Wire format is ParseBuffer

## Context

The parser method is `ParseBuffer.tokenizeDocument(byte[] data, ParseState tokenMap)`. It is declared at `terraform-accumulator/accumulator/src/main/java/com/javanut/terraform/parse/ParseBuffer.java:35`.

The method returns a boolean. On `Throwable` it prints the stack, logs `internal error`, and returns false. Those lines are `ParseBuffer.java:40` to `ParseBuffer.java:43`.

The shade plugin writes `target/terraform-parser.jar` at `accumulator/pom.xml:292`. The shaded jar includes `com.javanut.terraform:accumulator`, `com.javanut:pronghorn`, and `com.javanut:pronghorn-pipes`. Those lines are `accumulator/pom.xml:296` to `accumulator/pom.xml:298`.

The plugin classpath is `.` plus `lib/terraform-parser.jar`. The lines are `terra-arch/META-INF/MANIFEST.MF:33` to `MANIFEST.MF:34`.

The plugin calls this method from `DynamicMarkerSet.java:163`, `ReconcilerScanner.java:201`, and `ContentAssistProcessor.java:154`.

The file `terra-arch/lib/terraform-parser.jar` contains `com/javanut/terraform/parse/ParseBuffer.class`. The jar listing has no `org/h2` path and no `org/eclipse/jgit` path.

## Decision

The parser contract stays `ParseBuffer.tokenizeDocument(byte[], ParseState)`. The plugin ships that contract inside the shaded `terraform-parser.jar`.

## Rejected choices

Proposal: parse the file to a JSON tree and pass the tree to the editor. Proposed reason, Nathan to confirm: the callers pass a byte array and a `ParseState`. They do not pass a tree.

Proposal: parse the file only when the user saves. Proposed reason, Nathan to confirm: `ReconcilerScanner.java:201` calls `tokenizeDocument` on the editor bytes during paint.

## Consequences

Markers, paint, and the old content assist path call this method. A new wire format needs a new method and new call sites in the plugin. The shaded jar is the file the bundle loads.

## Date

2026-12-17 (draft).
