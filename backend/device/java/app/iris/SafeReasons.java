package app.iris;

/** Only fixed policy messages and engine stop codes may leave the secure window. */
final class SafeReasons {
    static String filter(String reason){
        switch(reason){
            case SessionPermit.LENDER_GONE:
            case "Voicemail session resumed":
            case "Kept the part received before the interruption":
            case "Android session connection was lost":
            case "No voicemail session. Start it from the PC.":
            case "Session access changed. Call keeps ringing.":
            case "Stopped by owner":
            case "Stopped from the PC":
            case "This call does not own the active session permit":
            case "This call was prepared for greeting only.":
            case "Voicemail session is not ready":
            case "Voicemail session ready":
            case "Voicemail session started":
            case "Incomplete voicemail saved":
            case "Voicemail is off":
            case "Reply recording is off":
            case "Partial voicemail saved · check storage":
            case "Storage too slow or full":
            case "Storage reserve reached":
            case "Encryption queue full":
            case "Audio stopped · disabled":
            case "A confirmed earpiece or headset is required":
            case "Active communication device changed":
            case "Allow recording access for caller replies.":
            case "Android denied call audio access":
            case "Android denied instrumentation access":
            case "Android did not confirm the call output":
            case "Android did not supply UiAutomation":
            case "Android has not exposed a caller-audio input.":
            case "Android instrumentation or device checks unavailable":
            case "Android must expose exactly one phone-call output.":
            case "Android power state unavailable":
            case "Android revoked test access":
            case "Android test identity lacks CAPTURE_AUDIO_OUTPUT":
            case "Android test identity lacks MODIFY_PHONE_STATE":
            case "Another call arrived":
            case "Another recording is active":
            case "Another recording is active.":
            case "Audio is unavailable":
            case "Audio stopped · accepted":
            case "Audio stopped · accessLost":
            case "Audio stopped · alreadyUsed":
            case "Audio stopped · badBuffer":
            case "Audio stopped · badCursor":
            case "Audio stopped · badOrigin":
            case "Audio stopped · badResize":
            case "Audio stopped · beep":
            case "Audio stopped · beepFrames":
            case "Audio stopped · bufferGrows":
            case "Audio stopped · bufferMs":
            case "Audio stopped · bufferShrinks":
            case "Audio stopped · callChanged":
            case "Audio stopped · callerFinished":
            case "Audio stopped · capacityFrames":
            case "Audio stopped · clipClosed":
            case "Audio stopped · clipLength":
            case "Audio stopped · consentMissing":
            case "Audio stopped · counterReset":
            case "Audio stopped · durationMs":
            case "Audio stopped · earpieceChanged":
            case "Audio stopped · emptyPolls":
            case "Audio stopped · expired":
            case "Audio stopped · finalFrames":
            case "Audio stopped · firstUnderMs":
            case "Audio stopped · greeting":
            case "Audio stopped · greetingChanged":
            case "Audio stopped · greetingPlayed":
            case "Audio stopped · headDelta":
            case "Audio stopped · ineligible":
            case "Audio stopped · initialFrames":
            case "Audio stopped · invalidHead":
            case "Audio stopped · lastUnderMs":
            case "Audio stopped · leftScreen":
            case "Audio stopped · matchedChecks":
            case "Audio stopped · maxGuardMs":
            case "Audio stopped · maxPollMs":
            case "Audio stopped · maxRefillFrames":
            case "Audio stopped · maxWriteMs":
            case "Audio stopped · micOpened":
            case "Audio stopped · minAheadFrames":
            case "Audio stopped · minBytes":
            case "Audio stopped · noProgress":
            case "Audio stopped · noUniqueTX":
            case "Audio stopped · opening":
            case "Audio stopped · peakFrames":
            case "Audio stopped · phase":
            case "Audio stopped · playStopped":
            case "Audio stopped · played":
            case "Audio stopped · powerChanged":
            case "Audio stopped · preFrames":
            case "Audio stopped · preference":
            case "Audio stopped · preferenceFailed":
            case "Audio stopped · preferenceMs":
            case "Audio stopped · queued":
            case "Audio stopped · recording":
            case "Audio stopped · released":
            case "Audio stopped · requestedFrames":
            case "Audio stopped · resizeUnsupported":
            case "Audio stopped · routeChanged":
            case "Audio stopped · routeId":
            case "Audio stopped · routePrefill":
            case "Audio stopped · routeType":
            case "Audio stopped · saving":
            case "Audio stopped · sessionChanged":
            case "Audio stopped · setup":
            case "Audio stopped · shortPrefill":
            case "Audio stopped · shortWindow":
            case "Audio stopped · stalled":
            case "Audio stopped · stopped":
            case "Audio stopped · stream":
            case "Audio stopped · streamBudgetMs":
            case "Audio stopped · streamChecks":
            case "Audio stopped · streamMs":
            case "Audio stopped · targetId":
            case "Audio stopped · timeout":
            case "Audio stopped · trackInit":
            case "Audio stopped · trialFrames":
            case "Audio stopped · txBuild":
            case "Audio stopped · txFrames":
            case "Audio stopped · txMs":
            case "Audio stopped · txWrite":
            case "Audio stopped · underDelta":
            case "Audio stopped · underEnd":
            case "Audio stopped · underPolls":
            case "Audio stopped · underPre":
            case "Audio stopped · underStart":
            case "Audio stopped · underrunCounterReset":
            case "Audio stopped · underrunCounterUnavailable":
            case "Audio stopped · unsafeEnd":
            case "Audio stopped · unstableBuffer":
            case "Audio stopped · unstableRoute":
            case "Audio stopped · verifyRoute":
            case "Audio stopped · voiceFrames":
            case "Audio stopped · voicePlayedMs":
            case "Audio stopped · voiceQueuedMs":
            case "Audio stopped · writeError":
            case "Audio stopped · writeFailed":
            case "Audio stopped · zeroWrites":
            case "Automatic voicemail does not run while app lock is on":
            case "Automatic voicemail needs a greeting that explains recording":
            case "Automatic voicemail was turned off":
            case "Available with reply":
            case "Battery too low or unavailable":
            case "Beep completed":
            case "Bound ringing call expired":
            case "CAPTURE_AUDIO_OUTPUT denied by Android":
            case "Calendar rules could not be checked":
            case "Call arrived outside the prepared window":
            case "Call audio deadline expired":
            case "Call changed":
            case "Call could not be answered":
            case "Call could not be connected":
            case "Call ended":
            case "Call ended before pickup":
            case "Call endpoint differs from the requested test route":
            case "Call identity, account or endpoint changed":
            case "Call is no longer active":
            case "Call is no longer available":
            case "Call notifications are disabled":
            case "Call or audio access changed":
            case "Call route does not match the trial. Call keeps ringing.":
            case "Call screen closed":
            case "Call screen lost focus":
            case "Caller access active":
            case "Caller audio unavailable · rxDeviceUnknown":
            case "Caller audio unavailable · rxEnd":
            case "Caller audio unavailable · rxFormat":
            case "Caller audio unavailable · rxFrames":
            case "Caller audio unavailable · rxInactive":
            case "Caller audio unavailable · rxInit":
            case "Caller audio unavailable · rxMinimum":
            case "Caller audio unavailable · rxNonzero":
            case "Caller audio unavailable · rxNotReady":
            case "Caller audio unavailable · rxPeak":
            case "Caller audio unavailable · rxReadError":
            case "Caller audio unavailable · rxRms":
            case "Caller audio unavailable · rxRouteLost":
            case "Caller audio unavailable · rxSilenced":
            case "Caller audio unavailable · rxStalled":
            case "Caller audio unavailable · rxUnverified":
            case "Caller audio unavailable · rxWrongDevice":
            case "Caller audio unavailable · rxWrongSource":
            case "Caller identity, SIM or call type is not eligible":
            case "Cancelled by owner":
            case "Cancelled during checks":
            case "Check the phone battery before testing.":
            case "Check voicemail storage, calendar and phone access.":
            case "Communication devices unavailable":
            case "Confirm the recording notice or select greeting only.":
            case "Contact changed. Answer or decline normally.":
            case "Could not verify phone access":
            case "Could not verify the muted call route":
            case "Disabled, damaged or silent":
            case "Disclosure pending":
            case "Disconnect power before the test.":
            case "Encrypted library check timed out":
            case "Encrypted library could not be opened":
            case "First authorized frame":
            case "First call was not a single ring":
            case "First speech detected":
            case "Greeting access active":
            case "Greeting audio missing or authentication failed":
            case "Greeting changed before pickup":
            case "Greeting completed":
            case "Greeting finished":
            case "Greeting only":
            case "Greeting probe passed and closed":
            case "Greeting, recording mode, output candidate and storage checked":
            case "Incoming call bound":
            case "Instrumentation destroyed":
            case "Instrumentation ended":
            case "Live caller authorization verified":
            case "Live greeting authorization provider unavailable":
            case "Live greeting authorization verified":
            case "Live reply authorization provider unavailable":
            case "MODIFY_PHONE_STATE denied by Android":
            case "Microphone mute was lost":
            case "More than one contact matches this number.":
            case "No Bluetooth call headset available":
            case "No USB instrumentation session. Run the Iris test runner while idle.":
            case "No USB power detected at startup":
            case "No audible greeting matches this recording mode":
            case "No current assignment or usable default. Choose Set as default.":
            case "No earpiece available":
            case "No eligible reply greeting":
            case "No matching assignment. Set a default greeting.":
            // Written by 0.32. Kept so its saved report still reads.
            case "No matching assignment. Set a neutral default in Greetings.":
            case "No verified speech to save":
            case "No wired call headset available":
            case "No-call checks passed. No call was armed.":
            case "No-call instrumentation started":
            case "Notification unavailable. Reply remains saved":
            case "One-call instrumentation started":
            case "Ordinary answer or decline selected":
            case "Owner approval timed out":
            case "Owner authorized setup":
            case "Pause media first":
            case "Pause other media first.":
            case "Permission recheck passed. Answer requested":
            case "Phone access changed":
            case "Phone locked":
            case "Phone must be idle":
            case "Phone service closed":
            case "Playing greeting":
            case "Playing tone":
            case "Power changed during authorization":
            case "Power disconnected for three seconds":
            case "Power reconnected":
            case "Private library unavailable":
            case "Private storage or recording verification failed":
            case "READ_PHONE_NUMBERS missing":
            case "READ_PHONE_STATE missing":
            case "Readiness paused while waiting for Telecom":
            case "Recorder ready":
            case "Recording completed":
            case "Recording reply":
            case "Reply probe passed and closed":
            case "Review the greeting recording disclosure":
            case "Ringing call changed":
            case "Ringing screen, route or identity changed":
            case "Screen locked or switched off":
            case "Select Iris Device as the default phone app.":
            case "Voicemail plays your greeting and records a reply with consent.":
            case "Send to voicemail":
            case "Session expired or greeting mode changed":
            case "Session unavailable":
            case "Setup screen closed":
            case "Start with USB connected":
            case "Storage is too low for a reply.":
            case "Suspected spam is excluded by settings":
            case "Take over":
            case "Takeover complete":
            case "Takeover could not restore call audio":
            case "Takeover could not verify audio release or route":
            case "Takeover timed out waiting for audio release":
            case "No temporary access used":
            case "Release could not be verified":
            case "Temporary access released and checked":
            case "Test interrupted before completion":
            case "Test access changed. Call keeps ringing.":
            case "The SIM could not be verified.":
            case "The greeting is too short.":
            case "The phone does not support this greeting format.":
            case "The phone does not support this recording format.":
            case "The selected greeting is silent.":
            case "This call does not own the active test session":
            case "This call is not eligible.":
            case "This trial is for greeting only.":
            case "Trial mode differs from the selected greeting. Check reply settings.":
            case "USB authorization is incomplete":
            case "Unable to connect voicemail":
            case "Unable to verify device state":
            case "Unlock first. The call is still ringing.":
            case "Unlock the phone":
            case "Unlock the phone first.":
            case "Unplug or setup check timed out":
            case "Unsaved caller voicemail is disabled":
            case "Using existing authorization":
            case "Voicemail access was interrupted":
            case "Voicemail interrupted. Check phone access.":
            case "Voicemail locked":
            case "Voicemail request expired":
            case "Voicemail saved":
            case "Voicemail stopped":
            case "Waiting for a confirmed earpiece or headset":
            case "Waiting for incoming call expired":
            case "Waiting for one incoming call":
                return reason;
            default:return "Unknown internal event withheld for privacy";
        }
    }
}
