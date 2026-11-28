#!/bin/bash
# usage: perf-large.sh TAG N   Opens the 400 KB large.tf, selects the last outline row (var . env, which 2000 resources use)
# and times how long the outline needs to settle, 3 times with other rows between. Same script for BEFORE and AFTER jars.
L=/home/nate/tmp/ta-outline; TAG=$1; N=$2; O=$L/run-$TAG; . $L/ui-lib.sh
for i in $(seq 1 40); do M=$(mainwin); [ -n "$M" ] && break; sleep 3; done
sleep 25; xdotool windowsize $M 1580 980; xdotool windowmove $M 0 0; sleep 6
xdotool mousemove 944 81 click 1; sleep 3
xdotool mousemove 17 12 click 1; sleep 2; xdotool mousemove 62 67 click 1; sleep 4
xdotool type --delay 40 "$L/proj/largeproj/large.tf"; sleep 2; xdotool key Return; sleep 20
shot 01-large-opened
hash(){ import -window root -display :$N -crop 300x650+1285+90 png:- 2>/dev/null | md5sum | cut -c1-8; }
settle(){ # waits until the outline picture is unchanged for 5 reads (about 0.5 s), prints ms from start
  local t0=$(date +%s%N) last="" same=0 ; while [ $same -lt 5 ]; do h=$(hash); if [ "$h" = "$last" ]; then same=$((same+1)); else same=0; last=$h; fi; done
  echo $(( ($(date +%s%N)-t0)/1000000 )); }
xdotool mousemove 1330 112 click 1; sleep 3          # first outline row
for r in 1 2 3; do
  xdotool key End; t=$(settle); log "round $r: select last row -> settled after ${t} ms (includes 5 x ~hash reads)"
  xdotool key Home; t=$(settle); log "round $r: select first row -> settled after ${t} ms"
done
xdotool key End; sleep 3; shot 02-large-last-row
# base cost of the settle loop itself (nothing changing)
t=$(settle); log "idle settle baseline: ${t} ms"
xdotool key Up; sleep 2; xdotool key Home; sleep 2; xdotool key Right; sleep 3; shot 03-large-first-expanded
