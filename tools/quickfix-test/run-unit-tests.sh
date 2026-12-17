#!/bin/bash
# Runs the plain JUnit 4 tests of quickfix.versions. No Eclipse needed.
# usage: run-unit-tests.sh   (from any folder)
set -eu
HERE=$(cd "$(dirname "$0")/../.." && pwd)
export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}; export PATH=$JAVA_HOME/bin:$PATH
M2=${M2:-$HOME/.m2/repository}
CP="$M2/junit/junit/4.13.2/junit-4.13.2.jar:$M2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar"
OWN_OUT=
if [ -z "${OUT:-}" ]; then
  OUT=$(mktemp -d /tmp/ta-quickfix-ut.XXXXXX)
  OWN_OUT=$OUT
fi
trap 'if [ -n "$OWN_OUT" ]; then rm -rf -- "$OWN_OUT"; fi' EXIT
timeout 120 javac -d "$OUT" -cp "$CP" \
  "$HERE/terra-arch/src/main/java/net/terraarch/quickfix/VersionQuickFixEdit.java" \
  "$HERE/terra-arch/src/main/java/net/terraarch/quickfix/ProviderVersionChoice.java" \
  "$HERE/terra-arch/src/main/java/net/terraarch/quickfix/LockFileVersions.java" \
  "$HERE"/tools/quickfix-test/unit/*.java
timeout 60 java -cp "$OUT:$CP" org.junit.runner.JUnitCore \
  net.terraarch.quickfix.VersionQuickFixEditTest \
  net.terraarch.quickfix.ProviderVersionChoiceTest \
  net.terraarch.quickfix.LockFileVersionsTest
