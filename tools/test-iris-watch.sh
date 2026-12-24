#!/bin/sh
# Runs the real iris-watch.sh against fake Android commands. No phone and no waiting.
# Each queue file gives one answer per question, and the last answer repeats. Real locks and two real watchers
# are tested on Android's own shell by tools/test-watchers-on-android.sh.
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/bin"
CODE=123456
TOKEN=0123456789abcdef0123456789abcdef
cat > "$work/bin/next" <<'F'
read -r line < "$W/$1"
[ "$(wc -l < "$W/$1")" -gt 1 ] && sed -i 1d "$W/$1"
echo "$line"
F
cat > "$work/bin/am" <<'F'
case "$1" in
instrument)
    echo "start $(cat "$W/clock") $*" >> "$W/log"
    answer=$(next runs); lasted=${answer%% *}
    echo $(($(cat "$W/clock") + lasted)) > "$W/clock"
    echo "INSTRUMENTATION_RESULT: ${answer#* }"
    : > "$W/ended" ;;
start)
    echo "open $*" >> "$W/log" ;;
broadcast)
    echo watch >> "$W/log"
    case "$*" in *"--es token 0123456789abcdef0123456789abcdef"*) ;; *) echo "no token" >> "$W/log" ;; esac
    echo "Broadcasting: Intent { }"; echo "Broadcast completed: result=$(next watch)" ;;
