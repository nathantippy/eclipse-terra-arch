Status: reference list. Nathan has not chosen the module definition for Cu.

# Module imports

This file lists top-level modules and the imports between them.
`Cu = 1` needs the design to name each import between top-level modules.
Nathan has not chosen the module definition for Cu.
This list is a check of the files named below.
It does not name MCP parts.

## Command used to list the files

```
grep -n '<module>' pom.xml
grep -n 'Require-Bundle\|Import-Package\|Bundle-ClassPath' terra-arch/META-INF/MANIFEST.MF
grep -n 'Require-Bundle\|Import-Package' terra-arch-tests/META-INF/MANIFEST.MF
grep -n 'plugin' terra-arch-feature/feature.xml
grep -n 'artifactId\|groupId' terra-arch/pom.xml terra-arch-tests/pom.xml
grep -rh --include='*.java' '^import com\.javanut\.terraform' terra-arch/src/main/java | sort -u
```

## Candidate top-level modules

Maven modules in parent `pom.xml` lines 266 to 272:

1. `terra-arch` (plugin `net.TerraArch.editor`)
2. `terra-arch-tests`
3. `terra-arch-platform`
4. `terra-arch-feature`
5. `update-repo`
6. `build-product`
7. `upload-image`

Shipped library that is not a Maven module in this repo:

8. `terra-arch/lib/terraform-parser.jar` from terraform-accumulator

OSGi bundles named by the plugin or the feature:

9. `com.h2database` 2.5.252 (`feature.xml:19` to `:22`, parent `pom.xml:40` to `:42`)
10. Eclipse platform bundles in `MANIFEST.MF` `Require-Bundle` lines 9 to 29, including `org.eclipse.jgit`

`tools/` is not a shipped module.

## Imports and dependencies

### Parent reactor

`pom.xml` lists the seven Maven modules.
Parent `pom.xml:39` to `:43` depends on `com.h2database:h2:2.5.252` for the Tycho target.

### terra-arch

`MANIFEST.MF` `Require-Bundle`:

- `org.eclipse.ui`
- `org.eclipse.core.runtime`
- `org.eclipse.core.resources`
- `org.eclipse.jface.text`
- `org.eclipse.jface`
- `org.eclipse.text`
- `org.eclipse.ui.editors`
- `org.eclipse.ui.workbench.texteditor`
- `org.eclipse.ui.workbench`
- `org.eclipse.ui.ide`
- `org.eclipse.ui.views`
- `org.eclipse.ui.navigator`
- `org.eclipse.ui.genericeditor`
- `org.eclipse.help`
- `org.eclipse.swt`
- `org.eclipse.ltk.core.refactoring`
- `org.eclipse.ltk.ui.refactoring`
- `org.eclipse.equinox.p2.engine`
- `org.eclipse.equinox.p2.core`
- `org.eclipse.equinox.p2.repository`
- `org.eclipse.jgit`

`MANIFEST.MF` `Import-Package`:

- `org.osgi.service.prefs`
- `org.slf4j`
- `org.h2`
- `org.h2.tools`

`Bundle-ClassPath`: `.` and `lib/terraform-parser.jar`.

`terra-arch/pom.xml` test dependency: `junit:junit:4.12`.
`terra-arch/pom.xml` compile dependency: `org.slf4j:slf4j-api:1.7.36`.

Java imports from `com.javanut.terraform` in `terra-arch/src/main/java`: 26 unique types.
That list matches ADR 0003.

The plugin Java also imports `com.javanut.pronghorn.util.TrieParserReader` (`TerraArchActivator.java:44`). That type is inside the shaded parser jar.

### terra-arch-tests

`terra-arch-tests/pom.xml:16` to `:20` depends on plugin `net.TerraArch.editor` 1.2.0.
`MANIFEST.MF` requires `net.TerraArch.editor`, `org.junit`, `org.eclipse.core.runtime`, `org.eclipse.core.resources`, `org.eclipse.ui`.
Surefire adds `com.h2database` 2.5.252 (`terra-arch-tests/pom.xml:56` to `:57`).

### terra-arch-feature

`feature.xml` includes plugin `net.TerraArch.editor` 1.2.0 and plugin `com.h2database` 2.5.252.

### terra-arch-platform

The target file points at Eclipse 2025-03 and 2025-09 p2 sites.
It adds Maven artifact `com.h2database:h2:2.5.252`.
It lists unit `org.eclipse.jgit`.

### update-repo

Packaging `eclipse-repository`.
`category.xml` names feature `net.TerraArch` 1.2.0.
Upload profiles use `aws-maven-plugin` to bucket `terraarch.net`. That is a build-time deploy path, not a plugin Java import.

### build-product

Packaging `eclipse-repository`.
`terraarch.product` uid `terraarch`, version `1.2.0`.
The product build materializes product id `terraarch`.

### upload-image

Packaging `pom`.
Uses `aws-maven-plugin` in upload profiles.
This is a build module, not a runtime import of the editor.

### terraform-parser.jar

The plugin loads this jar from `Bundle-ClassPath`.
The jar does not contain `org/h2` or `org/eclipse/jgit`.
H2 and jgit stay outside the jar.

## Count note

If top-level modules are the seven Maven modules plus the parser jar plus `com.h2database` plus each Eclipse bundle in `Require-Bundle`, then `Cu` needs every line above.
If top-level modules are only the seven Maven modules, the list is shorter, and the parser jar and H2 become internal details.
Nathan has not chosen the module definition for Cu.
