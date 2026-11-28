#!/bin/bash
# usage: drive-editor2.sh TAG N   Imports the project (so the editor input is a workspace file, which the caret listener needs),
# then: caret in the editor drives the outline (reactive job), and an edit (re-parse) keeps the marks.
L=/home/nate/tmp/ta-outline; TAG=$1; N=$2; O=$L/run-$TAG; . $L/ui-lib.sh
for i in $(seq 1 40); do M=$(mainwin); [ -n "$M" ] && break; sleep 3; done
sleep 25; xdotool windowsize $M 1580 980; xdotool windowmove $M 0 0; sleep 6
xdotool mousemove 944 81 click 1; sleep 3
xdotool mousemove 17 12 click 1; sleep 3; xdotool mousemove 76 450 click 1; sleep 6      # File > Import...
xdotool type --delay 50 "Existing Projects into"; sleep 3; xdotool key Tab Down; sleep 2; xdotool key Return; sleep 6
xdotool type --delay 30 "$L/proj/outlineproj"; sleep 2; xdotool key Tab; sleep 6; xdotool key --clearmodifiers alt+f; sleep 10
shot 00-imported
xdotool key --clearmodifiers ctrl+shift+r; sleep 4; xdotool type --delay 70 "deep.tf"; sleep 4; xdotool key Return; sleep 10
shot 01-opened
xdotool mousemove 1501 112 click 1; sleep 4                     # outline expand all
xdotool mousemove 575 462 click 1; sleep 5; shot 02-caret-on-var-target-line22
xdotool mousemove 520 395 click 1; sleep 5; shot 03-caret-on-level3-line12
xdotool mousemove 520 258 click 1; sleep 3; xdotool key ctrl+End; sleep 1; xdotool type --delay 60 $'\n# edit\n'; sleep 8; shot 04-after-edit-reparse
