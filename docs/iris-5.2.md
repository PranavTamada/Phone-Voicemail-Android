# Iris Device • access boundary and test guide

For daily use read [personal voicemail](personal-voicemail.md). This page records how the access works. **The 0.33 session is not yet verified on a physical call.** Real results go in [live results](live-results.md). Earlier one-call releases are described in Git history.

Ordinary Iris has no standalone SIM audio access. See [platform feasibility](standalone-authorization.md) and the [banking risks](banking-compatibility.md) of debugging.

## The session

1. [start-voicemail.ps1](../start-voicemail.ps1) starts self-targeted instrumentation over ADB with a fresh six-digit code. It refuses without the matching installed version, the dialer role and an idle phone.
2. The owner taps **Start voicemail** within three minutes. Iris borrows MODIFY_PHONE_STATE and CAPTURE_AUDIO_OUTPUT one at a time, checks each and gives it back. Only then is the session ready.
3. The session lasts until stop, restart or process death. It holds no permission between calls.

## Each call

1. The worker resolves the greeting, takes a fresh call permit and probes the access again.
2. Telecom answers, mute is confirmed, and the route and caller identity are pinned.
3. Each permission is borrowed only for its step. The greeting plays, then one tone. Only verified caller downlink is recorded.
4. A second call saves the verified reply as Incomplete and ends the first call. Anything doubtful about mute, source, route, permission or disclosure discards it.
5. The permit ends. A permission that cannot be confirmed as released ends the whole session.

The screen may be off and the phone locked after the button is tapped. With the optional private lock on, sending still asks for the screen lock.

## Never

No automatic pickup yet. No emergency, conference, internet, hidden or blocked callers. No loudspeaker or room microphone. No Internet permission, root, Shizuku or accessibility service.

## What the PC can ask

A receiver guarded by Android's DUMP permission returns a fixed status code and accepts one command, stop, which is ignored during a call. It cannot start anything.
