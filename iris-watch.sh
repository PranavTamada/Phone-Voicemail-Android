#!/system/bin/sh
# Runs on the phone as the adb shell user. start-voicemail.ps1 copies it there and starts it.
# It holds the voicemail session open and starts it again when the phone kills Iris or "am instrument".
# It never restarts during a call, never after Stop, and gives up after repeated failures.
#   sh iris-watch.sh CODE TOKEN
P=app.iris.device
CODE=$1
TOKEN=$2
case "$CODE$TOKEN" in *[!0-9a-f]*) exit 2 ;; esac
[ ${#CODE} -eq 6 ] && [ ${#TOKEN} -eq 32 ] || exit 2
# Seconds before each restart. One more failure after the last one ends the watcher.
DELAYS=${IRIS_DELAYS:-"5 10 20 40 80 160 300 600"}
# A session that lasted this long was healthy, so the next stop starts from the first delay again.
STEADY=${IRIS_STEADY:-600}
PAUSE=${IRIS_PAUSE:-5}
trap '' HUP

# The app answers with a fixed code. See TrialStatus.
ask() {
    am broadcast --receiver-foreground --include-stopped-packages -a $P.$1 -n $P/app.iris.TrialStatus \
        --es token $TOKEN 2>/dev/null </dev/null | sed -n 's/.*result=\([0-9]*\).*/\1/p'
}
call_states() { dumpsys telephony.registry 2>/dev/null </dev/null | grep 'mCallState='; }
in_call() { call_states | grep -q 'mCallState=[1-9]'; }
no_call() { ! in_call && call_states | grep -q 'mCallState=0'; }

# Returns once the phone is idle and the app agrees. Exits when voicemail was stopped on purpose.
wait_for_idle() {
    quiet=0
    silent=0
    looking=0
    while [ $quiet -lt 2 ]; do
        if in_call; then
            quiet=0
        else
            case $(ask WATCH) in
                2810) quiet=$((quiet + 1)); silent=0 ;;
                2811) quiet=0; silent=0 ;;
                2812) exit 0 ;;
                # The owner is looking at Iris. Wait about two minutes for them, then go ahead.
                2814) looking=$((looking + 1)); silent=0; quiet=0; [ $looking -gt 24 ] && quiet=2 ;;
                # The phone may refuse to wake a killed app. The session checks the token itself.
                *) silent=$((silent + 1)); quiet=0; [ $silent -ge 3 ] && no_call && quiet=2 ;;
            esac
        fi
        [ $quiet -lt 2 ] && sleep $PAUSE
    done
}

failures=0
restart=
while :; do
    began=$(date +%s)
    result=$(am instrument -w -e approval SESSION -e ticket $CODE -e token $TOKEN $restart $P/app.iris.UsbTrial 2>&1 </dev/null)
    # Stop, a refused start or an approval that never came. All of them are final.
    case "$result" in *keep=no*) exit 0 ;; esac
    restart="-e restart yes"
    [ $(($(date +%s) - began)) -ge $STEADY ] && failures=0
    failures=$((failures + 1))
    set -- $DELAYS
    if [ $failures -gt $# ]; then
        [ "$(ask GAVE_UP)" = 2813 ] ||
            cmd notification post -t 'Voicemail stopped' iris-voicemail 'Restarting it failed several times. Connect to the PC to start it.' >/dev/null 2>&1 </dev/null
        exit 1
    fi
    # Asking at once also withdraws the "Voicemail ready" notice, during a call too. An app that is still
    # recording answers "wait" and changes nothing.
    [ "$(ask WATCH)" != 2812 ] || exit 0
    shift $((failures - 1))
    sleep $1
    wait_for_idle
    # The last look, right before the restart closes Iris.
    while in_call; do
        sleep $PAUSE
        wait_for_idle
    done
done
