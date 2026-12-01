#!/usr/bin/env bash
# spec-status.sh: print the owner and test status of each rule in docs/spec/*.md.
# Usage: tools/spec-status.sh [accumulator-repo]   (default: ../terraform-accumulator)
# Each rule line: <id> <status> impl=<files> verify=<files>. Status: ok, no-owner, no-test.
# Exit 0: each rule has an owner and a test. Exit 1: one or more rules have a gap.
# Exit 2: the spec does not load (no rule, or a duplicate rule id).
set -u
ROOT=$(cd "$(dirname "$0")/.." && pwd)
ACC=${1:-$ROOT/../terraform-accumulator}
[ -d "$ACC" ] || { echo "accumulator repo not found: $ACC"; echo "Next action: give the path of terraform-accumulator as the first argument."; exit 2; }
ids=$(grep -hoE '^r\[[a-z0-9_.+-]+\]' "$ROOT"/docs/spec/*.md | sed 's/^r\[//; s/\]$//')
[ -n "$ids" ] || { echo "no rule ids in docs/spec"; echo "Next action: add rules as r[id] lines."; exit 2; }
dups=$(printf '%s\n' "$ids" | sort | uniq -d)
[ -z "$dups" ] || { echo "duplicate rule ids: $dups"; echo "Next action: give each rule a unique id."; exit 2; }
scan() { # scan <kind> <id>: files with the tag, relative to their repo
  local r
  for r in "$ROOT" "$ACC"; do
    grep -rlF --exclude-dir=.git --exclude-dir=target --exclude-dir=spec --exclude-dir=v2v "r[$1 $2]" "$r" 2>/dev/null | sed "s#^$r/#$(basename "$r")/#"
  done | sort -u | paste -sd, -
}
total=0; impl=0; ver=0; both=0; gap=0
for id in $ids; do
  total=$((total+1))
  i=$(scan impl "$id"); v=$(scan verify "$id")
  st=ok
  [ -n "$i" ] && impl=$((impl+1)); [ -n "$v" ] && ver=$((ver+1))
  if [ -z "$i" ]; then st=no-owner; elif [ -z "$v" ]; then st=no-test; else both=$((both+1)); fi
  [ "$st" = ok ] || gap=1
  printf '%-26s %-8s impl=%s verify=%s\n' "$id" "$st" "${i:--}" "${v:--}"
done
echo "rules=$total implemented=$impl verified=$ver owner_and_test=$both ratio=$(awk -v a=$both -v b=$total 'BEGIN{printf "%.2f", a/b}')"
echo "plugin=$(git -C "$ROOT" rev-parse --short HEAD) accumulator=$(git -C "$ACC" rev-parse --short HEAD)"
if [ "$gap" = 1 ]; then echo "Next action: add an owner or a behavior test for each rule that is not ok."; exit 1; fi
exit 0
