#!/bin/bash
# Content assist (Ctrl+Space) UI test. One launch tests every prefix case.
# usage: ta-assist-ui-test.sh TAG LAUNCHER DISPLAYNUM [auto|dotonly|manual]
# Runs only on a private Xvfb that this script starts and stops. It never uses the real display.
# The test project is initialized by this script with "tofu init" in the TEST folder (terraform_data and
# terraform_remote_state are built in, so no download is needed). The plugin itself never runs init.
set -u
R=${R:-/home/nate/tmp/ta-complete}; TAG=$1; L=$2; N=$3; MODE=${4:-auto}
unset WAYLAND_DISPLAY; export GDK_BACKEND=x11; export DISPLAY=:$N
export PATH=/usr/lib/jvm/java-21-openjdk-amd64/bin:$PATH
HERE=$(cd "$(dirname "$0")" && pwd)
O=$R/ui/$TAG-$MODE; rm -rf $O; mkdir -p $O; WS=$O/ws; P=$O/assistproj; mkdir -p $WS/.metadata/.plugins/org.eclipse.core.runtime/.settings $P/modules/net
GE=$WS/.metadata/.plugins/org.eclipse.core.runtime/.settings/org.eclipse.ui.genericeditor.prefs
# modes: auto = Eclipse defaults; dotonly = no activation on typing (trigger chars . and _ only); manual = no auto activation at all
if [ "$MODE" = manual ]; then
  printf 'eclipse.preferences.version=1\ncontentAssistant.autoActivation=false\n' > $GE
elif [ "$MODE" = dotonly ]; then
  printf 'eclipse.preferences.version=1\ncontentAssistant.autoActivationOnType=false\n' > $GE
