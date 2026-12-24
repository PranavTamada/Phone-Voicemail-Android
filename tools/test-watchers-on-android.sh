#!/system/bin/sh
# Runs both real watchers on Android's own shell with a fake "am", and kills them in turn. Use an emulator:
#   adb push iris-watch.sh tools/test-watchers-on-android.sh /data/local/tmp/watchers/
#   adb shell sh /data/local/tmp/watchers/test-watchers-on-android.sh
# It starts no session, but it replaces the watchers of a real one. Start voicemail again afterwards.
W=/data/local/tmp/watchers
export IRIS_DIR=$W/iris IRIS_BEAT=3 IRIS_PAUSE=1 IRIS_DELAYS="1 1 1 2" PATH=$W/bin:$PATH
mkdir -p $W/bin
cd $W || exit 1
rm -f log live.* stop
cat > bin/am <<'F'
#!/system/bin/sh
W=/data/local/tmp/watchers
case "$1" in
instrument)
    for f in $W/live.*; do p=${f##*.}; [ "$p" != "*" ] && [ -d /proc/$p ] && echo "TWO SESSIONS" >> $W/log; done
    : > $W/live.$$
    while [ ! -f $W/stop ]; do sleep 0.2; done
    rm -f $W/live.$$
    echo keep=no ;;
broadcast)
    for f in $W/live.*; do p=${f##*.}; [ "$p" = "*" ] || [ -d /proc/$p ] || rm -f $f; done
    echo "result=2810" ;;
esac
F
printf '#!/system/bin/sh\necho mCallState=0\n' > bin/dumpsys
chmod 755 bin/am bin/dumpsys
watchers() { pgrep -f 'watchers/iris/iris-watch[.]sh [ab]' | wc -l; }
one() { pgrep -f "watchers/iris/iris-watch[.]sh $1"; }
session() { pgrep -f 'watchers/bin/am instrument' | head -1; }
fail() { echo "FAIL  $1"; cat log 2>/dev/null; touch stop; exit 1; }
start() { sh $W/iris-watch.sh start 123456 0123456789abcdef0123456789abcdef; }
start
sleep 4
[ $(watchers) -eq 2 ] && [ -n "$(session)" ] || fail 'two watchers and a session after the start'
n=0
while [ $n -lt 12 ]; do
    n=$((n + 1))
    case $((n % 4)) in
        0) k=$(session); what=session ;;
        1) k=$(one a); what='watcher a' ;;
        2) k=$(one b); what='watcher b' ;;
        3) k="$(one a) $(session)"; what='watcher a and the session' ;;
    esac
    kill -9 $k
    i=0
    until sleep 0.25; [ $(watchers) -eq 2 ] && [ -n "$(session)" ]; do i=$((i + 1)); [ $i -lt 60 ] || fail "$what did not come back"; done
    sleep 1
done
start
sleep 4
[ $(watchers) -eq 2 ] && [ $(ls live.* | wc -l) -le 2 ] && [ -n "$(session)" ] || fail 'a second start replaces the first'
touch stop
sleep 5
[ $(watchers) -eq 0 ] || fail 'Stop ends both watchers'
grep -q TWO log 2>/dev/null && fail 'two sessions at the same time'
echo "PASS  12 kills, a second start and Stop with two real watchers"
