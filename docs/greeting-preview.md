# Greeting preview investigation · 0.28 to 0.29

## What the old source proves

The draft Play button at Recorder.java line 105 passed the finished in-memory WAV directly to PrivatePlayback. Saved clips took the encrypted Vault.audio path at PrivatePlayback.java line 55. Both reached the same MediaPlayer and in-memory MediaDataSource. The recording header and stored duration were derived from PCM size and sample rate.

* PrivatePlayback.java lines 27–35 and 64 rejected playback unless exactly one recognized private media device existed. An owner with only the phone speaker, or several eligible media endpoints, failed before playback.
* Lines 72–76 set a preferred output and could reject routing callbacks while startup was still settling. Lines 91–105 checked the actual device after 75 ms, paused, sought and checked again immediately on restart. A delayed Bluetooth media route could fail at any of those points.
* Line 49 gave the same headset error for different failures. A Bluetooth **call** candidate in no-call diagnostics does not identify an active media sink. There was no requirement for a developer session or default-dialer status in the preview guard.

The old restrictions are reproducible in source. The reported short clip had no captured route, focus or decoder trace. Its specific failure could have been one of those checks, an inaccessible recording or another playback error. The report alone cannot distinguish them.

## Changes and validation

A draft and a saved clip now share the same authenticated seekable PCM reader. GreetingPreview offers waveform, explicit output, play, pause, resume, seek, elapsed and remaining time. An explicit Play on a displayed phone speaker is permitted outside calls. Choosing a different output stops the old one. This player never selects an in-call endpoint.

PcmPlayer uses a media AudioTrack, requests transient audio focus, queues zeros while waiting up to three seconds for the requested real route, then streams authenticated PCM blocks. It stops on a changed endpoint, focus loss, lock, activity pause or call. It handles playback-head wrap with a 64-bit accumulator. Saved voicemail required one private endpoint until 0.32, which added the earpiece. Since 0.35 the earpiece is the default and the owner can turn Speaker on. See [audio boundaries](audio-engine.md). Android provider messages retain the separate MediaPlayer path. No audio is routed to a speaker as a live voicemail fallback.

The view and host suites exercise a short encrypted clip, byte-exact reads, draft and stored access, preview controls, Bluetooth versus speaker policy, and privacy rejection without a headset. Actual audibility, route timing and interruption behavior require the [physical checklist](physical-checklist.md). If preview fails, note the displayed reason and copy **Advanced audio diagnostics** immediately. It contains device type, format minima and the last local playback status, without contact or audio content.