fi
cat > $P/.project <<'X'
<?xml version="1.0" encoding="UTF-8"?>
<projectDescription><name>assistproj</name><comment></comment><projects></projects><buildSpec></buildSpec><natures></natures></projectDescription>
X
cat > $P/main.tf <<'TF'
variable "alpha" {
  type        = string
  description = "first variable"
}
variable "beta" {
  default = 2
}
locals {
  lone = 1
  ltwo = "two"
}
module "net" {
  source = "./modules/net"
}
data "terraform_remote_state" "rs" {
  backend = "local"
}
resource "terraform_data" "x" {
  input = 1
}
resource "terraform_data" "y" {
  input = 2
}
TF
cat > $P/modules/net/outputs.tf <<'TF'
output "vpc_id" {
  description = "The VPC id"
  value       = 1
}
output "subnet_ids" {
  value = []
}
TF
: > $P/new.tf
log(){ echo "$(date +%T) $TAG $*" | tee -a $O/steps.log; }
shot(){ import -window root -display :$N $O/$1.png 2>/dev/null; log "shot $1 active=[$(xdotool getactivewindow getwindowname 2>/dev/null)]"; }
( cd $P && tofu init -input=false -no-color > $O/tofu-init.log 2>&1; log "tofu init exit=$? (test folder only)" )
mainwin(){ xdotool search --onlyvisible --name ' - ' 2>/dev/null | head -1; }
focusmain(){ xdotool windowfocus --sync $M 2>/dev/null; sleep 1; }
openres(){ focusmain; xdotool key --clearmodifiers ctrl+shift+r; sleep 3; xdotool type --delay 80 "$1"; sleep 4; xdotool key Return; sleep 6; }
t(){ xdotool type --delay 70 "$1"; }
Xvfb :$N -screen 0 1600x1000x24 -nolisten tcp > $O/xvfb.log 2>&1 & XP=$!
sleep 2; log "xvfb pid=$XP display=:$N mode=$MODE"
"$L" -data $WS -nosplash -pluginCustomization $HERE/plugin_customization.ini -vmargs -Dterraarch.assist.trace=$O/assist-trace.log > $O/eclipse-stdout.log 2>&1 & EP=$!
log "eclipse pid=$EP"
M=""; for i in $(seq 1 60); do M=$(mainwin); [ -n "$M" ] && break; sleep 3; done
log "main window=$M name=[$(xdotool getwindowname $M 2>/dev/null)]"
sleep 25; xdotool windowsize $M 1580 980 2>/dev/null; xdotool windowmove $M 0 0 2>/dev/null; sleep 3
focusmain
xdotool key --clearmodifiers ctrl+3; sleep 3; xdotool type --delay 70 'Existing Projects into Workspace'; sleep 4; xdotool key Return; sleep 6
W=$(xdotool search --onlyvisible --name 'Import' 2>/dev/null | head -1); [ -n "$W" ] && xdotool windowfocus --sync $W 2>/dev/null; sleep 1
xdotool type --delay 40 "$O"; sleep 1; xdotool key Tab; sleep 5
xdotool key --clearmodifiers alt+f; sleep 10
shot 01-after-import
openres main.tf; shot 02-main-open
openres new.tf; shot 03-new-open
focusmain
# case 1: var.  (auto popup when mode=auto, else ctrl+space)
pop(){ if [ "$MODE" = manual ]; then shot "$1-before-ctrlspace-manual"; xdotool key --clearmodifiers ctrl+space; sleep 3; fi; }
t 'v1 = var.'; sleep 3; pop c1; shot c1-var; xdotool key Return; sleep 1; xdotool key End Return; sleep 1
# case 2: local.
t 'v2 = local.'; sleep 3; pop c2; shot c2-local; xdotool key Return; sleep 1; xdotool key End Return; sleep 1
# case 3: module.
t 'v3 = module.'; sleep 3; pop c3; shot c3-module; xdotool key Return; sleep 1
# case 4: module outputs
t '.'; sleep 3; pop c4; shot c4-module-outputs; xdotool key Return; sleep 1; xdotool key End Return; sleep 1
# case 5: data. types -> names -> attributes
t 'v5 = data.'; sleep 3; pop c5a; shot c5a-data-types; xdotool key Return; sleep 1
xdotool key --clearmodifiers ctrl+space; sleep 3; shot c5b-data-names; xdotool key Return; sleep 1
t '.'; sleep 3; pop c5c; shot c5c-data-attrs; t 'ba'; sleep 2; shot c5c2-data-attrs-filtered; xdotool key Return; sleep 1; xdotool key End Return; sleep 1
# case 6: resource names then attributes filtered by typed letters
t 'v6 = terraform_data.'; sleep 3; pop c6a; shot c6a-resource-names; xdotool key Down; sleep 1; xdotool key Return; sleep 1
t '.'; sleep 3; pop c6b; t 'ou'; sleep 2; shot c6b-resource-attrs; xdotool key Return; sleep 1; xdotool key End Return; sleep 1
# case 7: no prefix typed, explicit Ctrl+Space with a partial word
t 'v7 = terraform_d'; sleep 1; xdotool key --clearmodifiers ctrl+space; sleep 3; shot c7-bare; xdotool key Return; sleep 1; xdotool key End Return; sleep 1
# case 8: comment: no proposals expected
t '# var.'; sleep 3; shot c8-comment-no-popup; xdotool key Escape; xdotool key End Return; sleep 1
# case 9: interpolation inside a string
t 'v9 = "pre-${var.'; sleep 3; pop c9; shot c9-interp; xdotool key Return; sleep 1; xdotool key End Return; sleep 1
# case 10: heredoc text: no proposals expected
t 'v10 = <<EOT'; xdotool key Return; t 'text var.'; sleep 3; shot c10-heredoc-no-popup; xdotool key Escape; sleep 1; xdotool key End; sleep 1; xdotool key Return; sleep 1; xdotool key Home; t 'EOT'; sleep 1; xdotool key End; xdotool key Return; sleep 1
# case 11: self. inside a provisioner
t 'resource "terraform_data" "z" {'; xdotool key Return; t 'provisioner "local-exec" {'; xdotool key Return; t 'command = self.'; sleep 3; pop c11; shot c11-self; xdotool key Escape; sleep 1
xdotool keyup ctrl shift alt; sleep 1; focusmain; xdotool mousemove 500 300 click 1; sleep 1; xdotool key --clearmodifiers ctrl+s; sleep 3; shot c12-saved
cp $P/new.tf $O/new.tf.result
# preferences page
xdotool keyup ctrl shift alt; focusmain; xdotool key --clearmodifiers ctrl+3; sleep 3; xdotool type --delay 70 'Preferences'; sleep 4; xdotool key Return; sleep 5
W=$(xdotool search --onlyvisible --name 'Preferences' 2>/dev/null | head -1); [ -n "$W" ] && xdotool windowfocus --sync $W 2>/dev/null; sleep 1
xdotool type --delay 70 'Terra'; sleep 3; xdotool key Down; sleep 1; xdotool key Return; sleep 3; shot c13-preferences
xdotool key Escape; sleep 2
cp $WS/.metadata/.log $O/workspace.log 2>/dev/null
kill $EP 2>/dev/null; sleep 5; pkill -f "data $WS" 2>/dev/null; sleep 2; pkill -9 -f "data $WS" 2>/dev/null; kill -9 $EP 2>/dev/null
kill $XP 2>/dev/null; sleep 1; kill -9 $XP 2>/dev/null
log "DONE; remaining: $(pgrep -f "data $WS" | wc -l) eclipse, $(pgrep -f "Xvfb :$N" | wc -l) xvfb"
