#!/usr/bin/env bash
# mutants.sh runs PIT on two modules and prints the counts.
# Usage: tools/mutants.sh [path-to-terraform-accumulator] [--only-assist]
# The default accumulator path is ../terraform-accumulator next to this repo.
# PIT runs in <accumulator>/accumulator and in tools/assist-test.
# This is a manual run. It is not a scheduled job and it is not a required check.
set -u

HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/.." && pwd)
ONLY=0
ACC=""

for arg in "$@"; do
  case "$arg" in
    --only-assist) ONLY=1 ;;
    --)
      ;;
    -*)
      echo "unknown argument: $arg"
      echo "Next action: run tools/mutants.sh [path-to-terraform-accumulator] [--only-assist]."
      exit 2
      ;;
    *)
      if [ -n "$ACC" ]; then
        echo "too many paths: $arg"
        echo "Next action: pass one accumulator path, or pass --only-assist."
        exit 2
      fi
      ACC=$arg
      ;;
  esac
done

ACC=${ACC:-$ROOT/../terraform-accumulator}

MVN=${MVN:-mvn}
if ! command -v "$MVN" >/dev/null 2>&1; then
  if [ -x /home/user/tools/maven/bin/mvn ]; then
    MVN=/home/user/tools/maven/bin/mvn
  else
    echo "mvn not found"
    echo "Next action: install Maven and put it on PATH, then run tools/mutants.sh again."
    exit 2
  fi
fi

GEN=0
KILLED=0
NON=0

count_csv() {
  awk -F',' '
    {
      st = $6
      gsub(/\r/, "", st)
      if (st == "KILLED" || st == "SURVIVED" || st == "NO_COVERAGE" || st == "TIMED_OUT" || st == "NON_VIABLE" || st == "MEMORY_ERROR" || st == "NOT_STARTED" || st == "STARTED" || st == "RUN_ERROR") {
        c[st]++
        n++
      }
    }
    END {
      printf "%d %d %d %d %d %d\n", n+0, c["KILLED"]+0, c["SURVIVED"]+0, c["NO_COVERAGE"]+0, c["TIMED_OUT"]+0, c["NON_VIABLE"]+0
    }
  ' "$1"
}

show_module() {
  local name=$1 csv=$2
  local gen killed survived nocov timed non
  read -r gen killed survived nocov timed non <<EOF
$(count_csv "$csv")
EOF
  echo "$name"
  echo "generated: $gen"
  echo "killed: $killed"
  echo "survived: $survived"
  echo "no coverage: $nocov"
  echo "timed out: $timed"
  GEN=$((GEN + gen))
  KILLED=$((KILLED + killed))
  NON=$((NON + non))
}

run_one() {
  local name=$1 dir=$2
  echo "=== $name ==="
  if [ ! -d "$dir" ]; then
    echo "folder not found: $dir"
    echo "Next action: pass the path of terraform-accumulator as the first argument."
    exit 1
  fi
  if [ ! -f "$dir/pom.xml" ]; then
    echo "no pom.xml in $dir"
    echo "Next action: point the script at the repo that contains accumulator/pom.xml."
    exit 1
  fi
  if ! ( cd "$dir" && "$MVN" -B test-compile org.pitest:pitest-maven:mutationCoverage ); then
    echo "PIT failed for $name"
    echo "Next action: read the Maven log above, fix the $name build, then run tools/mutants.sh again."
    exit 1
  fi
  local csv=$dir/target/pit-reports/mutations.csv
  if [ ! -f "$csv" ]; then
    echo "no mutations.csv for $name"
    echo "Next action: confirm pitest-maven writes target/pit-reports/mutations.csv with timestampedReports false."
    exit 1
  fi
  show_module "$name" "$csv"
  echo
}

if [ "$ONLY" -eq 0 ]; then
  run_one "accumulator" "$ACC/accumulator"
else
  echo "accumulator: skipped"
  echo
fi

run_one "assist-test" "$ROOT/tools/assist-test"

DEN=$((GEN - NON))
if [ "$DEN" -le 0 ]; then
  echo "ratio: 0/0"
  echo "Next action: check that PIT generated viable mutants for the modules that ran."
  exit 1
fi
echo "ratio: $KILLED/$DEN ($(awk -v k="$KILLED" -v d="$DEN" 'BEGIN{printf "%.4f", k/d}'))"
exit 0
