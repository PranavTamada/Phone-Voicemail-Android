# Standalone SIM voicemail feasibility · Iris 0.31

**Can a friend install the APK and independently use personalized local SIM voicemail? No.** Ordinary Iris runs on the phone without a developer environment. It cannot deliver a custom greeting and save only the remote party on a carrier SIM call using the public privileges of a shared APK. Keep calls ringing when the user requests an unsupported action. Do not enroll someone in developer testing as an installation step.

The [0.31 follow-up](phone-only-setup.md) covers temporary wireless pairing, revocation and operation with debugging disabled. See the [banking assessment](banking-compatibility.md).

## Decision by configuration

| Configuration | Can the friend do this without a computer? |
| --- | --- |
| Ordinary Iris on Android 10–17, API 29–37, including realme RMX3750 on Android 15 | **Yes for the offline library and ordinary calling. No for personalized SIM voicemail.** The friend can use the [phone guide](device-compatibility.md), create and export greetings, configure rules and manage stored messages. Calling requires an eligible phone and the appropriate role. No supported device was identified for the full local answering workflow in Iris. |
| Ordinary Iris with Developer Options, a default phone role, recording permission, a visible telephony device or a Bluetooth headset | **No.** None supplies the missing protected uplink. Recording a caller also requires a separate protected downlink. Even a greeting-only trial cannot run as an ordinary app. |
| Iris Device, Android 14+ | **No.** Installing the APK alone leaves no instrumented session. A trusted developer computer initiates each supervised attempt. A successful unplugged call would still depend on that setup. Reboot or process loss consumes access. Actual authorization and media are unverified for 0.31. |
| Compatible Pixel or Galaxy using the manufacturer's own phone app | **A separate native feature can work on the phone.** See [models, regions and setup](manufacturer-matrix.md). This does not run Iris's assignments or save to its encrypted inbox. No public interface to connect both directions was identified. |
| Carrier visual mailbox or network voicemail | **Only carrier functionality.** Carrier activation and service govern delivery. A visible mailbox may expose messages after the fact. The carrier controls any greeting and capture on its service. |
| Device with no voice calling, or Android below 10 | **No local SIM path.** The library can run on compatible Android 10+ hardware without voice service. Older platforms are below the app minimum. |

## What Android permits

| Operation | Evidence and consequence |
| --- | --- |
| Manage SIM calls | The [default phone app contract](https://developer.android.com/reference/android/telecom/InCallService) provides the in-call UI and call state. [Call.answer](https://developer.android.com/reference/android/telecom/Call#answer(int)) can answer, but does not return a modem audio stream. Choosing a communications endpoint controls the conversation route. |
| Screen calls | [Call screening](https://developer.android.com/reference/android/telecom/CallScreeningService.CallResponse.Builder) supports actions such as rejection and silencing. It provides no caller PCM or uplink writer. Carrier voicemail remains a separate service. |
| Send a greeting | In [AOSP output policy](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/android17-release/services/audiopolicy/service/AudioPolicyInterfaceImpl.cpp#468), the ordinary telephony TX output branch enforces MODIFY_PHONE_STATE. A preferred sink, a default-dialer selection and advancing playback counters cannot establish permission or delivery. See [AudioRouting](https://developer.android.com/reference/android/media/AudioRouting). |
| Record only the caller | [VOICE_DOWNLINK](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource#VOICE_DOWNLINK) needs CAPTURE_AUDIO_OUTPUT, reserved for system components. RECORD_AUDIO is insufficient. [Android input sharing](https://developer.android.com/media/platform/sharing-audio-input) also explains restrictions during calls. Microphone and playback capture cannot stand in for authenticated caller downlink. |
| System call redirection | [Android 15 AudioManager](https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/android-15.0.0_r1/media/java/android/media/AudioManager.java) marks the call audio redirector paths as system APIs requiring CALL_AUDIO_INTERCEPTION. See the [Android 15 permission declaration](https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/android-15.0.0_r1/core/res/AndroidManifest.xml) and [AOSP role definitions](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml). The system call-streaming role is distinct from the user-selected dialer. Iris has no such integration. |
| Enable Developer Options | [Developer options](https://developer.android.com/studio/debug/dev-options) expose development controls. Enabling the menu alone grants neither protected permission. [UiAutomation](https://developer.android.com/reference/android/app/UiAutomation) is tied to an authorized instrumentation run. A previous success cannot authorize a later call. |

## Versions and OEM evidence

Iris supports local library features from API 29. API 31 adds [communication device queries](https://developer.android.com/reference/android/media/AudioManager#getAvailableCommunicationDevices()) and API 34 adds [Telecom call endpoints](https://developer.android.com/reference/android/telecom/CallEndpoint). Neither grants media access. The isolated test target starts at API 34. The Android 15 reference phone is API 35. Current public SDK documentation and the AOSP policy above reveal no ordinary grant path. The AOSP branch describes reference behavior. It cannot certify a specific vendor build.

A review of [realme support](https://www.realme.com/in/support/faq) found no documented third-party API providing both directions on RMX3750. This is a documentation finding. We did not inspect the phone's firmware. Built-in call recording depends on device, region and operator, as illustrated by [Google Phone support](https://support.google.com/phoneapp/answer/9803950?hl=en). A vendor app having that feature would not grant access to Iris. An OEM would need to document, provision and support an integration covering both directions before distribution could rely on it.

## Evidence on this handset

The owner reports 27.696 seconds of live greeting in 4.4, unplugged adaptive playback under temporary authority in 4.8 and a write result of −4 with only the dialer role in 4.9.2. That result alone cannot identify every vendor-side failure. The owner also reports a live unplugged Bluetooth trial in 5.1 following developer authorization, and both successful permission probes followed by release in the 0.28 no-call session. The latter ended by design. No call was armed. These observations do not prove an ordinary grant, delivery from 0.31, isolated downlink, first-word capture or leak-free routing.

The ordinary package excludes the instrumentation, receiver, protected requests, TX and RX adapters. The separate Device APK retains opt-in testing with a fresh decision on the handset. It still depends on a trusted developer computer for each session. No wireless replacement, persistent authorization, call forwarding, network service, acoustic loop or automatic pickup was added. See the [test guide](iris-5.2.md) and [validation checklist](physical-checklist.md).

## What would make a different answer possible

* Android or a vendor could provide an accessible, documented service with authorization for an app-selected greeting, isolated caller reply, disclosure, cancellation, takeover and retrieval. It would need to expose the required capabilities on the actual firmware. Android 17's [processing reason](https://developer.android.com/reference/android/telecom/Call#getAudioProcessingUseCase()) only describes a call already being processed. See the [API review](android-api-compatibility.md) and [adapter contract](authorization-architecture.md).
* A manufacturer could provision and maintain Iris as an authorized system integration. That changes distribution and device qualification. A signed debug build or an ordinary runtime request cannot confer system privileges.
* If using a manufacturer's own voicemail, a carrier service or a call service whose media the app owns is acceptable, the product boundary changes. None fulfills the requested local Iris workflow on an existing ordinary SIM call.
* [JemRec and AfterBeep](project-comparison.md) remove the separate PC from some configurations through a debugging relationship and a separate privileged process. Requiring debug pairing and service recovery would change the authorization model. Iris ships neither mechanism. The existing USB test is isolated and remains optional.

The 0.31 decision applies to the public surfaces reviewed on 22 December 2026. It is not a universal assertion about future firmware. No new hardware evidence was collected.
