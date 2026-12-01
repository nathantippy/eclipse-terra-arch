#!/usr/bin/env bash
# score.sh — combine the ten V2V cell scores into one overall, one tier, the
# caps, and the weakest cell. It does the fixed math only. The judge scores
# each cell from the V2V 2.3 skill (rubric v2v-judge/5, existence floor, declarative coverage).
#
# Usage: score.sh Tracey=<n> Spec=<n> Security=<n> SubsystemsDesign=<n>
#          Properties=<n> SystemsDesign=<n> Coverage=<n> Mutants=<n>
#          DeliveryPipeline=<n> Fuzz=<n> [cap-id ...] [cap-id:Cell ...]
# Exit codes: 0 scored, 2 bad input.
#
# A score has one decimal place, 0.0 to 10.0. A cap id comes from the cap
# table in the skill, section 7. The caps language_gate and cell.skipped_test
# need the cell name after a colon. The math uses whole tenths, not floats.
# Runs on bash 3.2 (macOS), WSL, and Linux. No Python, no jq.
set -u

# --- Constants. The skill, sections 6 and 7, holds the same values. ---
NAMES=(Tracey Spec Security SubsystemsDesign Properties SystemsDesign Coverage Mutants DeliveryPipeline Fuzz)
WEIGHTS=(14 13 12 11 10 9 9 8 7 7)
HUMAN=" Spec Security SystemsDesign DeliveryPipeline "
TIER_NAMES=(S A B C)
TIER_FLOORS=(96 90 80 70)
BELOW="D/F"
DEAD=40      # a cell at 4.0 or less is dead
LOW=70       # a cell below 7.0 is low
S_MIN=80     # S needs every cell at 8.0 or more
GAP=25       # a cell 2.5 or more below the overall is unbalanced
# id|applies to|value in tenths, or - for no value|effect
CAPS="overall.zero_cell|Overall|0|Overall 0.0
overall.dead_cell|Overall|59|Overall at most 5.9
overall.low_cell|Overall|79|Overall at most 7.9
systems.unjustified_heavy|Overall|89|Overall at most 8.9
tier.unbalanced|Tier|-|No S
tier.stale_commit|Tier|-|No S
report.unsigned_declaration|Report|-|Report invalid, no tier
report.tool_declaration|Report|-|Report invalid, no tier
cell.skipped_test|Any|0|That cell 0.0
language_gate|Spec Tracey SubsystemsDesign DeliveryPipeline|79|That cell at most 7.9
tracey.text_verify|Tracey|94|Tracey at most 9.4
tracey.not_required_check|Tracey|94|Tracey at most 9.4
tracey.language_owner|Tracey|79|Tracey at most 7.9
tracey.duplicate_id|Tracey|50|Tracey at most 5.0
spec.no_version_bump|Spec|79|Spec at most 7.9
security.open_finding|Security|59|Security at most 5.9
security.expired_finding|Security|59|Security at most 5.9
security.automated_red_team|Security|79|Security at most 7.9
security.no_scan|Security|79|Security at most 7.9
security.no_isolation_test|Security|69|Security at most 6.9
subsystems.hard_file|SubsystemsDesign|79|SubsystemsDesign at most 7.9
subsystems.module_comment_partial|SubsystemsDesign|79|SubsystemsDesign at most 7.9
subsystems.module_comment_none|SubsystemsDesign|60|SubsystemsDesign at most 6.0
subsystems.majority_file|SubsystemsDesign|40|SubsystemsDesign at most 4.0
mutants.one_module|Mutants|60|Mutants at most 6.0
mutants.manual_run|Mutants|95|Mutants at most 9.5
mutants.partial_run|Mutants|94|Mutants at most 9.4
properties.fixed_input|Properties|79|Properties at most 7.9
properties.no_invalid_generator|Properties|79|Properties at most 7.9"

