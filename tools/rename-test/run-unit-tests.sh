#!/bin/bash
# Runs the plain JUnit 4 tests of rename.references and rename.batch. No Eclipse needed.
# usage: run-unit-tests.sh   (from any folder)
set -eu
HERE=$(cd "$(dirname "$0")/../.." && pwd)
export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}; export PATH=$JAVA_HOME/bin:$PATH
M2=${M2:-$HOME/.m2/repository}
CP="$HERE/terra-arch/lib/terraform-parser.jar:$M2/org/slf4j/slf4j-api/1.7.36/slf4j-api-1.7.36.jar:$M2/org/slf4j/slf4j-simple/1.7.25/slf4j-simple-1.7.25.jar:$M2/junit/junit/4.13.2/junit-4.13.2.jar:$M2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar"
OWN_OUT=
if [ -z "${OUT:-}" ]; then
  OUT=$(mktemp -d /tmp/ta-rename-ut.XXXXXX)
  OWN_OUT=$OUT
fi
trap 'if [ -n "$OWN_OUT" ]; then rm -rf -- "$OWN_OUT"; fi' EXIT
timeout 120 javac -d "$OUT" -cp "$CP" \
  "$HERE/terra-arch/src/main/java/net/terraarch/refactor/rename/FileChangeVisitor.java" \
  "$HERE/terra-arch/src/main/java/net/terraarch/refactor/rename/RenameRequests.java" \
  "$HERE/terra-arch/src/main/java/net/terraarch/refactor/rename/RenameFieldGatherParse.java" \
  "$HERE/terra-arch/src/main/java/net/terraarch/refactor/rename/RenameFieldGatherJson.java" \
  "$HERE/terra-arch/src/main/java/net/terraarch/refactor/rename/JsonRenameSelection.java" \
  "$HERE"/tools/rename-test/unit/*.java
timeout 60 java -Dorg.slf4j.simpleLogger.defaultLogLevel=error -cp "$OUT:$CP" org.junit.runner.JUnitCore \
  net.terraarch.refactor.rename.RenameReferencesTest \
  net.terraarch.refactor.rename.RenameBatchTest \
  net.terraarch.refactor.rename.RenameModuleTest \
  net.terraarch.refactor.rename.JsonRenameTest \
  net.terraarch.refactor.rename.JsonRenameSelectionTest \
  net.terraarch.refactor.rename.JsonRenameMutationTest
