#!/bin/bash
# usage: drive-outline.sh TAG N   (Eclipse for TAG already started by start-ui.sh on display :N, fresh workspace)
L=/home/nate/tmp/ta-outline; TAG=$1; N=$2; O=$L/run-$TAG; . $L/ui-lib.sh
for i in $(seq 1 40); do M=$(mainwin); [ -n "$M" ] && break; sleep 3; done
sleep 25; xdotool windowsize $M 1580 980; xdotool windowmove $M 0 0; sleep 6
xdotool mousemove 944 81 click 1; sleep 3          # close Sponsor tab if present
xdotool mousemove 17 12 click 1; sleep 2; xdotool mousemove 62 67 click 1; sleep 4   # File > Open File
xdotool type --delay 40 "$L/proj/outlineproj/deep.tf"; sleep 2; xdotool key Return; sleep 10
shot 01-opened
xdotool mousemove 1325 471 click 1; sleep 4; shot 02-click-var-target     # outline row var . target
xdotool mousemove 1501 112 click 1; sleep 4; shot 03-expand-all           # outline expand-all button
xdotool mousemove 1331 81 click --repeat 2 --delay 120 1; sleep 4; shot 04-outline-maximized
