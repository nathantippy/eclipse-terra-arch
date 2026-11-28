#!/bin/bash
# Hang/red-token UI test on a COPY of a real project (the copy is made by this script; the original is read only).
# usage: ta-rhetor-ui-test.sh TAG LAUNCHER DISPLAYNUM SOURCE_REPO
# Private Xvfb only. Takes a jstack of the Eclipse JVM after every phase and counts blocked UI-thread samples.
set -u
R=${R:-/home/nate/tmp/ta-complete}; TAG=$1; L=$2; N=$3; SRC=$4
unset WAYLAND_DISPLAY; export GDK_BACKEND=x11; export DISPLAY=:$N
export PATH=/usr/lib/jvm/java-21-openjdk-amd64/bin:$PATH
HERE=$(cd "$(dirname "$0")" && pwd)
O=$R/ui/$TAG; rm -rf $O; mkdir -p $O; WS=$O/ws; P=$O/proj; mkdir -p $WS $P
( cd $SRC && tar cf - --exclude=.git --exclude=.terraform/providers . ) | tar xf - -C $P
[ -f $P/modules/lambda-shell/main.tofu ] && mv $P/modules/lambda-shell/main.tofu $P/modules/lambda-shell/lambda.tofu
[ -f $P/modules/xacct-reader/main.tofu ] && mv $P/modules/xacct-reader/main.tofu $P/modules/xacct-reader/xacct.tofu
for d in $(cd $SRC && find . -type d -name .terraform -not -path './.git/*'); do [ -d $SRC/$d/providers ] && ln -s $SRC/$d/providers $P/$d/providers; done
cat > $P/.project <<'X'
<?xml version="1.0" encoding="UTF-8"?>
<projectDescription><name>rhproj</name><comment></comment><projects></projects><buildSpec></buildSpec><natures></natures></projectDescription>
X
log(){ echo "$(date +%T) $TAG $*" | tee -a $O/steps.log; }
shot(){ import -window root -display :$N $O/$1.png 2>/dev/null; log "shot $1 cpu=$(ps -o %cpu= -p $EP | tr -d ' ')"; }
mainwin(){ xdotool search --onlyvisible --name ' - ' 2>/dev/null | head -1; }
focusmain(){ xdotool windowfocus --sync $M 2>/dev/null; sleep 1; }
openres(){ focusmain; xdotool key --clearmodifiers ctrl+shift+r; sleep 3; xdotool type --delay 80 "$1"; sleep 4; xdotool key Return; sleep 6; }
t(){ xdotool type --delay 70 "$1"; }
JP=0
dump(){ JP=$((JP+1)); jstack $JVMPID > $O/jstack-$JP-$1.txt 2>&1; log "jstack $JP $1 main-top: $(grep -A4 "^\"main\"" $O/jstack-$JP-$1.txt | sed -n 3,4p | tr -s " " | tr "\n" "|")"; }
Xvfb :$N -screen 0 1600x1000x24 -nolisten tcp > $O/xvfb.log 2>&1 & XP=$!
sleep 2; log "xvfb pid=$XP display=:$N"
"$L" -data $WS -nosplash -pluginCustomization $HERE/plugin_customization.ini -vmargs -Dterraarch.assist.trace=$O/assist-trace.log > $O/eclipse-stdout.log 2>&1 & EP=$!
log "eclipse pid=$EP"
M=""; for i in $(seq 1 60); do M=$(mainwin); [ -n "$M" ] && break; sleep 3; done
JVMPID=$(pgrep -f "data $WS" | head -1); for q in $(pgrep -f "data $WS"); do ps -o comm= -p $q | grep -q java && JVMPID=$q; done
log "main window=$M jvm=$JVMPID"
sleep 25; xdotool windowsize $M 1580 980 2>/dev/null; xdotool windowmove $M 0 0 2>/dev/null; sleep 3
focusmain
xdotool key --clearmodifiers ctrl+3; sleep 3; xdotool type --delay 70 'Existing Projects into Workspace'; sleep 4; xdotool key Return; sleep 6
W=$(xdotool search --onlyvisible --name 'Import' 2>/dev/null | head -1); [ -n "$W" ] && xdotool windowfocus --sync $W 2>/dev/null; sleep 1
xdotool type --delay 40 "$P"; sleep 1; xdotool key Tab; sleep 5
xdotool key --clearmodifiers alt+f; sleep 15
shot 01-after-import; dump imported
gotoline(){ xdotool key --clearmodifiers ctrl+l; sleep 2; xdotool type "$1"; xdotool key Return; sleep 2; }
openres main.tofu; shot open-cf; dump open-cf
sleep 10; dump cf-idle
# edit inside the dynamic blocks and at provider lines, like a user would
gotoline 126; xdotool key End Return; t 'x = ordered_cache_behavior.'; sleep 4; shot e1; dump e1; xdotool key Escape; t 'val'; sleep 2; xdotool key ctrl+space; sleep 3; shot e1b; dump e1b; xdotool key Escape
gotoline 150; xdotool key End Return; t 'y = "${logging_config.'; sleep 4; shot e2; dump e2; xdotool key Escape; xdotool key End Return
gotoline 100; xdotool key End Return; t 'provider = aws.'; sleep 4; shot e3; dump e3; xdotool key Escape; xdotool key End Return
gotoline 13; xdotool key End Return; t 'configuration_aliases = [aws.'; sleep 4; shot e4; dump e4; xdotool key Escape
for i in 1 2 3 4 5 6 7 8; do t 'ab'; xdotool key BackSpace BackSpace; sleep 1; done; dump typing-burst
xdotool key ctrl+End; xdotool key Return; t 'resource "aws_s3_bucket" "q" {'; xdotool key Return; t 'bucket = '; xdotool key ctrl+space; sleep 3; shot e5; dump e5; xdotool key Escape
sleep 15; dump settle
shot end; cp $WS/.metadata/.log $O/workspace.log 2>/dev/null
kill $EP 2>/dev/null; sleep 5; pkill -f "data $WS" 2>/dev/null; sleep 2; pkill -9 -f "data $WS" 2>/dev/null; kill -9 $EP 2>/dev/null
kill $XP 2>/dev/null; sleep 1; kill -9 $XP 2>/dev/null
log "DONE; remaining: $(pgrep -f "data $WS" | wc -l) eclipse, $(pgrep -f "Xvfb :$N" | wc -l) xvfb"
