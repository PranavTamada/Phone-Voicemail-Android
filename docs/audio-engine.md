# Audio boundaries

## Independent capabilities

The ordinary application does not create a telephony transmitter or downlink recorder. [Android's audio-source documentation](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource#VOICE_DOWNLINK) reserves downlink capture for system components. A default phone role and RECORD_AUDIO cannot establish access. [AudioRouting](https://developer.android.com/reference/android/media/AudioRouting#getPreferredDevice()) distinguishes a preferred device from the actual route. Delivery and room silence need separate human and device measurements.

The [5.2 patch](iris-5.2.md) supplied Trial, Tuning, the Clip cursor and Gate. Only the device APK packages these classes. The test-only virtual port never enters D8.

## Playback and input

The microphone belongs only to owner-initiated greetings outside calls. See the [duration analysis](greeting-duration.md) and [local playback analysis](greeting-preview.md). GreetingPreview and PcmPlayer use a selected local media output. Inbox playback requires a unique private sink.

The Device writer resamples the authenticated source to 48 kHz mono PCM16 in a bounded sliding window. It retains adaptive prefill, timing gaps, underrun checks, queue adjustments and zero-write handling. It checks a real telephony output before any speech. There is one 250 ms tone for reply-enabled clips. A completed counter does not prove receipt.

After the tone drains and TX access is released, the authorized VOICE_DOWNLINK client must initialize at the chosen rate with the exact format and source. PcmRates prefers 16 kHz voice, with 8, 24, 32, 44.1 and 48 kHz candidates based on platform minima. Any actual mismatch fails closed. No recording starts during an ordinary answer or after takeover.

Capture validates both sides of each read. It keeps the first verified samples, including the pre-speech interval. Reply uses 20 ms energy frames and a fixed rolling window. The initial wait defaults to 12 seconds. Eight continuous quiet seconds after speech end the default reply. A half-second tail is retained. Extended, custom and disconnect-only policies are available. See [long recording results](long-recording.md).
