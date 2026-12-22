# Architecture

The source is in two folders that are built into one APK. [backend](../backend/README.md) holds calls, rules, storage, encryption, audio and the voicemail engine. [frontend](../frontend/README.md) holds screens and resources. The build compiles the backend first, without the frontend, and fails if backend code uses Activity, Dialog, View or widget types. The backend reaches screens through small interfaces: CallScreen, MailControl.Progress, GreetingRecorder.Listener and the event methods of MailStore, ContactSync and CarrierInbox. It opens a screen by class name through Screens.

The single Android application keeps its programmatic view hierarchy. Main extends Pages, StatusPage and Base. The five dock destinations share one theme and navigation stack. Feature directories group collaborating view classes without breaking existing package-private helpers.

Calls is the only InCallService. Phone consumes its foreground selection and CallOutputs tracks confirmed endpoints. Each build provides one Voicemail implementation. Iris Device reserves the first ringing Call object and previews its assignment on the library worker. One deliberate Send action revalidates its identity, assignment, permission scopes and route. Only then can Calls answer and hand the same call to ActiveMail. It never reconnects a restored or already active call.

Calls also owns Proximity. It holds a proximity wake lock only while the foreground call is dialing, active or held on the confirmed earpiece. Ringing, any other or unknown output, the end of the call and service shutdown release it. It is never held while MailControl.owns(call) is true, because the Device build treats a dark screen as a reason to stop. MailControl.render re-evaluates it when ownership changes, including after takeover.

When Telecom reports STATE_SELECT_PHONE_ACCOUNT, Phone shows a SIM picker built by SimChoice from the accounts in the call's own extras: [EXTRA_SUGGESTED_PHONE_ACCOUNTS](https://developer.android.com/reference/android/telecom/Call#EXTRA_SUGGESTED_PHONE_ACCOUNTS) (API 29 and later), then the older AVAILABLE_PHONE_ACCOUNTS list. Calls accepts one offered account for the current call and passes setDefault as false, so the system default never changes. Cancelling disconnects the waiting call. Rotation, a call that ends and a changed account list close or rebuild the picker without cancelling. An empty list explains the problem and offers only End call.

Domain code has no Android imports. Time and caller context flow into the resolver. A single background queue serializes catalog writes, migration and file operations. A committed snapshot supplies greeting, inbox and contact views. The platform adapter supplies Keystore keys. Android provider voicemail stays read-only and separate.

The SDK build uses the main and ordinary folders by default. The explicit -Device option uses the main, device and experimental folders for a separate APK. Only that target includes the 5.2 writer, authorized Android adapters and runner. UsbTrial observes power, verifies temporary permissions and owns the instrumentation lifetime. TrialPermit limits it to one call. Voicemail and ActiveMail integrate with the existing Calls and Phone owners. The Windows runner uses only the Python standard library. Synthetic sources live under backend/test and verification. See [device setup](iris-5.2.md).

## Phone-only setup and provider selection

PhoneSetup is a launcher guide rendered inside the existing secure Aurora sheets. The current page, including completion, is independent of the encrypted catalog. Direct dial and share intents do not start the guide. AppLock delivers queued results after unlock. The library queue refreshes the model and verifies greeting files, including before an explicit WAV export to the selected document. The catalog remains v4.

The [authorization architecture](authorization-architecture.md) separates diagnosis, provider selection and effective permissions. Providers is a platform-independent policy. The ordinary build supplies no SIM media adapter. DeviceChecks is an opt-in trial candidate only in the Device build. Neither APK advertises native availability. CallProcessing uses the API 37 reason for presentation only.

## 0.31 on-device diagnostics

[Setup](../backend/main/java/app/iris/domain/Setup.java) preserves saved page indices from 0.30. The former preference page maps to the greeting page, which links to Voicemail controls. Completion still uses value 7. Neither package offers an eligible additional setup step. The guide shows six pages with authorization requirements available on request.

Main owns [PhoneChecks](../frontend/main/java/app/iris/features/settings/PhoneChecks.java). Status and the setup guide open the same secure Aurora sheet. While visible it listens for audio device changes. Pause invalidates callbacks and unregisters the listener. Resume and explicit actions request a fresh snapshot on LocalMail.IO. A generation counter discards superseded results. Preview goes through PrivatePlayback and GreetingPreview, which check the lock, focus and output separately. A positive file check cannot start playback or authorize a call.

A local error stores one fixed category and UTC timestamp in app-private preferences. No exception, clip reference or identity is written there. TrialReport checks the vocabulary of saved stages and reasons again before showing them on this screen. An interrupted report has no verified terminal status. The diagnostic clipboard action is explicit and marks the copy sensitive.

Read the [phone-only decision](phone-only-setup.md), [banking assessment](banking-compatibility.md) and [recovery rules](reboot-recovery.md) before extending enrollment.

## Device test lifecycle

The Windows runner checks USB identity, installation and idle evidence. The device-only TrialStatus receiver requires the Android sender permission DUMP and returns a fixed integer to an ordered, explicit status broadcast. It cannot arm a trial, read a code or control a call. Iris never requests DUMP for itself. The same process owns the receiver, UsbTrial, Main and Calls. UsbTrial.live is volatile and never persisted. The shell observation, handset code and current Telecom call are distinct checks.

The secure readiness sheet uses Readiness on the serial catalog queue. It validates decryptable audio, assignments available at the current time, reply mode, storage and communication device candidates. Only an approved, unplugged instrumented run may probe protected access. The no-call mode terminates after those probes. The live mode can reserve one call without holding an audio privilege between phases.

TrialReport records UTC milestones and fixed reasons on a separate private queue. Only the latest bounded timeline and last failure are retained. These contain no caller, matching code, SIM key, route identifier, greeting contents, waveform or free-form platform error. Previous history is display-only, including after process loss. A missing final line cannot prove cleanup.

The audio worker owns the adaptive stream, caller-only input and encrypted publication. Takeover cancels that worker, waits for both audio releases and permission cleanup, then restores the previous mute state on the same call. Failed verification disconnects safely. A successful commit produces a private, identity-free notification that opens Iris.

## Long audio and feature boundaries

Capabilities snapshots role, current Android audio endpoints, route type, candidate mono buffer minima, heap and storage on demand. The two Voicemail implementations provide separate observations. No data from this screen enters the authorization decision. PcmRates orders candidates. Only the Android clients can validate actual initialization and routing.

Recorder, GreetingAudio and Capture supply PCM to PcmFile.Writer. Four reusable slots bound asynchronous encryption and writes. The catalog queue owns publication. A completed authorized reply has a short encrypted recovery record. The in-memory detector counts samples and keeps a fixed rolling speech history. Capture renews a progress watchdog only with verified live input. The default initial and silence timeouts are user preferences. Until disconnect disables both. No recording duration budget exists.

PrivatePlayback stops the worker on lifecycle changes. PcmPlayer reads a single authenticated block at a time for local media. The owner selects an outside-call output in GreetingPreview. Local inbox playback requires a unique private headset or an earpiece the owner chose for that message. It never uses the loudspeaker. Carrier playback remains separate. Clip reads the same source through a bounded resampling window exclusively in Device. See [storage and recovery](database.md), [audio](audio-engine.md) and [compatibility](device-compatibility.md).
