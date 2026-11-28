#!/bin/bash
# usage: stop-ui.sh TAG  kills only the Eclipse (by its -data path) and Xvfb that start-ui.sh made
L=/home/nate/tmp/ta-outline; TAG=$1; WS=$L/run-$TAG/ws
pkill -f "data $WS" ; sleep 4; pkill -9 -f "data $WS"
. $L/run-$TAG.pids 2>/dev/null; kill $xvfb 2>/dev/null; sleep 1; kill -9 $xvfb 2>/dev/null
echo "left: eclipse=$(pgrep -f "data $WS" | wc -l) xvfb=$(pgrep -f "Xvfb :" | wc -l)"