die() { echo "score.sh: $*" >&2; exit 2; }
fmt() { printf '%d.%d' $(($1 / 10)) $(($1 % 10)); }
idx() { local i; for ((i = 0; i < ${#NAMES[@]}; i++)); do [ "${NAMES[i]}" = "$1" ] && { echo "$i"; return 0; }; done; return 1; }
case "${1:-}" in -h|--help) awk 'NR==1{next} /^#/{sub(/^# ?/,""); print; next} {exit}' "$0"; exit 0 ;; "") die "no input; see --help" ;; esac

SC=(); for ((i = 0; i < ${#NAMES[@]}; i++)); do SC[i]=-1; done
CAP_IDS=""; NOTES=""; INVALID=""; OVERALL_CAPS=""
RE='^(10|[0-9])(\.([0-9]))?$'
add_note() { NOTES="${NOTES:+$NOTES; }$1"; }

# Pass 1: read the cell scores. Pass 2 reads the caps.
for a in "$@"; do
  case "$a" in
    *=*) n="${a%%=*}"; v="${a#*=}"
      i="$(idx "$n")" || die "unknown cell: $n"
      [ "${SC[i]}" = -1 ] || die "cell given twice: $n"
      [[ "$v" =~ $RE ]] || die "bad score for $n: $v (use one decimal, 0.0 to 10.0)"
      t=$((BASH_REMATCH[1] * 10 + ${BASH_REMATCH[3]:-0}))
      [ "$t" -le 100 ] || die "score above 10.0 for $n: $v"
      SC[i]=$t ;;
    *) CAP_IDS="$CAP_IDS $a" ;;
  esac
done
for ((i = 0; i < ${#NAMES[@]}; i++)); do [ "${SC[i]}" != -1 ] || die "missing cell: ${NAMES[i]}"; done

for c in $CAP_IDS; do
  id="${c%%:*}"; cell=""; [ "$id" = "$c" ] || cell="${c#*:}"
  row="$(printf '%s\n' "$CAPS" | awk -F'|' -v k="$id" '$1 == k')"
  [ -n "$row" ] || die "unknown cap: $id"
  applies="$(echo "$row" | cut -d'|' -f2)"; val="$(echo "$row" | cut -d'|' -f3)"; fx="$(echo "$row" | cut -d'|' -f4)"
  case "$id" in overall.zero_cell|overall.dead_cell|overall.low_cell|tier.unbalanced) die "cap $id is set by the scorer, not by input" ;; esac
  case "$applies" in
    Overall) owner=-2; [ "$id" = systems.unjustified_heavy ] && owner="$(idx SystemsDesign)"
      OVERALL_CAPS="$OVERALL_CAPS $val:$owner" ;;
    Tier) ;;
    Report) INVALID="$id" ;;
    *) if [ -z "$cell" ]; then
         case "$applies" in *" "*|Any) die "cap $id needs a cell: $id:<Cell>" ;; esac
         cell="$applies"
       fi
       i="$(idx "$cell")" || die "unknown cell in cap $c"
       case " $applies " in *" $cell "*|" Any ") ;; *) die "cap $id does not apply to $cell" ;; esac
       [ "${SC[i]}" -gt "$val" ] && SC[i]=$val ;;
  esac
  add_note "$id ($fx)"
done

