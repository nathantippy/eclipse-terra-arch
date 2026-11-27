#!/bin/bash
# Product: File > Open File on a file outside the workspace, then type an open string.
# usage: ext-r2.sh TAG LAUNCHER DISPLAYNUM
set -u
R=/home/nate/tmp/ta-v2v-review/round2; TAG=$1; L=$2; N=$3
unset WAYLAND_DISPLAY; export GDK_BACKEND=x11; export DISPLAY=:$N
export PATH=/usr/lib/jvm/java-21-openjdk-amd64/bin:$PATH
O=$R/ui/$TAG; mkdir -p $O/external; WS=$O/ws-$(date +%H%M%S); mkdir -p $WS
cat > $O/external/external.tf <<'TF'
variable "name" {
  type = string
}

resource "aws_s3_bucket" "b" {
  bucket = var.name
}
TF
log(){ echo "$(date +%T) $TAG $*" | tee -a $O/steps.log; }
shot(){ import -window root -display :$N $O/$1.png 2>/dev/null; log "shot $1 active=[$(xdotool getactivewindow getwindowname 2>/dev/null)] windows=[$(xdotool search --onlyvisible --name . 2>/dev/null | while read w; do xdotool getwindowname $w; done | tr '\n' '|')]"; }
Xvfb :$N -screen 0 1600x1000x24 -nolisten tcp > $O/xvfb.log 2>&1 & XP=$!
sleep 2
"$L" -data $WS -nosplash -pluginCustomization $R/ui/plugin_customization.ini > $O/eclipse-stdout.log 2>&1 & EP=$!
M=""; for i in $(seq 1 60); do M=$(xdotool search --onlyvisible --name ' - ' 2>/dev/null | head -1); [ -n "$M" ] && break; sleep 3; done
log "main window=$M name=[$(xdotool getwindowname $M 2>/dev/null)]"
sleep 20; xdotool windowsize $M 1580 980; xdotool windowmove $M 0 0; sleep 2; xdotool windowfocus --sync $M; sleep 1
shot 01-start
# File menu > Open File... (keyboard: alt+f opens File; then use Quick Access as a fallback)
xdotool key --clearmodifiers ctrl+3; sleep 3; xdotool type --delay 70 'Open File...'; sleep 4; shot 02-qa; xdotool key Return; sleep 6
D=""; for i in $(seq 1 10); do D=$(xdotool search --onlyvisible --name '^Open File' 2>/dev/null | head -1); [ -n "$D" ] && break; sleep 1; done
log "dialog=$D name=[$(xdotool getwindowname $D 2>/dev/null)]"
[ -n "$D" ] && xdotool windowfocus --sync $D 2>/dev/null; sleep 1; shot 03-dialog
xdotool key --clearmodifiers ctrl+l; sleep 1; xdotool type --delay 40 "$O/external/external.tf"; sleep 2; shot 04-path-typed
[ -n "$D" ] && xdotool windowfocus --sync $D 2>/dev/null; xdotool key --clearmodifiers Return; sleep 8; shot 05-opened
xdotool windowfocus --sync $M 2>/dev/null; sleep 1
xdotool key --clearmodifiers ctrl+Home; sleep 1; xdotool type --delay 60 $'locals {\n  v2v = "unclosed\n'; sleep 6; shot 06-typed-open-string
cp $WS/.metadata/.log $O/workspace.log 2>/dev/null
kill $EP; sleep 5; pkill -f "data $WS"; sleep 2; pkill -9 -f "data $WS"; kill -9 $EP 2>/dev/null; kill $XP; sleep 1; kill -9 $XP 2>/dev/null
log "DONE; remaining: $(pgrep -f "data $WS" | wc -l) eclipse, $(pgrep -f "Xvfb :$N" | wc -l) xvfb"
