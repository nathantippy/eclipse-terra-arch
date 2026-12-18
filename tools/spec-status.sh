#!/usr/bin/env bash
# spec-status.sh: print the owner and test status of each rule in docs/spec/*.md.
# It also checks the eight public entry points in docs/spec/entry-points.md.
# Usage: tools/spec-status.sh [--self-check] [accumulator-repo]
# Default accumulator repo: ../terraform-accumulator
# Each rule line: <id> <status> impl=<files> verify=<files>. Status: ok, no-owner, no-test.
# Exit 0: each rule has an owner and a test, and the eight entry points match.
# Exit 1: a rule has a gap, or an entry id or a rule name is missing.
# Exit 2: the spec does not load (no rule, or a duplicate rule id).
set -u
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SELF=0
if [ "${1:-}" = "--self-check" ]; then
  SELF=1
  shift
fi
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
# audit_entry_points <markdown> <plugin.xml> <spec-dir> <expected-count>
# A counted line has: The entry id is `ID` and the rule is `RULE`.
# Prints entry_points=N named_by_rule=M. Returns 1 when a gap exists.
audit_entry_points() {
  local md=$1 xml=$2 specdir=$3 expect=$4
  local found_id=0 found_rule=0 parsed=0 gap=0
  local id rule pair
  while IFS= read -r pair; do
    [ -n "$pair" ] || continue
    parsed=$((parsed+1))
    id=${pair%% *}
    rule=${pair#* }
    if grep -qF "$id" "$xml"; then
      found_id=$((found_id+1))
    else
      echo "missing entry id: $id"
      gap=1
    fi
    if grep -qFx "r[$rule]" "$specdir"/*.md; then
      found_rule=$((found_rule+1))
    else
      echo "missing rule: $rule"
      gap=1
    fi
  done < <(sed -n 's/.*The entry id is `\([^`]*\)` and the rule is `\([^`]*\)`.*/\1 \2/p' "$md")
  if [ "$parsed" -ne "$expect" ]; then
    echo "entry count: $parsed expected: $expect"
    gap=1
  fi
  echo "entry_points=$found_id named_by_rule=$found_rule"
  return "$gap"
}
run_entry_self_check() {
  local dir="$ROOT/target/spec-status-self-check"
  local out rc fail=0
  rm -rf "$dir"
  mkdir -p "$dir"
  printf '%s\n' 'One good pair. The entry id is `net.terraarch.TerraArchEditor` and the rule is `editor.file-types`.' > "$dir/good.md"
  printf '%s\n' 'Bad id. The entry id is `no.such.entry.id` and the rule is `editor.file-types`.' > "$dir/bad-id.md"
  printf '%s\n' 'Bad rule. The entry id is `net.terraarch.TerraArchEditor` and the rule is `no.such.rule`.' > "$dir/bad-rule.md"
  out=$(audit_entry_points "$dir/good.md" "$ROOT/terra-arch/plugin.xml" "$ROOT/docs/spec" 1)
  rc=$?
  echo "self-check good rc=$rc $out"
  if [ "$rc" -ne 0 ] || [ "$out" != "entry_points=1 named_by_rule=1" ]; then fail=1; fi
  out=$(audit_entry_points "$dir/bad-id.md" "$ROOT/terra-arch/plugin.xml" "$ROOT/docs/spec" 1)
  rc=$?
  echo "self-check bad-id rc=$rc $out"
  case "$out" in
    *"missing entry id: no.such.entry.id"*entry_points=0\ named_by_rule=1*) ;;
    *) fail=1 ;;
  esac
  if [ "$rc" -eq 0 ]; then fail=1; fi
  out=$(audit_entry_points "$dir/bad-rule.md" "$ROOT/terra-arch/plugin.xml" "$ROOT/docs/spec" 1)
  rc=$?
  echo "self-check bad-rule rc=$rc $out"
  case "$out" in
    *"missing rule: no.such.rule"*entry_points=1\ named_by_rule=0*) ;;
    *) fail=1 ;;
  esac
  if [ "$rc" -eq 0 ]; then fail=1; fi
  rm -rf "$dir"
  if [ "$fail" -ne 0 ]; then
    echo "self_check=fail"
    return 1
  fi
  echo "self_check=ok"
  return 0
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
entry_gap=0
audit_entry_points "$ROOT/docs/spec/entry-points.md" "$ROOT/terra-arch/plugin.xml" "$ROOT/docs/spec" 8 || entry_gap=1
self_fail=0
if [ "$SELF" = 1 ]; then
  run_entry_self_check || self_fail=1
fi
if [ "$gap" = 1 ]; then echo "Next action: add an owner or a behavior test for each rule that is not ok."; fi
if [ "$entry_gap" = 1 ]; then echo "Next action: fix docs/spec/entry-points.md so each entry id is in plugin.xml and each rule is in docs/spec."; fi
if [ "$gap" = 1 ] || [ "$entry_gap" = 1 ] || [ "$self_fail" = 1 ]; then exit 1; fi
exit 0
