#!/usr/bin/env bash
# measure-budget.sh: repeatable parse and index budget measurement.
# Why: SystemsDesign Bm needs a measured memory number and a measured
# processor number, plus the command that measured them.
# This script is not product code. It does not download modules.
# --check FILE [rss_limit_kb] [index_ms_limit] reads an existing CSV or raw
# file and compares worst peak RSS and worst index apis wall ms to the limits.
set -euo pipefail

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
ACC=${ACC:-/home/user/git/terraform-accumulator}
OUT_DIR=${OUT_DIR:-$ROOT/docs/design/measurements}
RAW=${RAW:-$OUT_DIR/r13-budget-raw.txt}
WORKDIR=${WORKDIR:-/tmp/r13-design-bench}
RUNS=${RUNS:-5}
WARMUP=${WARMUP:-20}
TIMED=${TIMED:-50}
JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
M2=${M2:-$HOME/.m2/repository}
PARSER_JAR="$ROOT/terra-arch/lib/terraform-parser.jar"
SLF4J_API="$M2/org/slf4j/slf4j-api/1.7.36/slf4j-api-1.7.36.jar"
SLF4J_SIMPLE="$M2/org/slf4j/slf4j-simple/1.7.25/slf4j-simple-1.7.25.jar"
CP_BASE="$PARSER_JAR:$SLF4J_API:$SLF4J_SIMPLE"
RSS_LIMIT_KB=${RSS_LIMIT_KB:-262144}
INDEX_MS_LIMIT=${INDEX_MS_LIMIT:-50}

die() { echo "$1" >&2; exit 1; }

