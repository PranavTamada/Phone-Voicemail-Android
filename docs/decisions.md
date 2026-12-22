# Decisions

## 0.31 temporary pairing and banking

Allowing temporary pairing changes the setup constraints. It cannot grant protected media to an installed app. The [other projects reviewed](phone-only-setup.md) require ongoing debug authority or a separate privileged identity, and [ICICI identifies Developer Options as a conflict](https://www.icici.bank.in/developer-option). Preserve ordinary phone-only operation with debugging disabled. Offer foreground diagnostics and explicit recovery. No application inventory, secret collection or settings changes belong in the diagnostic flow.

## Baseline

The checkout began on main at 676320623dac682b71562af7462d078d86533540 with a clean worktree. The original SDK build and ten server regression tests passed. The code already included a default dialer, per-endpoint routing, swipe gestures, theme and motion controls, contact management, visual status previews, a carrier inbox and reminders. Reuse those controls and their Android services. A test-only Gradle dependency resolver leaves the SDK application build intact.

## Local product boundary

The previous speakerphone loop used room playback and a live microphone. Its service hooks, audio asset and configuration were removed. The Android server client, sync, monitor, network permission and network configuration were removed. The separate server directory stays for historical regression tests. An earlier server and any carrier forwarding remain the owner's responsibility. They cannot be turned off by this app update.

## Experimental evidence

The supplied report describes a clear personal greeting in 4.4, a completed unplugged greeting in 4.7.2 and stable buffering in 4.8. Default phone selection did not make the 4.9.2 transmission work. A manually approved Bluetooth session in 5.1 produced a greeting and a 10-second reply on one previously prepared phone. The provided 5.2 notes describe variable replies and local management. These are historical observations. They do not establish distribution readiness, live automation, an inaudible room or accurate first-word timing.

The later Iris-5.2-Integration.zip supplied the Java source patch. It passed an index-only check against the original baseline and conflicted with the updated checkout. The [port](iris-5.2.md) keeps the existing application identity, rule editor, encrypted catalog and call owner. The 0.26 port excluded the developer setup workflow, pinned personal audio and the four-second narration. Version 0.26 excludes virtual endpoints from both APKs. The device package integrates the physical adapters. A per-call confirmation and verified mute are required.

## Product choices

* Keep the dialer operational when storage or experimental capabilities fail. No phone state changes during development.
* Keep new greetings user-defined. Earlier visual statuses and text stay in the original preferences. Device-local schedules follow zone changes. Caller-specific speech and unknown callers stay separate.
* Require explicit neutral-default approval and per-clip disclosure confirmation. A duplicate shares audio. A trim or replacement uses a new blob.
* Superseded for 0.29. The default is eight seconds of silence after speech, configurable separately from the initial wait. Do not impose a duration ceiling on caller audio.
* Keep backups portable with a separate passphrase. Require an empty destination to prevent accidental replacement. Use indefinite retention initially and show manual controls for deletion.
* Keep hardware and privacy validation on a separate release checklist. A local write or successful simulation cannot establish delivery.

## 0.27 developer trial

The physical 0.26 test stopped at the app-level MODIFY_PHONE_STATE check. Both archived APKs registered UsbTrial. The 0.26 APK had no instrumentation and expected protected access before pickup. The [comparison and test guide](iris-5.2.md) records the source limits and exact procedure. The developer variant now verifies scoped OS access after a single explicit approval, while the ordinary application stays isolated. The existing ringing controls and encrypted greeting rules replace the lab's separate screens and fixed media. The protected clipboard report excludes the match code and identifying data. A successful local probe cannot establish delivery or hardware privacy.

## 0.29 audio and authorization

Keep the ordinary APK independent of instrumentation. Protect the actual split in manifest and DEX tests. The [platform study](standalone-authorization.md) records why Developer Options cannot authorize a shared SIM voicemail app. Separate owner-requested local media preview from private inbox and live call paths. Use append-only authenticated PCM blocks, activity-based expiry and a recoverable publication transaction. Only a reviewed greeting may lead to reply recording. The [physical checklist](physical-checklist.md) covers the remaining hardware uncertainty.

## 0.30 phone-only boundary

Preserve manual control, authenticated storage and unlimited caller duration. [Public APIs](android-api-compatibility.md) provide no documented complete shared-APK path on the reviewed devices. Keep a [provider selection policy](authorization-architecture.md) with an empty consumer candidate set. Require a real documented interface and physical validation before enabling an adapter. Do not infer support from Samsung or Pixel branding, a carrier mailbox, API 37 labels, Developer Options, pairing or old reports. Offer the optional launcher guide once, allow direct dial intents immediately, keep local playback independent and require a deliberate export for readable greeting copies.
