# Iris Device session transitions

## Session and call permits

UsbTrial owns one volatile SessionPermit in the instrumented process. Each answered call takes a fresh CallPermit from it. The ordinary APK omits these classes. Stored messages and previous reports never establish authorization.

| Session | Guard and next state |
| --- | --- |
| APPROVAL | Check the PC code and the owner's tap on an idle phone within three minutes. |
| CHECKING | Probe each named permission separately and verify release. |
| READY | Serve any number of calls. Hold no permission between them. Losing the phone role, phone access, the Android connection or a verified release ends the session. |
| ENDED | Stop from the PC or phone, or a failure. A restart or process death also ends it. The watcher, a tap in Iris or the PC can start another. |

| Call permit | Guard and next state |
| --- | --- |
| ARMED | Created for one endpoint and reply mode after a deliberate Send. |
| BOUND | Reserve that ringing object for 60 seconds and probe the access again. |
| RUNNING | A matching call, mode, route and a recheck no older than two seconds. Only progress on the live caller stream renews a 30-second watchdog. One greeting scope and one optional reply scope. |
| DONE | Release and verify. No reuse. The session stays ready unless release could not be verified. |

## Call flow

TrialReport names the observable stages below. Session serializes audio events using the Telecom session ID and an independent per-call token. Only Calls.answerForMail can answer a ringing call once.

| Stage | Trigger or guard |
| --- | --- |
| IDLE | Await an incoming call. |
| RINGING | Hold the incoming Call object. Preview rules on the worker without playback or capture. |
| VALIDATING | One Send checks presentation, SIM, block and emergency exclusions, consent, encrypted audio, storage, endpoint and fresh authorization. Ordinary Answer or Decline wins while pending. |
| ANSWERING_FOR_VOICEMAIL | Require the same call and fresh validation. The screen may be off or locked. Claim and answer through Telecom. |
| SECURING_AUDIO_ROUTE | Request mute automatically. Require both mute signals, an active call and a matching stable communication device. |
| PLAYING_GREETING | Acquire greeting access. Check the actual telephony sink before speech and continuously during adaptive streaming. Greeting-only trials omit the tone and reply. |
| PLAYING_BEEP | Submit one 250 ms tone. Wait for drain and close the track. Drop greeting access. |
| RECORDING_REPLY | Acquire caller access and validate VOICE_DOWNLINK, actual recording source, unsilenced client and stable telephony route. Discard unverified or interrupted blocks. |
| FINALIZING | Release capture and temporary access before final publication. Save verified speech, including valid partial speech after a clean remote end. Empty input produces no message. |
| COMPLETED | Publish one encrypted inbox record and notify after commit. Disconnect the voicemail call if still present. |
| TAKEOVER | Signal worker stop. Discard an unfinished reply. Wait for audio and permission release. Restore prior mute only on the same safe active call. Timeout or unverifiable release fails closed. |
| SECOND CALL | During a reply, save the verified blocks marked Incomplete, end the first call and let the second ring. Before the reply, save nothing. |
| CANCELLED | Owner cancellation, ordinary answer or decline and invalidation before pickup cannot create a voicemail. |
| FAILED | Refuse before pickup. After pickup stop audio and request disconnect on unsafe evidence. |
| DISCONNECTED | End greeting immediately. A verified, single remote hangup during reply can proceed to finalization without reading further audio. |

There is no autonomous pickup, room audio capture or speaker rerouting. The domain model preserves additional host-only transition coverage. Monitoring is unavailable in both applications.
