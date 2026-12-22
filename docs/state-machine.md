# Iris Device session transitions

## One-use developer authorization

UsbTrial owns one volatile TrialPermit in the instrumented process. The ordinary APK omits both classes. The activity, Telecom service and worker refer to the same Call object. Stored messages and previous reports never establish authorization.

| Permit | Guard and next state |
| --- | --- |
| APPROVAL | Check the PC code, requested mode, explicit approval and idle handset within 120 seconds. |
| UNPLUG | Allow 90 seconds, including three seconds of stable external power loss. |
| CHECKING | Check the library and route candidates. Probe each requested named permission separately and verify release. A no-call test goes straight to DONE. |
| ARMED | Wait up to three minutes without held privilege or audio. Pausing the readiness window cannot initiate voicemail. |
| BOUND | Reserve only the first ringing object for 60 seconds. A deliberate Send starts a 20-second validation budget. |
| RUNNING | A matching call, mode, route and just-completed recheck are mandatory. The greeting budget covers the clip plus setup margin. Only progress on the live authorized caller stream renews a 30-second watchdog. Only one greeting scope and one optional reply scope can open. |
| DONE | Clear ownership. Release and verify temporary identity. Keep the protected report briefly. Android may stop the process after calls are idle. No resume or reuse. |

Screen-off, power reconnection after unplug, lost permissions, a competing call and failed cleanup consume the attempt. A recorded probe is historical. Live owner, provider and effective grant checks remain mandatory.

## Call flow

TrialReport names the observable stages below. Session serializes audio events using the Telecom session ID and an independent per-call token. Only Calls.answerForMail can answer a ringing call once.

| Stage | Trigger or guard |
| --- | --- |
| IDLE | Await a permitted test. |
| RINGING | Hold the incoming Call object. Preview rules on the worker without playback or capture. |
| VALIDATING | One Send checks presentation, SIM, block and emergency exclusions, consent, encrypted audio, storage, endpoint, focus and fresh authorization. Ordinary Answer or Decline wins while pending. |
| ANSWERING_FOR_VOICEMAIL | Require the same foreground call and fresh validation. Claim and answer through Telecom. |
| SECURING_AUDIO_ROUTE | Request mute automatically. Require both mute signals, an active call and a matching stable communication device. |
| PLAYING_GREETING | Acquire greeting access. Check the actual telephony sink before speech and continuously during adaptive streaming. Greeting-only trials omit the tone and reply. |
| PLAYING_BEEP | Submit one 250 ms tone. Wait for drain and close the track. Drop greeting access. |
| RECORDING_REPLY | Acquire caller access and validate VOICE_DOWNLINK, actual recording source, unsilenced client and stable telephony route. Discard unverified or interrupted blocks. |
| FINALIZING | Release capture and temporary access before final publication. Save verified speech, including valid partial speech after a clean remote end. Empty input produces no message. |
| COMPLETED | Publish one encrypted inbox record and notify after commit. Disconnect the voicemail call if still present. |
| TAKEOVER | Signal worker stop. Discard an unfinished reply. Wait for audio and permission release. Restore prior mute only on the same safe active call. Timeout or unverifiable release fails closed. |
| CANCELLED | Owner cancellation, ordinary answer or decline and invalidation before pickup cannot create a voicemail. |
| FAILED | Refuse before pickup. After pickup stop audio and request disconnect on unsafe evidence. |
| DISCONNECTED | End greeting immediately. A verified, single remote hangup during reply can proceed to finalization without reading further audio. |

There is no autonomous pickup, room audio capture or speaker rerouting. The domain model preserves additional host-only transition coverage. Monitoring is unavailable in both applications.
