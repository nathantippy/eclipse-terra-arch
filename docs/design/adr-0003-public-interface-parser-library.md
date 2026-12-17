Status: DRAFT for Nathan's review, 2026-12-17. Nathan approves or changes each choice and reason.

# ADR 0003: Public interface is the parser types

## Context

The plugin imports 26 types from `com.javanut.terraform`. The count is the unique import names under `terra-arch/src/main/java`. There is no static import of that package.

The 26 types are:

- `com.javanut.terraform.parse.BlockType`
- `com.javanut.terraform.parse.FieldNamesParse`
- `com.javanut.terraform.parse.ParseBuffer`
- `com.javanut.terraform.parse.ParseState`
- `com.javanut.terraform.parse.doc.DocumentTokenMap`
- `com.javanut.terraform.parse.doc.ProviderConstraintImpl`
- `com.javanut.terraform.parse.doc.ThemeColors`
- `com.javanut.terraform.parse.doc.TokenCollector`
- `com.javanut.terraform.parse.doc.TokenSelector`
- `com.javanut.terraform.parse.doc.TypeColors`
- `com.javanut.terraform.structure.GatherProposals`
- `com.javanut.terraform.structure.GatherProposalsVisitor`
- `com.javanut.terraform.structure.GatheredFieldType`
- `com.javanut.terraform.structure.IndexNode`
- `com.javanut.terraform.structure.IndexNodeDefinition`
- `com.javanut.terraform.structure.IndexNodeUsage`
- `com.javanut.terraform.structure.RecordVisitor`
- `com.javanut.terraform.structure.SDRPosition`
- `com.javanut.terraform.structure.StorageCache`
- `com.javanut.terraform.structure.StructureDataFile`
- `com.javanut.terraform.structure.StructureDataModule`
- `com.javanut.terraform.structure.StructureDataModuleManager`
- `com.javanut.terraform.structure.walker.GatherInBoundProposals`
- `com.javanut.terraform.structure.walker.GatherProposalsAdapter`
- `com.javanut.terraform.structure.walker.GatherProposalsAdapterData`
- `com.javanut.terraform.structure.walker.GatherSelection`

`Bundle-ClassPath` names `lib/terraform-parser.jar` at `terra-arch/META-INF/MANIFEST.MF:33`. The shade filter keeps `com/javanut/terraform/parse/**`, `model/**`, `schema/**`, `structure/**`, `provider/*.class`, `provider/client/**`, and `provider/gitfetch/GitUtil*.class`. Those lines are `terraform-accumulator/accumulator/pom.xml:305` to `pom.xml:311`.

## Decision

The public parser surface for this plugin is these 26 types. The plugin names them in import lines.

## Rejected choices

Proposal: ship the full accumulator jar as the plugin library. Proposed reason, Nathan to confirm: the shade include list keeps a subset, and the bundle classpath names only `terraform-parser.jar`.

Proposal: add a small facade and stop importing these types. Proposed reason, Nathan to confirm: the plugin has no facade type. The import lines name the parser types.

## Consequences

A rename or a removal of one of these 26 types breaks the plugin compile. Classes in the jar that have no import in `terra-arch/src/main/java` are outside this surface.

## Date

2026-12-17 (draft).
