#!/system/bin/sh
# Runs on the phone as the adb shell user. Iris's own starter or start-voicemail.ps1 starts it.
#
#   sh iris-watch.sh start CODE TOKEN   replaces any older watchers and returns at once
#   sh iris-watch.sh start CODE TOKEN phone   the same, asked for by Iris on this phone
#   sh iris-watch.sh a                  one of the two watchers (b is the other)
#
# Two watchers run. One holds the session lock and runs "am instrument". The other waits for that lock and
# takes over the moment it is free. Each one starts the other again when it is gone. The lock belongs to the
# kernel, so there can never be two sessions and a killed watcher can never leave a stale lock.
# It never restarts during a call, never after Stop, and never gives up: it only waits longer each time.
P=app.iris.device
D=${IRIS_DIR:-/data/local/tmp/iris}
# Seconds before each restart. The last one repeats.
DELAYS=${IRIS_DELAYS:-"1 2 3 5 8 12 16 20 60 120 300 600"}
# A session that lasted this long was healthy, so the next stop starts from the first delay again.
STEADY=${IRIS_STEADY:-60}
# A voicemail that worked and was closed soon after waits for this delay at most, about 20 seconds. Without one
# good minute in this many starts it counts as a restart loop and slows down like any other failure.
CLOSED=7
STREAK=${IRIS_STREAK:-30}
PAUSE=${IRIS_PAUSE:-3}
# How often each watcher looks after the other one.
BEAT=${IRIS_BEAT:-20}
trap '' HUP

# Detached from adb. No lock may leak into the new watcher.
spawn() { (nohup $(command -v setsid) sh "$D/iris-watch.sh" $1) </dev/null >/dev/null 2>&1 6>&- 8>&- 9>&- & }

if [ "$1" = start ]; then
    CODE=$2
    TOKEN=$3
    case "$CODE$TOKEN" in *[!0-9a-f]*) exit 2 ;; esac
    [ ${#CODE} -eq 6 ] && [ ${#TOKEN} -eq 32 ] || exit 2
    # Android's shell puts an ordinary kill off until its current "sleep" is over.
    pkill -9 -f '[i]ris-watch.sh [0-9ab]'
    pkill -f '[a]pp.iris.UsbTrial'
    umask 077
    here=$0
    mkdir -p "$D" && cd "$D" || exit 3
    # A new watcher leaves when its lock is taken, so wait until the old ones are really gone.
    for lock in a b session run; do ( exec 3>>$lock.lock; timeout 10 flock 3 3>&3 ); done
    rm -f code token began fails done result phone port
    echo $CODE > code
    echo $TOKEN > token
    [ "$here" = "$D/iris-watch.sh" ] || cat "$here" > iris-watch.sh
    # The owner approved this start inside Iris, so the first session needs no second question.
    [ "$4" != phone ] || { : > phone; : > port; }
    spawn a
    # Android ends what is not detached yet when the connection closes, so leave only once the watcher runs.
    tries=0
    while ( exec 7>>a.lock; flock -n 7 7>&7 ); do
        tries=$((tries + 1))
        [ $tries -le 5 ] || exit 4
        sleep 1
    done
    exit 0
fi

me=$1
case "$me" in a) other=b ;; b) other=a ;; *) exit 2 ;; esac
umask 077
cd "$D" || exit 3
read -r CODE < code && read -r TOKEN < token || exit 3
# Android's shell closes its own files when it starts a program. "8>&8" hands this one over on purpose.
exec 8>>$me.lock
flock -n 8 8>&8 || exit 0

# Never leave the port open after a start from Iris. With USB debugging on, the watchers live on without it.
# Iris reads the answer first.
[ ! -f port ] || { sleep 3; settings put global adb_wifi_enabled 0; rm -f port; } >/dev/null 2>&1 </dev/null 8>&- &

partner() {
    [ -f done ] && return
    if flock -n 6 6>&6; then gone=yes; else gone=; fi 6>>$other.lock
    # Only after the test lock is closed again, or the new watcher would think it is already running.
    [ -z "$gone" ] || spawn $other
}

