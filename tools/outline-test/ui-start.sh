#!/bin/bash
# usage: start-ui.sh TAG DISPLAYNUM [light|dark] [FILE to open]   starts a private Xvfb and an Eclipse; pids in $L/run-TAG.pids
L=/home/nate/tmp/ta-outline; TAG=$1; N=$2; THEME=${3:-light}
unset WAYLAND_DISPLAY; export GDK_BACKEND=x11; export DISPLAY=:$N
export PATH=/usr/lib/jvm/java-21-openjdk-amd64/bin:$PATH
O=$L/run-$TAG; mkdir -p $O; WS=$O/ws; mkdir -p $WS
INI=$O/plugin_customization.ini; cp $L/wt/tools/ui-test/plugin_customization.ini $INI
[ "$THEME" = dark ] && echo "org.eclipse.e4.ui.css.swt.theme/themeid=org.eclipse.e4.ui.css.theme.e4_dark" >> $INI
Xvfb :$N -screen 0 1600x1000x24 -nolisten tcp > $O/xvfb.log 2>&1 &
echo "xvfb=$!" > $L/run-$TAG.pids; sleep 2
$L/ide/eclipse -data $WS -nosplash -pluginCustomization $INI ${4:-} > $O/eclipse-stdout.log 2>&1 &
echo "eclipse=$!" >> $L/run-$TAG.pids
cat $L/run-$TAG.pids
