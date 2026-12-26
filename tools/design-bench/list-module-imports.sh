#!/usr/bin/env bash
# list-module-imports.sh: print top-level module imports from real files.
# Output goes to stdout. This script does not change product code.
set -euo pipefail

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
cd "$ROOT"

echo "=== parent modules pom.xml ==="
sed -n '265,273p' pom.xml

echo
echo "=== terra-arch MANIFEST Require-Bundle Import-Package Bundle-ClassPath ==="
awk '
  /^Require-Bundle:/ {p=1}
  /^Import-Package:/ {p=1}
  /^Bundle-ClassPath:/ {p=1}
  /^[^ ]/ && !/^Require-Bundle:/ && !/^Import-Package:/ && !/^Bundle-ClassPath:/ {if (p && !/^ /) p=0}
  p {print}
' terra-arch/META-INF/MANIFEST.MF

echo
echo "=== terra-arch-tests MANIFEST ==="
cat terra-arch-tests/META-INF/MANIFEST.MF

echo
echo "=== feature.xml plugins ==="
grep -n 'plugin\|id=\|version=\|url=' terra-arch-feature/feature.xml

echo
echo "=== update-repo category.xml ==="
cat update-repo/category.xml

echo
echo "=== parent pom h2 dependency ==="
sed -n '38,44p' pom.xml

echo
echo "=== terra-arch pom dependencies ==="
sed -n '17,29p' terra-arch/pom.xml

echo
echo "=== terra-arch-tests pom dependencies ==="
sed -n '14,21p' terra-arch-tests/pom.xml
sed -n '38,58p' terra-arch-tests/pom.xml

echo
echo "=== unique com.javanut.terraform imports in terra-arch/src/main/java ==="
grep -rh 'import com.javanut.terraform' terra-arch/src/main/java --include='*.java' \
  | sed 's/.*import //;s/;//' | sort -u

echo
echo "=== command notes ==="
echo "Require-Bundle list: sed -n '9,29p' terra-arch/META-INF/MANIFEST.MF"
echo "Import-Package list: sed -n '30,33p' terra-arch/META-INF/MANIFEST.MF"
echo "Parser types: grep -rh 'import com.javanut.terraform' terra-arch/src/main/java --include='*.java' | sed 's/.*import //;s/;//' | sort -u"
