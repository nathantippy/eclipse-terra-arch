#!/bin/bash
# usage: run-bench.sh FILE.tf | chain N
set -eu
HERE=$(cd "$(dirname "$0")/../.." && pwd)
export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}; export PATH=$JAVA_HOME/bin:$PATH
M2=${M2:-$HOME/.m2/repository}
CP="$HERE/terra-arch/lib/terraform-parser.jar:$M2/org/slf4j/slf4j-api/1.7.36/slf4j-api-1.7.36.jar:$M2/org/slf4j/slf4j-simple/1.7.25/slf4j-simple-1.7.25.jar"
OUT=$(mktemp -d /tmp/ta-outline-bench.XXXXXX)
javac -d "$OUT" -cp "$CP" "$HERE/terra-arch/src/main/java/net/terraarch/outline/OutlinePathMarks.java" "$HERE/tools/outline-test/PathMarksBench.java"
java -Dorg.slf4j.simpleLogger.defaultLogLevel=error -cp "$OUT:$CP" PathMarksBench "$@"
