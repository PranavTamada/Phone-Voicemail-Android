#!/bin/sh
# Runs the real iris-watch.sh against fake am, dumpsys, cmd, sleep and date. No phone and no waiting.
# Each queue file gives one answer per question, and the last answer repeats.
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/bin"
export W="$work"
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
    set -- "$@" ; echo "start $*" >> "$W/log"
    answer=$(next runs); lasted=${answer%% *}
    echo $(($(cat "$W/clock") + lasted)) > "$W/clock"
    echo "INSTRUMENTATION_RESULT: ${answer#* }" ;;
broadcast)
    case "$*" in *GAVE_UP*) what=gaveup ;; *) what=watch ;; esac
    echo "$what" >> "$W/log"
    case "$*" in *"--es token 0123456789abcdef0123456789abcdef"*) ;; *) echo "no token" >> "$W/log" ;; esac
    echo "Broadcasting: Intent { }"; echo "Broadcast completed: result=$(next $what)" ;;
esac
F
cat > "$work/bin/dumpsys" <<'F'
state=$(next calls); echo "state $state" >> "$W/log"
[ "$state" = none ] || echo "  mCallState=$state"
F
cat > "$work/bin/cmd" <<'F'
echo "notice" >> "$W/log"
F
cat > "$work/bin/sleep" <<'F'
echo "sleep $1" >> "$W/log"
echo $(($(cat "$W/clock") + $1)) > "$W/clock"
[ "$(grep -c '^sleep' "$W/log")" -gt 400 ] && kill $PPID
exit 0
F
cat > "$work/bin/date" <<'F'
cat "$W/clock"
F
for f in "$work"/bin/*; do sed -i '1i #!/bin/sh' "$f"; chmod +x "$f"; done
count=0
# scene RUNS WATCH CALLS GAVEUP, with | between the answers
scene() {
    : > "$W/log"; echo 1000 > "$W/clock"
    echo "$1" | tr '|' '\n' > "$W/runs"; echo "$2" | tr '|' '\n' > "$W/watch"
    echo "$3" | tr '|' '\n' > "$W/calls"; echo "${4:-2813}" > "$W/gaveup"
    PATH="$work/bin:$PATH" timeout 60 sh "$here/../iris-watch.sh" $CODE $TOKEN; code=$?
    starts=$(grep -c '^start' "$W/log")
}
check() { if ! eval "$1"; then echo "iris-watch: $2"; cat "$W/log" | head -60; exit 1; fi; count=$((count + 1)); }

group1() {
scene '50 keep=no' 2810 0
check '[ $code = 0 ] && [ $starts = 1 ]' 'Stop ends the watcher'
check 'grep -q "start instrument -w -e approval SESSION -e ticket 123456 -e token $TOKEN app.iris.device/app.iris.UsbTrial" "$W/log"' 'the first start asks for approval'
}

group2() {
scene '900 INSTRUMENTATION_ABORTED|50 keep=no' 2810 0
check '[ $code = 0 ] && [ $starts = 2 ]' 'a killed Iris is started again'
check '[ "$(grep -c "restart yes" "$W/log")" = 1 ]' 'only the restart asks to resume'
check '! grep -q "no token" "$W/log"' 'every question carries the token'
check '[ "$(grep -v ^state "$W/log" | sed -n 2p)" = watch ]' 'the ready notice is withdrawn at once'
}

group3() {
scene '900 keep=yes|50 keep=no' '2811|2811|2811|2810' 0
check '[ $starts = 2 ] && [ "$(grep -c ^watch "$W/log")" -ge 5 ]' 'waits while the app is busy and starts after two idle answers'
}

group4() {
scene '900 keep=yes|50 keep=no' 2810 '0|1|2|2|2|2|0'
check '[ $starts = 2 ]' 'restarts after the call'
check '[ "$(grep "^st" "$W/log" | grep -B1 "restart yes" | head -1)" = "state 0" ]' 'the last thing before a restart is a look at the call state'
check 'grep -v ^state "$W/log" | sed -n 2p | grep -q watch' 'the ready notice is withdrawn at once when idle'
scene '900 killed|50 keep=no' '2811|2810' '1|1|1|0'
check '[ "$(grep -v ^state "$W/log" | sed -n 2p)" = watch ] && [ $starts = 2 ]' 'the ready notice is withdrawn during a call too'
scene '900 keep=yes|50 keep=no' 2810 '0|0|0|1|2|0'
check '[ "$(grep "^st" "$W/log" | grep -B1 "restart yes" | head -1)" = "state 0" ] && [ $starts = 2 ]' 'a call that starts ringing at the last moment is left alone'
}

group5() {
scene '900 keep=yes|50 keep=no' 2812 0
check '[ $code = 0 ] && [ $starts = 1 ]' 'Stop while Iris was dead ends the watcher'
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
check '[ $starts = 2 ] && [ "$(grep -c ^watch "$W/log")" -gt 20 ]' 'waits for the owner to leave Iris, but not forever'
}

group8() {
scene '1 failed' 2810 0
check '[ $code = 1 ] && [ $starts = 9 ] && grep -q ^gaveup "$W/log" && ! grep -q ^notice "$W/log"' 'gives up after repeated failures and tells the app'
check '[ "$(grep ^sleep "$W/log" | grep -v "sleep 5$" | tr "\n" " ")" = "sleep 10 sleep 20 sleep 40 sleep 80 sleep 160 sleep 300 sleep 600 " ]' 'waits longer each time'
scene '1 failed' 2810 0 0
check '[ $code = 1 ] && grep -q ^notice "$W/log"' 'posts a notice itself when the app cannot'
}

group9() {
scene '1 failed|1 failed|1 failed|700 killed|1 failed|50 keep=no' 2810 0
check '[ "$(grep ^sleep "$W/log" | grep -v "sleep 5$" | tr "\n" " ")" = "sleep 10 sleep 20 sleep 10 " ]' 'a healthy session resets the delay'
}

group10() {
: > "$W/log"
PATH="$work/bin:$PATH" sh "$here/../iris-watch.sh" 123456 'x;reboot'; code=$?
check '[ $code = 2 ] && [ ! -s "$W/log" ]' 'refuses a malformed token'
returns=$(tr -dc '\r' < "$here/../iris-watch.sh" | wc -c)
check '[ $returns -eq 0 ]' 'uses plain line feeds'
}
# Every group has its own fake phone, so they can run side by side.
n=0
while [ $n -lt 10 ]; do
    n=$((n + 1))
    (export W="$work/$n"; mkdir "$W"; group$n; echo $count > "$W/passed") > "$work/$n.out" 2>&1 &
done
wait
n=0
while [ $n -lt 10 ]; do
    n=$((n + 1))
    [ -f "$work/$n/passed" ] || { cat "$work/$n.out"; exit 1; }
    count=$((count + $(cat "$work/$n/passed")))
done
echo "PASS  $count watcher checks against a fake phone"
