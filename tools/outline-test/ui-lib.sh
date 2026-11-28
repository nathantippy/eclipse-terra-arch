# source me. needs N (display) and O (output dir)
unset WAYLAND_DISPLAY; export GDK_BACKEND=x11; export DISPLAY=:$N
log(){ echo "$(date +%T) $*" | tee -a $O/steps.log; }
shot(){ import -window root -display :$N $O/$1.png 2>/dev/null; log "shot $1 active=[$(xdotool getactivewindow getwindowname 2>/dev/null)]"; }
mainwin(){ xdotool search --onlyvisible --name ' - ' 2>/dev/null | head -1; }
focusmain(){ xdotool windowfocus --sync $M 2>/dev/null; sleep 1; }
qa(){ focusmain; xdotool key --clearmodifiers ctrl+3; sleep 2; xdotool type --delay 60 "$1"; sleep 3; xdotool key Return; sleep 4; }
openres(){ focusmain; xdotool key --clearmodifiers ctrl+shift+r; sleep 3; xdotool type --delay 70 "$1"; sleep 3; xdotool key Return; sleep 6; }
