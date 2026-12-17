Status: DRAFT for Nathan's review, 2026-12-17. Nathan approves or changes each choice and reason.

# ADR 0001: Language is Java

## Context

The plugin source is Java under `terra-arch/src/main/java`.

The bundle needs JavaSE-21. The line is `terra-arch/META-INF/MANIFEST.MF:8`.

The parent build sets the compiler target to 21 at `pom.xml:38`. It sets the source to 21 at `pom.xml:39`.

The Tycho compiler sets source, target, and compilerVersion to 21 at `pom.xml:65` to `pom.xml:67`.

The parser project sets the compiler source to 21 at `terraform-accumulator/accumulator/pom.xml:21`. It sets the target to 21 at `pom.xml:22` in that file.

The plugin loads the parser from `lib/terraform-parser.jar`. That jar is on `Bundle-ClassPath` at `MANIFEST.MF:33` to `MANIFEST.MF:34`.

## Decision

The plugin and the parser library stay Java 21.

## Rejected choices

Proposal: write the plugin in Kotlin. Proposed reason, Nathan to confirm: the Tycho compiler in `pom.xml` is set to Java 21, and this repo has no Kotlin build file.

Proposal: move the parser to Rust and call it from Java. Proposed reason, Nathan to confirm: the editor calls `ParseBuffer.tokenizeDocument` in the same Java process. The build has no second language runtime.

## Consequences

Eclipse loads this bundle on Java 21. The parser jar is Java bytecode on the bundle classpath. A language change needs a new compiler setting and a new `Bundle-RequiredExecutionEnvironment` line.

## Date

2026-12-17 (draft).
