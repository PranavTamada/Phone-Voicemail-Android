# Audio boundaries

## Independent capabilities

The ordinary application does not create a telephony transmitter or downlink recorder. [Android's audio-source documentation](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource#VOICE_DOWNLINK) reserves downlink capture for system components. A default phone role and RECORD_AUDIO cannot establish access. [AudioRouting](https://developer.android.com/reference/android/media/AudioRouting#getPreferredDevice()) distinguishes a preferred device from the actual route. Delivery and room silence need separate human and device measurements.

The [5.2 patch](iris-5.2.md) supplied Trial, Tuning, the Clip cursor and Gate. Only the device APK packages these classes. The test-only virtual port never enters D8.

## Playback and input

The microphone belongs only to owner-initiated greetings outside calls. See the [duration analysis](greeting-duration.md) and [local playback analysis](greeting-preview.md). GreetingPreview and PcmPlayer use a selected local media output. Inbox playback uses the only connected private headset, otherwise the earpiece, without a question. The owner's Speaker button moves it to the loudspeaker and is remembered. A headset connected after that visit stays private until Speaker is pressed again.

An inbox message plays on the loudspeaker only while the owner has Speaker on. It is never a fallback, and turning Speaker off stops it at once. None of this touches live calls or voicemail in progress, which never use the loudspeaker. The earpiece path requests the earpiece device and uses the voice communication usage, whose ordinary default is the earpiece, not the loudspeaker. The player still writes only silence until Android reports the exact earpiece as the actual route. It stops on any route change, lock, call or loss of focus. If a phone refuses to route local audio to its earpiece, playback fails with a message instead of moving to another output. Which phones refuse is unknown.

[Loudness](../backend/main/java/app/iris/core/audio/Loudness.java) raises quiet messages during playback. It measures the speech level in at most 48 short parts of the recording and applies one gain, at most 18 dB. Loud recordings pass unchanged. Where the raised sound would exceed 29000 of 32767, the gain glides down over the 10 ms before the peak and recovers at 6 dB in 300 ms, so nothing is clipped. Line noise rises with the voice. The stored file, exports and greeting previews are not changed. Messages from the carrier's mailbox use Android's player and are not raised.

The Device writer resamples the authenticated source to 48 kHz mono PCM16 in a bounded sliding window. It retains adaptive prefill, timing gaps, underrun checks, queue adjustments and zero-write handling. It checks a real telephony output before any speech. There is one 250 ms tone for reply-enabled clips. A completed counter does not prove receipt.

After the tone drains and TX access is released, the authorized VOICE_DOWNLINK client must initialize at the chosen rate with the exact format and source. PcmRates prefers 16 kHz voice, with 8, 24, 32, 44.1 and 48 kHz candidates based on platform minima. Any actual mismatch fails closed. No recording starts during an ordinary answer or after takeover.

Capture validates both sides of each read. It keeps the first verified samples, including the pre-speech interval. Reply uses 20 ms energy frames and a fixed rolling window. The initial wait defaults to 12 seconds. Eight continuous quiet seconds after speech end the default reply. A half-second tail is retained. Extended, custom and disconnect-only policies are available. See [long recording results](long-recording.md).

## Speech and silence detection

The detector in [Reply](../backend/main/java/app/iris/core/audio/Reply.java) answers two questions: has the caller said anything, and has the caller stopped? Until 0.31 fixed levels answered both (RMS 200 to start, 145 to continue, out of 32767). At 16 kHz that lost a steady caller at RMS 190 even in until-disconnect mode, and line noise at RMS 150 kept a five-second message running for ten minutes.

**Before speech** the line noise is unknown, so a fixed level still decides. 240 ms at RMS 170 or more within 1.2 seconds counts as speech. This sits between the two measured cases: 150 is noise, 190 is a quiet caller. Shorter clicks do not count. If nothing qualifies, nothing is saved, whichever silence setting is used.

**After speech** the level is relative to the line:

1. Keep the RMS of the last three seconds, 150 frames.
2. The noise floor is their 20th percentile. Gaps between words reveal it. Single lost packets, which arrive as zeros, do not pull it down.
3. The floor may not exceed 0.4 of the loudest lasting level heard. Without this cap a steady voice would become its own noise floor and be cut.
4. A frame is sound at 1.6 times the floor, about 4 dB above it, and never below RMS 90. Anything else is quiet.
5. The floor needs a few seconds to rise when noise follows speech. The quiet timer then also counts the frames already heard below the new level, so the silence setting is still measured from the last word.

One sound frame restarts the timer, so pauses shorter than the setting never end a reply. The cost per frame is sorting 150 numbers. Memory is fixed and there is no length limit.

Trade-offs:

* Steady noise at RMS 170 or more from the first moment looks the same as a quiet caller. It is saved, and automatic mode keeps recording until disconnect. The old limit was 200. Losing a real message was judged worse than saving a noisy one.
* A caller below RMS 170 throughout is still discarded.
* A voice less than about 4 dB above steady noise counts as silence once speech has been heard. Until disconnect ignores the timer and keeps everything.
* Noise that changes a lot, such as a television or a crowd, still looks like speech and keeps the reply open.
* Repeated clicks above the threshold restart the timer, as before.

NoiseTest covers these cases with synthetic levels. The numbers come from generated signals and have not been checked on a real phone line.