# Overall in tenths: sum(score x weight) / 100, round half up, then the caps.
# With k >= 0, cell k counts as 10.0 and the overall caps that it owns go away.
overall_at() {
  local k=$1 i s sum=0 zero=0 dead=0 low=0 v c
  for ((i = 0; i < ${#NAMES[@]}; i++)); do
    s=${SC[i]}; [ "$i" -eq "$k" ] && s=100
    sum=$((sum + s * WEIGHTS[i]))
    [ "$s" -eq 0 ] && zero=1
    [ "$s" -le "$DEAD" ] && dead=1
    [ "$s" -lt "$LOW" ] && low=1
  done
  v=$(((sum + 50) / 100))
  if [ "$zero" = 1 ]; then v=0
  elif [ "$dead" = 1 ]; then [ "$v" -gt 59 ] && v=59
  elif [ "$low" = 1 ]; then [ "$v" -gt 79 ] && v=79
  fi
  for c in $OVERALL_CAPS; do
    [ "${c#*:}" = "$k" ] && continue
    [ "$v" -gt "${c%%:*}" ] && v=${c%%:*}
  done
  echo "$v"
}

value="$(overall_at -1)"; below_s=0; zero=0; dead=0; low=0
for ((i = 0; i < ${#NAMES[@]}; i++)); do
  [ "${SC[i]}" -eq 0 ] && zero=1
  [ "${SC[i]}" -le "$DEAD" ] && dead=1
  [ "${SC[i]}" -lt "$LOW" ] && low=1
  [ "${SC[i]}" -lt "$S_MIN" ] && below_s=1
done
if [ "$zero" = 1 ]; then add_note "overall.zero_cell (Overall 0.0)"
elif [ "$dead" = 1 ]; then add_note "overall.dead_cell (Overall at most 5.9)"
elif [ "$low" = 1 ]; then add_note "overall.low_cell (Overall at most 7.9)"
fi

tier="$BELOW"
for ((i = 0; i < ${#TIER_NAMES[@]}; i++)); do [ "$value" -ge "${TIER_FLOORS[i]}" ] && { tier="${TIER_NAMES[i]}"; break; }; done
unbalanced=""
for ((i = 0; i < ${#NAMES[@]}; i++)); do [ $((value - SC[i])) -ge "$GAP" ] && unbalanced="$unbalanced ${NAMES[i]}"; done
[ -n "$unbalanced" ] && add_note "tier.unbalanced (No S):$unbalanced"
if [ "$tier" = S ]; then
  if [ "$below_s" = 1 ] || [ -n "$unbalanced" ] || [ -n "$NOTES" ]; then tier=A; add_note "S refused: S needs every cell at 8.0 or more, no cap, and no unbalanced cell"; fi
fi
[ -n "$INVALID" ] && tier="none (report invalid)"

# Weakest cell: the cell whose raise to 10.0 lifts the overall most. A cap
# that does not bind lifts nothing, so it does not win. A tie goes to the
# larger loss (10 - score) x weight, then to the lower weight, then to the name.
best=-1; bg=-1; bl=-1
for ((i = 0; i < ${#NAMES[@]}; i++)); do
  [ "${SC[i]}" -lt 100 ] || continue
  g=$(( $(overall_at "$i") - value )); l=$(((100 - SC[i]) * WEIGHTS[i]))
  if [ "$best" -lt 0 ] || [ "$g" -gt "$bg" ] || { [ "$g" -eq "$bg" ] && { [ "$l" -gt "$bl" ] || { [ "$l" -eq "$bl" ] && { [ "${WEIGHTS[i]}" -lt "${WEIGHTS[best]}" ] || { [ "${WEIGHTS[i]}" -eq "${WEIGHTS[best]}" ] && [[ "${NAMES[i]}" < "${NAMES[best]}" ]]; }; }; }; }; }; then
    best=$i; bg=$g; bl=$l
  fi
done

echo "Overall: $(fmt "$value")"
echo "Tier: $tier"
echo "Caps: ${NOTES:-none}"
if [ "$best" -lt 0 ]; then echo "Weakest: none (every cell is 10.0)"; echo "Action: none"; exit 0; fi
weak="${NAMES[best]}"
if [ "$bg" -gt 0 ]; then why="a raise lifts the overall by up to $(fmt "$bg")"
else why="largest loss $(fmt "$bl"); no single raise lifts the overall"; fi
echo "Weakest: $weak ($why)"
case "$HUMAN" in *" $weak "*) echo "Action: ask human" ;; *) echo "Action: work" ;; esac
