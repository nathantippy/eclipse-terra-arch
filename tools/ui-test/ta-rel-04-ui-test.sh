#!/bin/bash
# TA-REL-04 editor UI test (round 2). One launch per Eclipse version.
# usage: ui-r2.sh TAG LAUNCHER DISPLAYNUM
# Presets: fresh workspace (no "older version" prompt), -Dorg.eclipse.oomph.setup.donate=false
# in eclipse.ini of the test install (no Sponsor view), plugin_customization.ini (no intro/tips).
set -u
R=/home/nate/tmp/ta-v2v-review/round2; TAG=$1; L=$2; N=$3
unset WAYLAND_DISPLAY; export GDK_BACKEND=x11; export DISPLAY=:$N
export PATH=/usr/lib/jvm/java-21-openjdk-amd64/bin:$PATH
O=$R/ui/$TAG; mkdir -p $O; WS=$O/ws-$(date +%H%M%S); P=$O/v2vproj; mkdir -p $WS $P
cat > $P/.project <<'X'
<?xml version="1.0" encoding="UTF-8"?>
<projectDescription><name>v2vproj</name><comment></comment><projects></projects><buildSpec></buildSpec><natures></natures></projectDescription>
X
cat > $P/main.tf <<'TF'
variable "name" {
  type = string
}

locals {
  tags = { Name = var.name }
  n    = assumenotnull(var.name)
}

resource "aws_s3_bucket" "b" {
  bucket = var.name
  tags   = local.tags
}

output "bucket" {
  value = aws_s3_bucket.b.id
}
TF
cat > $P/extra.tofu <<'TF'
import {
  to = aws_s3_bucket.b
  id = "my-bucket"
}
TF
cat > $P/terragrunt.hcl <<'TF'
include "root" {
  path = find_in_parent_folders()
}
TF
cat > $P/app.tftest.hcl <<'TF'
run "check" {
  command = plan
  assert {
    condition     = output.bucket != ""
    error_message = "empty"
  }
}
TF
mkdir -p $P/broken; cat > $P/broken/broken.tf <<'TF'
locals {
  a = 1
}
}
TF
log(){ echo "$(date +%T) $TAG $*" | tee -a $O/steps.log; }
shot(){ import -window root -display :$N $O/$1.png 2>/dev/null; log "shot $1 active=[$(xdotool getactivewindow getwindowname 2>/dev/null)]"; }
mainwin(){ xdotool search --onlyvisible --name ' - ' 2>/dev/null | head -1; }
focusmain(){ xdotool windowfocus --sync $M 2>/dev/null; sleep 1; }
openres(){ focusmain; xdotool key --clearmodifiers ctrl+shift+r; sleep 3; xdotool type --delay 80 "$1"; sleep 4; xdotool key Return; sleep 8; }
Xvfb :$N -screen 0 1600x1000x24 -nolisten tcp > $O/xvfb.log 2>&1 & XP=$!
sleep 2; log "xvfb pid=$XP display=:$N"
"$L" -data $WS -nosplash -pluginCustomization $R/ui/plugin_customization.ini > $O/eclipse-stdout.log 2>&1 & EP=$!
log "eclipse pid=$EP"
M=""; for i in $(seq 1 60); do M=$(mainwin); [ -n "$M" ] && break; sleep 3; done
log "main window=$M name=[$(xdotool getwindowname $M 2>/dev/null)]"
sleep 25; xdotool windowsize $M 1580 980 2>/dev/null; xdotool windowmove $M 0 0 2>/dev/null; sleep 3
shot 01-start
focusmain
xdotool key --clearmodifiers ctrl+3; sleep 3; xdotool type --delay 70 'Existing Projects into Workspace'; sleep 4; shot 02-quick-access; xdotool key Return; sleep 6
W=$(xdotool search --onlyvisible --name 'Import' 2>/dev/null | head -1); [ -n "$W" ] && xdotool windowfocus --sync $W 2>/dev/null; sleep 1
shot 03-import-wizard
xdotool type --delay 40 "$O"; sleep 1; xdotool key Tab; sleep 5; shot 04-import-scanned
xdotool key --clearmodifiers alt+f; sleep 10
shot 05-after-import
openres main.tf; shot 06-main-tf-open
focusmain; xdotool key --clearmodifiers ctrl+Home; sleep 1; xdotool type --delay 60 $'locals {\n  v2v = "unclosed\n'; sleep 6
shot 07-typed-open-string-at-top
openres extra.tofu; shot 08-tofu
openres app.tftest.hcl; shot 09-tftest
openres terragrunt.hcl; shot 10-terragrunt
D=$(xdotool search --onlyvisible --name "Editors available" 2>/dev/null | head -1); [ -n "$D" ] && xdotool windowfocus --sync $D 2>/dev/null; xdotool key Escape; sleep 3; shot 10b-dialog-closed
openres broken.tf; sleep 3; shot 11-broken-extra-brace
focusmain; xdotool key --clearmodifiers ctrl+3; sleep 3; xdotool type --delay 80 'Problems'; sleep 4; xdotool key Return; sleep 6; shot 12-problems
cp $WS/.metadata/.log $O/workspace.log 2>/dev/null
kill $EP 2>/dev/null; sleep 5; pkill -f "data $WS" 2>/dev/null; sleep 2; pkill -9 -f "data $WS" 2>/dev/null; kill -9 $EP 2>/dev/null
kill $XP 2>/dev/null; sleep 1; kill -9 $XP 2>/dev/null
log "DONE; remaining: $(pgrep -f "data $WS" | wc -l) eclipse, $(pgrep -f "Xvfb :$N" | wc -l) xvfb"