# check_limits FILE RSS_LIMIT_KB INDEX_MS_LIMIT
# Prints PASS or FAIL for each limit. Exits 1 if a limit is broken.
check_limits() {
  local file=$1
  local rss_limit=$2
  local index_limit=$3
  local kind rss_worst index_worst rss_ok index_ok
  [ -f "$file" ] || die "missing check file: $file"
  if head -n 1 "$file" | grep -q 'rss_max_kb'; then
    kind=csv
    rss_worst=$(awk -F, 'NR>1 && $9+0>m+0 {m=$9} END {if (m=="") exit 1; print m}' "$file") \
      || die "no rss_max_kb values in $file"
    index_worst=$(awk -F, 'NR>1 && $2=="index" && $3=="apis" && $6+0>m+0 {m=$6; n++} END {if (n==0) exit 1; print m}' "$file") \
      || die "no index apis wall values in $file"
  else
    kind=raw
    rss_worst=$(awk '/^time_max_rss_kb:/ {if ($2+0>m+0) m=$2; n++} END {if (n==0) exit 1; print m}' "$file") \
      || die "no time_max_rss_kb values in $file"
    index_worst=$(awk '
      /RESULT path=index / && /dir=[^ ]*\/apis / {
        if (match($0, /wall_ms_per_pass=[0-9.]+/)) {
          v=substr($0, RSTART+17, RLENGTH-17)
          if (v+0>m+0) m=v
          n++
        }
      }
      END {if (n==0) exit 1; print m}
    ' "$file") || die "no index apis wall values in $file"
  fi
  echo "check_file: $file"
  echo "check_kind: $kind"
  echo "worst_rss_kb: $rss_worst"
  echo "rss_limit_kb: $rss_limit"
  echo "worst_index_apis_wall_ms: $index_worst"
  echo "index_ms_limit: $index_limit"
  rss_ok=PASS
  index_ok=PASS
  awk -v w="$rss_worst" -v lim="$rss_limit" 'BEGIN {exit !(w+0 <= lim+0)}' || rss_ok=FAIL
  awk -v w="$index_worst" -v lim="$index_limit" 'BEGIN {exit !(w+0 <= lim+0)}' || index_ok=FAIL
  echo "limit rss: $rss_ok"
  echo "limit index_apis: $index_ok"
  if [ "$rss_ok" = FAIL ] || [ "$index_ok" = FAIL ]; then
    exit 1
  fi
}

if [ "${1:-}" = "--check" ]; then
  [ -n "${2:-}" ] || die "usage: $0 --check FILE [rss_limit_kb] [index_ms_limit]"
  check_limits "$2" "${3:-$RSS_LIMIT_KB}" "${4:-$INDEX_MS_LIMIT}"
  exit 0
fi

[ -f "$PARSER_JAR" ] || die "missing parser jar: $PARSER_JAR"
[ -f "$SLF4J_API" ] || die "missing $SLF4J_API"
[ -f "$SLF4J_SIMPLE" ] || die "missing $SLF4J_SIMPLE"
[ -x /usr/bin/time ] || die "missing /usr/bin/time"
command -v javac >/dev/null || die "missing javac"
command -v java >/dev/null || die "missing java"

mkdir -p "$OUT_DIR" "$WORKDIR/classes" "$WORKDIR/inputs" "$WORKDIR/runs"

SMALL_SRC="$ACC/accumulator/src/test/resources/corpus"
LARGE_SRC="$ACC/backend-terraform/apis"
[ -d "$SMALL_SRC" ] || die "missing small module: $SMALL_SRC"
[ -d "$LARGE_SRC" ] || die "missing large module: $LARGE_SRC"

SMALL="$WORKDIR/inputs/corpus"
LARGE="$WORKDIR/inputs/apis"
rm -rf "$SMALL" "$LARGE"
mkdir -p "$SMALL" "$LARGE"
# Copy only indexable .tf files. Do not write into the accumulator checkout.
find "$SMALL_SRC" -maxdepth 1 -name '*.tf' -exec cp -- {} "$SMALL/" \;
find "$LARGE_SRC" -maxdepth 1 -name '*.tf' -exec cp -- {} "$LARGE/" \;

# Also copy every backend-terraform .tf into one parse-only folder.
# This folder is a parse input, not a real Terraform module.
ALL="$WORKDIR/inputs/backend-all-tf"
rm -rf "$ALL"
mkdir -p "$ALL"
i=0
while IFS= read -r f; do
  i=$((i+1))
  cp -- "$f" "$ALL/$(printf '%02d' "$i")-$(basename "$f")"
done < <(find "$ACC/backend-terraform" -name '*.tf' | sort)

javac -d "$WORKDIR/classes" -cp "$CP_BASE" "$ROOT/tools/design-bench/DesignBench.java"

{
  echo "=== r13 budget raw ==="
  echo "date: $(date -Iseconds)"
  echo "plugin_root: $ROOT"
  echo "plugin_head: $(git -C "$ROOT" rev-parse HEAD)"
  echo "accumulator: $ACC"
  echo "accumulator_head: $(git -C "$ACC" rev-parse HEAD)"
  echo "hostname: $(hostname)"
  echo "uname: $(uname -a)"
  echo "nproc: $(nproc)"
  echo "cpu_model: $(grep -m1 'model name' /proc/cpuinfo | cut -d: -f2- | sed 's/^ //')"
  echo "jdk: $(java -version 2>&1 | tr '\n' ' ')"
  echo "parser_jar: $PARSER_JAR"
  echo "parser_jar_bytes: $(wc -c < "$PARSER_JAR")"
  echo "loadavg_start: $(cat /proc/loadavg)"
  echo "runs: $RUNS"
  echo "warmup_passes_inside_jvm: $WARMUP"
  echo "timed_passes_inside_jvm: $TIMED"
  echo "small_src: $SMALL_SRC"
  echo "small_copy: $SMALL"
  echo "small_tf_count: $(find "$SMALL" -name '*.tf' | wc -l)"
  echo "small_tf_bytes: $(find "$SMALL" -name '*.tf' -printf '%s\n' | awk '{s+=$1} END {print s+0}')"
  echo "large_src: $LARGE_SRC"
  echo "large_copy: $LARGE"
  echo "large_tf_count: $(find "$LARGE" -name '*.tf' | wc -l)"
  echo "large_tf_bytes: $(find "$LARGE" -name '*.tf' -printf '%s\n' | awk '{s+=$1} END {print s+0}')"
  echo "backend_all_tf_count: $(find "$ALL" -name '*.tf' | wc -l)"
  echo "backend_all_tf_bytes: $(find "$ALL" -name '*.tf' -printf '%s\n' | awk '{s+=$1} END {print s+0}')"
  echo "note: backend-all-tf is a parse-only copy of 10 files from 4 folders. It is not one Terraform module."
  echo "note: heap numbers include the JVM heap used after class load. They are not heap minus baseline."
  echo "note: RSS from /usr/bin/time -v includes the whole JVM process."
  echo "note: cpu_ms_per_pass is current-thread CPU time from ThreadMXBean, divided by timed passes."
  echo "note: wall_ms_per_pass is nanoTime wall time divided by timed passes."
  echo "note: one parse pass means tokenizeDocument on every .tf file after one setup index."
  echo "note: one index pass means StructureDataModuleManager.indexModuleFolder with forceReIndex true."
  echo "note: corpus includes invalid .tf files. Those files print parse errors on stderr."
  echo
} > "$RAW"

run_one() {
  local path=$1
  local input_name=$2
  local dir=$3
  local run=$4
  local tag="${path}-${input_name}-run${run}"
  local time_file="$WORKDIR/runs/${tag}.time"
  local gc_file="$WORKDIR/runs/${tag}.gc"
  local out_file="$WORKDIR/runs/${tag}.out"
  echo "RUN tag=$tag loadavg=$(cat /proc/loadavg)" >> "$RAW"
  /usr/bin/time -v -o "$time_file" \
    java -Xms64m -Xmx512m \
      -Xlog:gc:file="$gc_file" \
      -Dorg.slf4j.simpleLogger.defaultLogLevel=error \
      -cp "$WORKDIR/classes:$CP_BASE" \
      DesignBench "$path" "$dir" "$WARMUP" "$TIMED" \
      > "$out_file" 2> "$WORKDIR/runs/${tag}.err"
  echo "java_stderr_bytes: $(wc -c < "$WORKDIR/runs/${tag}.err")" >> "$RAW"
  echo "java_stdout: $(cat "$out_file")" >> "$RAW"
  echo "time_max_rss_kb: $(awk '/Maximum resident set size/ {print $NF}' "$time_file")" >> "$RAW"
  echo "time_elapsed: $(awk -F': ' '/Elapsed \(wall clock\)/ {print $NF}' "$time_file")" >> "$RAW"
  echo "time_user_sec: $(awk -F': ' '/User time/ {print $NF}' "$time_file")" >> "$RAW"
  echo "time_sys_sec: $(awk -F': ' '/System time/ {print $NF}' "$time_file")" >> "$RAW"
  echo "time_percent_cpu: $(awk -F': ' '/Percent of CPU/ {print $NF}' "$time_file")" >> "$RAW"
  echo "gc_log: $gc_file" >> "$RAW"
  echo >> "$RAW"
}

for run in $(seq 1 "$RUNS"); do
  run_one parse corpus "$SMALL" "$run"
  run_one parse apis "$LARGE" "$run"
  run_one parse backend-all-tf "$ALL" "$run"
  run_one index corpus "$SMALL" "$run"
  run_one index apis "$LARGE" "$run"
done

{
  echo "loadavg_end: $(cat /proc/loadavg)"
  echo "=== end raw ==="
} >> "$RAW"

echo "wrote $RAW"
check_limits "$RAW" "$RSS_LIMIT_KB" "$INDEX_MS_LIMIT"