esac
F
cat > "$work/bin/dumpsys" <<'F'
state=$(next calls); echo "state $state" >> "$W/log"
[ "$state" = none ] || echo "  mCallState=$state"
F
cat > "$work/bin/sleep" <<'F'
echo "sleep $1" >> "$W/log"
echo $(($(cat "$W/clock") + $1)) > "$W/clock"
[ "$(grep -c '^sleep' "$W/log")" -gt 900 ] && kill $PPID
exit 0
F
cat > "$work/bin/date" <<'F'
cat "$W/clock"
F
# 8 is this watcher's own lock, 6 the other watcher's, 9 the session, 4 and 5 the running session.
cat > "$work/bin/flock" <<'F'
for fd; do :; done
case $fd in
8) [ "$(cat "$W/mine")" = free ] ;;
6) next other | grep -q free ;;
7) next started | grep -q free ;;
9) next session | grep -q free ;;
esac
F
cat > "$work/bin/timeout" <<'F'
echo "wait $3" >> "$W/log"
[ "$3" = 4 ] || exec flock "$3"
n=0
until [ -f "$W/ended" ]; do n=$((n + 1)); [ $n -gt 900000 ] && exit 0; done
rm -f "$W/ended"
F
printf 'shift\necho "spawn $3" >> "$W/log"\n' > "$work/bin/nohup"
printf 'exit 0\n' > "$work/bin/setsid"
printf 'echo "pkill $*" >> "$W/log"\n' > "$work/bin/pkill"
printf 'echo "settings $*" >> "$W/log"\n' > "$work/bin/settings"
for f in "$work"/bin/*; do sed -i '1i #!/bin/sh' "$f"; chmod +x "$f"; done
limit=$(command -v timeout)
count=0
# scene RUNS WATCH CALLS, with | between the answers. OTHER, SESSION, MINE and ME change the locks.
scene() {
    rm -rf "$W/iris"; mkdir "$W/iris"; rm -f "$W/ended"
    [ -z "$BEFORE" ] || eval "$BEFORE"
    echo $CODE > "$W/iris/code"; echo $TOKEN > "$W/iris/token"
    : > "$W/log"; [ -s "$W/clock" ] && [ -n "$BEFORE" ] || echo 1000 > "$W/clock"
    echo "$1" | tr '|' '\n' > "$W/runs"; echo "$2" | tr '|' '\n' > "$W/watch"; echo "$3" | tr '|' '\n' > "$W/calls"
    echo "${OTHER:-held}" | tr '|' '\n' > "$W/other"; echo "${SESSION:-free}" | tr '|' '\n' > "$W/session"; echo "${MINE:-free}" > "$W/mine"
    IRIS_DIR="$W/iris" PATH="$work/bin:$PATH" "$limit" 200 sh "$here/../iris-watch.sh" ${ME:-a} 2> "$W/errors"; code=$?
    starts=$(grep -c '^start' "$W/log")
}
# Seconds between two starts, without the time the first of them ran.
gap() { grep '^start' "$W/log" | sed -n "$1p;$(($1 + 1))p" | awk '{print $2}' | tr '\n' ' ' | awk -v ran=$2 '{print $2-$1-ran}'; }
check() { if ! eval "$1"; then echo "iris-watch: $2"; head -60 "$W/log"; cat "$W/errors"; exit 1; fi; count=$((count + 1)); }

group1() {
scene '50 keep=no' 2810 0
check '[ $code = 0 ] && [ $starts = 1 ]' 'Stop ends the watcher'
check 'grep -q "instrument -w -e approval SESSION -e ticket 123456 -e token $TOKEN app.iris.device/app.iris.UsbTrial" "$W/log"' 'the first start asks for approval'
check '[ -f "$W/iris/done" ] && [ ! -f "$W/iris/token" ]' 'the other watcher is told, and the token is gone'
}

group2() {
scene '900 INSTRUMENTATION_ABORTED|50 keep=no' 2810 0
check '[ $code = 0 ] && [ $starts = 2 ]' 'a killed Iris is started again'
check '[ "$(grep -c "restart yes" "$W/log")" = 1 ]' 'only the restart asks to resume'
check '! grep -q "no token" "$W/log"' 'every question carries the token'
check '[ $(gap 1 900) -le 5 ]' 'comes back within seconds'
check '[ "$(grep -vE "^(state|wait)" "$W/log" | sed -n 2p)" = watch ]' 'the app hears at once that voicemail is off'
}

group3() {
scene '900 keep=yes|50 keep=no' '2811|2811|2811|2810' 0
check '[ $starts = 2 ] && [ "$(grep -c ^watch "$W/log")" -ge 5 ]' 'waits while the app is busy and starts after two idle answers'
}

group4() {
scene '900 keep=yes|50 keep=no' 2810 '0|1|2|2|2|2|0'
check '[ $starts = 2 ]' 'restarts after the call'
check '[ "$(grep "^st" "$W/log" | grep -B1 "restart yes" | head -1)" = "state 0" ]' 'the last thing before a restart is a look at the call state'
scene '900 killed|50 keep=no' '2811|2810' '1|1|1|0'
check '[ "$(grep -vE "^(state|wait)" "$W/log" | sed -n 2p)" = watch ] && [ $starts = 2 ]' 'the app hears it during a call too'
scene '900 keep=yes|50 keep=no' 2810 '0|0|0|1|2|0'
check '[ "$(grep "^st" "$W/log" | grep -B1 "restart yes" | head -1)" = "state 0" ] && [ $starts = 2 ]' 'a call that starts ringing at the last moment is left alone'
}

group13() {
scene '900 killed|50 keep=no' '2815|2815|2811|2810' '1|1|1|0'
check '[ "$(grep -c "^open start .* app.iris.device/app.iris.Main" "$W/log")" = 1 ] && [ $starts = 2 ]' 'a call left without a screen gets one, once'
}

group5() {
scene '900 keep=yes|50 keep=no' 2812 0
check '[ $code = 0 ] && [ $starts = 1 ] && [ -f "$W/iris/done" ]' 'Stop while Iris was dead ends the watcher'
scene '900 keep=yes|50 keep=no' '2811|2812' 0
check '[ $code = 0 ] && [ $starts = 1 ]' 'Stop while waiting ends the watcher'
}

group6() {
scene '900 keep=yes|50 keep=no' 0 0
check '[ $starts = 2 ]' 'an app that cannot answer is still restarted on an idle phone'
scene '900 keep=yes|50 keep=no' '0|0|0|0|0|0|0|0|2812' none
check '[ $starts = 1 ]' 'never restarts when nothing proves the phone is idle'
}

group7() {
scene '900 keep=yes|50 keep=no' 2814 0
check '[ $starts = 2 ] && [ $(gap 1 900) -ge 15 ] && [ $(gap 1 900) -le 40 ]' 'waits for the owner to leave Iris, but not forever'
}

group15() {
scene '900 keep=yes|50 keep=no' '2816|2816|2816|2816|2816|2810' 0
check '[ $starts = 2 ] && [ $(gap 1 900) -ge 80 ] && [ $(gap 1 900) -le 160 ]' 'waits for the owner without starting a session that must fail'
}

group8() {
fail='1 failed'; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do fail="$fail|1 failed"; done
# A long beat only saves fake waiting here.
IRIS_BEAT=300 scene "$fail|1 keep=no" 2810 0
check '[ $code = 0 ] && [ $starts = 14 ]' 'never gives up'
check '[ $(gap 1 1) -le 4 ] && [ $(gap 5 1) -ge 8 ] && [ $(gap 8 1) -ge 20 ] && [ $(gap 9 1) -ge 60 ] && [ $(gap 12 1) -ge 600 ] && [ $(gap 13 1) -ge 600 ] && [ $(gap 13 1) -le 610 ]' 'waits longer each time, up to ten minutes'
check '[ $(gap 8 1) -le 30 ]' 'eight failures in a row still leave a minute to recover in'
}

group9() {
scene '1 failed|1 failed|1 failed|700 killed|1 keep=no' 2810 0
check '[ $starts = 5 ] && [ $(gap 3 1) -ge 4 ] && [ $(gap 4 700) -le 4 ]' 'a healthy session resets the delay'
}

group10() {
: > "$W/log"; : > "$W/errors"; echo 1000 > "$W/clock"
run() { IRIS_DIR="$W/iris" PATH="$work/bin:$PATH" sh "$here/../iris-watch.sh" "$@"; code=$?; }
run start 123456 'x;reboot'
check '[ $code = 2 ] && [ ! -s "$W/log" ] && [ ! -d "$W/iris" ]' 'refuses a malformed token'
printf 'free\nheld\n' > "$W/started"
run start 123456 $TOKEN; "$(command -v sleep)" 1
check '[ $code = 0 ] && [ "$(cat "$W/iris/token")" = $TOKEN ] && grep -q "spawn a" "$W/log"' 'start leaves a watcher behind'
check 'grep -q "pkill -9 -f .i.ris-watch.sh .0-9ab" "$W/log" && grep -q "pkill -f .a.pp.iris.UsbTrial" "$W/log"' 'start replaces older watchers and their session'
check '[ "$(grep -c "^wait 3" "$W/log")" = 4 ] && [ "$(grep -n "^wait 3" "$W/log" | tail -1 | cut -d: -f1)" -lt "$(grep -n "^spawn" "$W/log" | cut -d: -f1)" ]' 'waits until the old watchers have let go of every lock'
check '! grep -q ^settings "$W/log" && [ ! -f "$W/iris/phone" ]' 'a start from the PC leaves Wireless debugging alone'
: > "$W/log"
run start 123456 $TOKEN phone; "$(command -v sleep)" 1
check '[ $code = 0 ] && [ -f "$W/iris/phone" ] && [ -f "$W/iris/port" ]' 'a start from Iris is marked'
echo free > "$W/started"
run start 123456 $TOKEN phone
check '[ $code = 4 ]' 'a watcher that never came up is not a success'
check '[ "$(tail -n 1 "$here/../iris-watch.sh")" = "# end" ]' 'and starts a watcher from a complete copy'
returns=$(tr -dc '\r' < "$here/../iris-watch.sh" | wc -c)
check '[ $returns -eq 0 ]' 'uses plain line feeds'
}

group11() {
OTHER=free scene '50 keep=no' 2810 0
check 'grep -q "spawn b" "$W/log"' 'starts the other watcher when it is gone'
OTHER=free ME=b scene '50 keep=no' 2810 0
check 'grep -q "spawn a" "$W/log" && ! grep -q "spawn b" "$W/log"' 'and the other way round'
scene '50 keep=no' 2810 0
check '! grep -q spawn "$W/log"' 'leaves a living watcher alone'
MINE=held scene '50 keep=no' 2810 0
check '[ $code = 0 ] && [ $starts = 0 ]' 'a second copy of the same watcher leaves'
}

group12() {
SESSION='held|held|held|held|free' scene '50 keep=no' 2810 0
check '[ $starts = 1 ] && [ "$(grep -n "^wait 9" "$W/log" | head -1 | cut -d: -f1)" -lt "$(grep -n ^start "$W/log" | cut -d: -f1)" ]' 'waits until the session is free'
BEFORE='echo 900 > "$W/iris/began"; echo keep=yes > "$W/iris/result"; echo 1000 > "$W/clock"' scene '50 keep=no' 2810 0
check '[ "$(grep -c "restart yes" "$W/log")" = 1 ] && [ $starts = 1 ]' 'taking over a dead session resumes it'
BEFORE='echo 900 > "$W/iris/began"; echo keep=no > "$W/iris/result"; echo 1000 > "$W/clock"' scene '50 keep=no' 2810 0
check '[ $starts = 0 ] && [ -f "$W/iris/done" ]' 'taking over after Stop starts nothing'
BEFORE=': > "$W/iris/done"' scene '50 keep=no' 2810 0
check '[ $code = 0 ] && [ $starts = 0 ] && ! grep -q spawn "$W/log"' 'nothing starts after Stop'
}
group14() {
BEFORE=': > "$W/iris/phone"; echo 1000 > "$W/clock"; : > "$W/iris/port"' scene '900 killed|50 keep=no' 2810 0
check 'grep -q "^settings put global adb_wifi_enabled 0" "$W/log" && [ ! -f "$W/iris/port" ]' 'the watcher closes the debugging port'
check '[ $starts = 2 ] && [ "$(grep -c "restart yes" "$W/log")" = 2 ]' 'the tap in Iris is the approval'
check '[ "$(grep -c "show yes" "$W/log")" = 1 ] && grep "^start" "$W/log" | head -1 | grep -q "show yes"' 'Iris opens again once, not after every restart'
}
group16() {
killed='20 ready=yes'; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do killed="$killed|20 ready=yes"; done
IRIS_BEAT=300 scene "$killed|1 keep=no" 2810 0
check '[ $starts = 14 ] && [ $(gap 9 20) -le 30 ] && [ $(gap 13 20) -le 30 ]' 'a phone that keeps closing a working voicemail gets it back within a minute every time'
IRIS_BEAT=300 scene "$killed|1 failed|20 ready=yes|1 keep=no" 2810 0
check '[ $(gap 14 1) -le 70 ] && [ $(gap 15 20) -le 30 ]' 'one failed start in between does not mean a long wait'
killed="$killed|$killed"
IRIS_STREAK=15 IRIS_BEAT=300 scene "$killed|1 keep=no" 2810 0
check '[ $starts = 27 ] && [ $(gap 15 20) -le 30 ] && [ $(gap 16 20) -ge 60 ] && [ $(gap 25 20) -ge 600 ]' 'but too many in a row without one good minute slow it down'
}
# Every group has its own fake phone, so they can run side by side.
last=16
n=0
while [ $n -lt $last ]; do
    n=$((n + 1))
    (export W="$work/$n"; mkdir "$W"; group$n; echo $count > "$W/passed") > "$work/$n.out" 2>&1 &
done
wait
n=0
while [ $n -lt $last ]; do
    n=$((n + 1))
    [ -f "$work/$n/passed" ] || { cat "$work/$n.out"; exit 1; }
    count=$((count + $(cat "$work/$n/passed")))
done
echo "PASS  $count watcher checks against a fake phone"
