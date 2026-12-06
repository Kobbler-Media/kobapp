#!/usr/bin/env bash
# Plays media in a real Nucleus window and reports what playback cost (PlaybackProbe.kt).
# The window opens in a headless KWin of its own: nothing shows on screen and the probe runs
# beside an open kobapp. Arguments go to the probe; with none it prints its usage.
# PROBE_GPU=/dev/dri/renderD128 picks the GPU the window renders with (KWin's own pick otherwise).
set -euo pipefail
cd "$(dirname "$0")/.."

socket="kobprobe-$$"
${PROBE_GPU:+env KWIN_DRM_DEVICES="$PROBE_GPU"} kwin_wayland --virtual --no-lockscreen --socket "$socket" --width 1920 --height 1080 >"${TMPDIR:-/tmp}/$socket.log" 2>&1 &
kwin=$!
trap 'kill "$kwin" 2>/dev/null || true' EXIT
for _ in $(seq 100); do
    [[ -S "$XDG_RUNTIME_DIR/$socket" ]] && break
    sleep 0.1
done
[[ -S "$XDG_RUNTIME_DIR/$socket" ]] || { echo "headless KWin did not start; see ${TMPDIR:-/tmp}/$socket.log" >&2; exit 1; }

./gradlew -q --console=plain :kobplayer:playbackProbe -Pprobe.wayland="$socket" -Pprobe.args="$*"
