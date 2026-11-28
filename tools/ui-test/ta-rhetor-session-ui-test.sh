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
mkdir -p $P/rhetor8-platform; ( cd $SRC && tar cf - --exclude=.git --exclude=.terraform/providers . ) | tar xf - -C $P/rhetor8-platform
for d in $(cd $SRC && find . -type d -name .terraform -not -path './.git/*'); do [ -d $SRC/$d/providers ] && ln -s $SRC/$d/providers $P/rhetor8-platform/$d/providers; done
cat > $P/.project <<'X'
<?xml version="1.0" encoding="UTF-8"?>
<projectDescription><name>rhetor8-platform</name><comment></comment><projects></projects><buildSpec></buildSpec><natures></natures></projectDescription>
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
# the editors Nathan had open, in the same folder layout (project folder above the repo folder)
sample(){ # sample the UI thread N times while typing runs; report frames of ours
  for i in 1 2 3 4 5 6; do sleep 1; jstack $JVMPID 2>/dev/null | awk '/^"main"/{f=1} f&&/^$/{exit} f' > $O/ms-$1-$i.txt; echo "$1-$i: $(grep -c 'net.terraarch\|com.javanut' $O/ms-$1-$i.txt) own frames, top: $(sed -n 3p $O/ms-$1-$i.txt | tr -s ' ')" >> $O/samples.log; done; }
for f in artifacts.tofu dns.tofu hosts.tofu outputs.tofu platform.tftest.hcl; do openres $f; done
openres main.tofu; openres main.tofu; shot opened-all; dump opened-all
sleep 15; dump settled
LONG='resource "aws_s3_bucket" "zz" { bucket = var.fqdn  tags = merge(local.tags, { a = "b" }) } output "o" { value = [for k, v in var.hosts : upper(k)] } '
for f in hosts.tofu dns.tofu platform.tftest.hcl; do
  openres $f; xdotool key ctrl+End; xdotool key Return
  ( xdotool type --delay 12 "$LONG" ) & TP=$!
  sample $f; wait $TP; xdotool key --clearmodifiers ctrl+space; sleep 2; shot typed-$f; dump typed-$f
  for i in 1 2 3 4 5 6 7 8 9 10 11 12; do xdotool key --clearmodifiers ctrl+z; done; sleep 1
done
t 'x = aws_iam_role.runtime.'; sleep 3; xdotool key --clearmodifiers ctrl+space; sleep 2; shot attrs-in-test; dump attrs-in-test
cp $WS/.metadata/.log $O/workspace.log 2>/dev/null
kill $EP 2>/dev/null; sleep 5; pkill -f "data $WS" 2>/dev/null; sleep 2; pkill -9 -f "data $WS" 2>/dev/null; kill -9 $EP 2>/dev/null
kill $XP 2>/dev/null; sleep 1; kill -9 $XP 2>/dev/null
log "DONE; remaining: $(pgrep -f "data $WS" | wc -l) eclipse, $(pgrep -f "Xvfb :$N" | wc -l) xvfb"
