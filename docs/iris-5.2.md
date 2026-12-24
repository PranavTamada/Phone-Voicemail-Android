# Iris Device • access boundary and test guide

For daily use read [personal voicemail](personal-voicemail.md). This page records how the access works. The 0.34 session worked on live calls. The restarts added in 0.35 pass PC and emulator tests only. Real results go in [live results](live-results.md). Earlier one-call releases are described in Git history.

Ordinary Iris has no standalone SIM audio access. See [platform feasibility](standalone-authorization.md) and the [banking risks](banking-compatibility.md) of debugging.

## The session

1. [start-voicemail.ps1](../start-voicemail.ps1) starts self-targeted instrumentation over ADB with a fresh six-digit code. It refuses without the matching installed version, the dialer role and an idle phone.
2. The owner taps **Start voicemail** within three minutes. Iris borrows MODIFY_PHONE_STATE and CAPTURE_AUDIO_OUTPUT one at a time, checks each and gives it back. Only then is the session ready.
3. The session lasts until stop, restart or process death. It holds no permission between calls.
4. Every 8 seconds between calls Iris gives back a permission it does not hold. That is harmless and goes through the `am instrument` process, so a dead one is noticed. The session then ends and the dialer carries on.
5. [iris-watch.sh](../iris-watch.sh) starts it again with the token from the approved start. See the 0.35 entry in [decisions](decisions.md).

## Each call

1. The worker resolves the greeting, takes a fresh call permit and probes the access again.
2. Telecom answers, mute is confirmed, and the route and caller identity are pinned.
3. Each permission is borrowed only for its step. The greeting plays, then one tone. Only verified caller downlink is recorded.
4. A second call saves the verified reply as Incomplete and ends the first call. Anything doubtful about mute, source, route, permission or disclosure discards it.
5. The permit ends. A permission that cannot be confirmed as released ends the whole session.

The screen may be off and the phone locked after the button is tapped. With the optional private lock on, sending still asks for the screen lock.

## Never

No emergency, conference, internet, hidden or blocked callers. No loudspeaker or room microphone. No Internet permission, root, Shizuku or accessibility service.

## What the PC can ask

A receiver guarded by Android's DUMP permission returns fixed status codes to the PC script and the watcher. It accepts stop, which is ignored during a call, and one question from the watchers: may voicemail restart now? The answer can also be that a call lost its screen, and then the watcher opens Iris. The receiver cannot start a session.
