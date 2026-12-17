#!/usr/bin/env bash
# Start a private Xvfb, then run the root Maven verify.
# The workbench test needs a display. mvn package does not run that test.
# MVN_ARGS is extra mvn flags, such as -Dmaven.repo.local=/path.
# Maven also reads MAVEN_OPTS from the environment.
set -u

ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT" || {
	echo "Next action: open a shell in the repository root and run tools/ui-test-xvfb.sh again."
	exit 1
}

MVN=${MVN:-/home/user/tools/maven/bin/mvn}
if [ ! -x "$MVN" ]; then
	echo "Next action: set MVN to an executable mvn, or install Maven at /home/user/tools/maven/bin/mvn."
	exit 1
fi
if [ ! -x /usr/bin/Xvfb ]; then
	echo "Next action: install the Xvfb package. The program must be /usr/bin/Xvfb."
	exit 1
fi

display=97
while [ -e "/tmp/.X${display}-lock" ] || [ -S "/tmp/.X11-unix/X${display}" ] || grep -q "@/tmp/.X11-unix/X${display}" /proc/net/unix 2>/dev/null; do
	display=$((display + 1))
	if [ "$display" -gt 150 ]; then
		echo "Next action: free a display from 97 to 150, then run tools/ui-test-xvfb.sh again."
		exit 1
	fi
done

LOG="$ROOT/terra-arch-tests/target/xvfb.log"
mkdir -p "$(dirname "$LOG")" || {
	echo "Next action: create the folder terra-arch-tests/target so Xvfb can write its log."
	exit 1
}

/usr/bin/Xvfb ":${display}" -screen 0 1280x1024x24 -ac -nolisten tcp >"$LOG" 2>&1 &
XVFB_PID=$!

stop_xvfb() {
	if [ -n "${XVFB_PID:-}" ] && kill -0 "$XVFB_PID" 2>/dev/null; then
		kill "$XVFB_PID" 2>/dev/null || true
		wait "$XVFB_PID" 2>/dev/null || true
	fi
}
trap stop_xvfb EXIT INT TERM

display_ready() {
	if [ -S "/tmp/.X11-unix/X${display}" ]; then
		return 0
	fi
	# Some hosts mount /tmp/.X11-unix read-only. Xvfb then listens on
	# the Linux abstract socket with the same name.
	if grep -q "@/tmp/.X11-unix/X${display}" /proc/net/unix 2>/dev/null; then
		return 0
	fi
	return 1
}

ready=0
for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
	if display_ready; then
		ready=1
		break
	fi
	if ! kill -0 "$XVFB_PID" 2>/dev/null; then
		break
	fi
	sleep 0.25
done
if [ "$ready" != 1 ]; then
	echo "Next action: read ${LOG}. Xvfb did not open display :${display}."
	exit 1
fi

export DISPLAY=":${display}"
export GDK_BACKEND=x11
export SWT_GTK3=1
export NO_AT_BRIDGE=1

echo "DISPLAY=${DISPLAY} Xvfb pid ${XVFB_PID}"
mvn_cmd=("$MVN" -B verify)
if [ -n "${MVN_ARGS:-}" ]; then
	set -f
	# shellcheck disable=SC2086
	mvn_cmd+=($MVN_ARGS)
	set +f
fi
if ! "${mvn_cmd[@]}"; then
	echo "Next action: read terra-arch-tests/target/surefire-reports and terra-arch-tests/target/work/data/.metadata/.log."
	exit 1
fi
