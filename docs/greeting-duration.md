# Greeting duration investigation · 0.28 to 0.29

## Confirmed source limit

In the archived 0.28 Android source, Recorder.java lines 57, 65 and 74–79 try 48 kHz first and expand a single WAV array only until Wave.MAX_BYTES. Wave.java line 9 defines 8 × 1024 × 1024 bytes. The header occupies 44 bytes. Mono PCM16 takes two bytes per sample.

| Rate | Time until the old buffer fills |
| --- | --- |
| 48,000 Hz | 87.381 seconds |
| 44,100 Hz | 95.108 seconds |
| 16,000 Hz | 262.143 seconds |

At 48 kHz the exact calculation is (8,388,608 − 44) ÷ 96,000. This accounts for the reported 1 minute 27 seconds if Android selected 48 kHz. No recording metadata was supplied to confirm the negotiated rate of that particular clip. GreetingAudio.java lines 11 and 45 separately imposed an 8 MiB decoded buffer and a 20 second wall-clock decode deadline.

## Current behavior

Recorder tries mono PCM16 configurations supported for both local input and playback. It checks the initialized rate, channels, encoding, recording state and capture conflicts. PcmRates prefers speech rates and uses process heap headroom to order candidates. The UI estimates before opening and recalculates during capture using the actual rate. Each second consumes twice the rate in bytes, plus authenticated block overhead. PcmFile deducts 16 MiB, five 64 KiB blocks and a conservative overhead allowance. Slow encryption or low space stops the producer and offers any valid portion for review. No older item is deleted to make space.

The separate outgoing greeting bound is the signed frame range of the existing 48 kHz trial writer with ten seconds of headroom, about 12 hours 25 minutes. No caller recording uses this bound. If the test writer, protected access or real route cannot be verified, the greeting remains local. Available recording time cannot guarantee transmission or successful routing. A very long clip may exceed the separate setup or ringing verification budgets.

Microphone recording, decoder output and trim use encrypted staged files. The decoder now times out only on lack of progress. A replacement only changes links after verification and catalog commit. Reconfirm disclosure and neutral use after changing audio. Old single-record WAVs keep the legacy reader. See [measured host results](long-recording.md) and the [device checklist](physical-checklist.md).