# The app answers with a fixed code. See TrialStatus.
ask() {
    am broadcast --receiver-foreground --include-stopped-packages -a $P.$1 -n $P/app.iris.TrialStatus \
        --es token $TOKEN 2>/dev/null </dev/null | sed -n 's/.*result=\([0-9]*\).*/\1/p'
}
call_states() { dumpsys telephony.registry 2>/dev/null </dev/null | grep 'mCallState='; }
in_call() { call_states | grep -q 'mCallState=[1-9]'; }
no_call() { ! in_call && call_states | grep -q 'mCallState=0'; }
# Voicemail was switched off on purpose. The other watcher reads this and leaves too.
finish() {
    : > done
    rm -f token
    exit 0
}

# Returns once the phone is idle and the app agrees.
wait_for_idle() {
    quiet=0
    silent=0
    looking=0
    blocked=0
    while [ $quiet -lt 2 ]; do
        if in_call; then
            quiet=0
        else
            case $(ask WATCH) in
                2810) quiet=$((quiet + 1)); silent=0 ;;
                2811 | 2815) quiet=0; silent=0 ;;
                2812) finish ;;
                # The owner is looking at Iris. Wait about twenty seconds for them, then go ahead.
                2814) looking=$((looking + 1)); silent=0; quiet=0; [ $looking -gt 6 ] && quiet=2 ;;
                # Only the owner can help, for example with a permission. Starting would fail, so ask now and then.
                2816) blocked=$((blocked + 1)); silent=0; quiet=0; sleep $BEAT; [ $blocked -le 60 ] || sleep $BEAT ;;
                # The phone may refuse to wake a killed app. The session checks the token itself.
                *) silent=$((silent + 1)); quiet=0; [ $silent -ge 3 ] && no_call && quiet=2 ;;
            esac
        fi
        if [ $quiet -eq 1 ]; then sleep 1; elif [ $quiet -lt 2 ]; then sleep $PAUSE; fi
        partner
    done
}

# Runs one session and returns when it has ended. "am instrument" holds both locks while it lives:
# run.lock tells this watcher the moment it ends, and session.lock keeps the other watcher out even when
# this one is killed.
session() {
    date +%s > began
    : > result
    first=
    [ -f phone ] && first="-e restart yes -e show yes"
    rm -f phone
    exec 5>>run.lock
    flock 5 5>&5
    am instrument -w -e approval SESSION -e ticket $CODE -e token $TOKEN $restart $first $P/app.iris.UsbTrial \
        > result 2>&1 </dev/null 5>&5 8>&- 9>&9 &
    exec 5>&-
    exec 4>>run.lock
    while :; do
        partner
        timeout $BEAT flock 4 4>&4 && break
    done
    exec 4>&-
}

exec 9>>session.lock
# Only one watcher passes here. The wait ends at once when the other one and its session are gone.
until flock -n 9 9>&9; do
    [ -f done ] && exit 0
    partner
    timeout $BEAT flock 9 9>&9 && break
done
[ -f done ] && exit 0

restart=
[ -f began ] && restart="-e restart yes"
while :; do
    if [ -n "$restart" ]; then
        # Stop, a refused start or an approval that never came. All of them are final.
        grep -q 'keep=no' result 2>/dev/null && finish
        failures=0
        streak=0
        [ -s fails ] && read -r failures streak < fails
        [ $(($(date +%s) - $(cat began))) -ge $STEADY ] && failures=0 && streak=0
        # UsbTrial prints this once voicemail is on. The phone closed it then, and starting works.
        [ $failures -gt $CLOSED ] && [ ${streak:-0} -lt $STREAK ] && grep -q 'ready=yes' result 2>/dev/null && failures=$CLOSED
        echo $((failures + 1)) $((${streak:-0} + 1)) > fails
        # Asking at once also tells the app that voicemail is off, during a call too. An app that is still
        # recording answers "wait" and changes nothing.
        case $(ask WATCH) in
            2812) finish ;;
            # A call lost its screen when Iris was killed. Iris itself may not open one from the background.
            2815) am start -f 0x14000000 -n $P/app.iris.Main >/dev/null 2>&1 </dev/null ;;
        esac
        set -- $DELAYS
        [ $failures -lt $# ] || failures=$(($# - 1))
        shift $failures
        left=$1
        while [ $left -gt $BEAT ]; do sleep $BEAT; partner; left=$((left - BEAT)); done
        sleep $left
        wait_for_idle
        # The last look, right before the restart closes Iris.
        while in_call; do
            sleep $PAUSE
            wait_for_idle
        done
    fi
    session
    restart="-e restart yes"
done
# end
