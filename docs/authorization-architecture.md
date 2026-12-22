# Authorization architecture · Iris 0.31

The capability screen explains the current setup. Only the owner of the active call may perform a protected operation. The ordinary package cannot reach protected media. Both package identities, the Keystore alias and catalog format v4 are unchanged.

## Phone-only boundary

No mobile pairing or debug client is registered. Pairing cannot serve as an Iris SIM provider. The supported guide requires no debugging. The optional authorization step is omitted until a supported consumer enrollment action exists. See [0.31 feasibility](phone-only-setup.md). The historical developer test remains separately compiled.

[PhoneChecks](../frontend/main/java/app/iris/features/settings/PhoneChecks.java) exposes no-call checks and cannot initiate instrumentation. Availability, recording policy, storage, device classes and dated failure status come from fresh snapshots. No item in this report grants access. On Device, a missing final cleanup report stays unverified.

## Owners and evidence

| Concern | Source and authority |
| --- | --- |
| Setup and ordinary permissions | [PhoneSetup](../frontend/main/java/app/iris/features/settings/PhoneSetup.java) and Main use Android's role request and ordinary feature prompts. AppLock gates access. The phoneSetupPage integer records progress, including Done or Skip. |
| Display | [Capabilities](../backend/main/java/app/iris/Capabilities.java) samples hardware, role, default clip authentication, storage, selected mode and build-specific status on the library queue. Device changes refresh the visible guide's checks. Copy Diagnostics is explicit and marked sensitive. It includes manufacturer, model, UTC, API, counts, status, minima and fixed reasons. No audio, phone numbers, device names from paired accessories, contact or SIM IDs, codes or raw exceptions. |
| Provider choice | [Providers](../backend/main/java/app/iris/domain/Providers.java) takes candidates explicitly and checks native, public and, only if allowed, trial adapters in that order. A nonempty failure prevents selection. Checks depend on whether the clip accepts replies and whether this is preparation. The result confers no permission and is never saved. |
| Ordinary app | [Ordinary Voicemail](../backend/ordinary/java/app/iris/Voicemail.java) supplies an empty list. Its unavailable action explains the restriction and leaves the call untouched. Carrier visual voicemail is a separate read-only path. |
| Test build | [DeviceChecks](../backend/device/java/app/iris/DeviceChecks.java) implements the trial check. [Voicemail](../backend/device/java/app/iris/Voicemail.java) validates the current permit on Send. [CallPlan](../backend/device/java/app/iris/CallPlan.java) reselects with the exact resolved mode, validates the caller and SIM, exclusions, storage, consent, power, media and available ports. |
| Live media | Calls owns Telecom. CallOutputs tracks endpoints. ActiveMail owns the supervised operation. AndroidTrial binds the adaptive writer and caller-only reader to actual routes. TrialPermit guards separate transmit and capture scopes. The encrypted writer, resolver and domain state machine have no authority to grant Android permissions. |

No reviewed native or public interface meets the complete contract. Those two provider kinds are exercised only with test doubles. A new integration requires documented discovery and eligibility, real delivery and capture adapters, cancellation and cleanup, a caller privacy review and separate hardware acceptance. A new enum value, package presence, API number or positive capability flag alone cannot enable pickup.

## Reading the report

The first applicable setup problem takes precedence. The summary still states the underlying SIM restriction. Missing evidence never permits a live operation.

| Level | Meaning |
| --- | --- |
| UNSUPPORTED | Voice calling or telephony calling hardware is reported absent. Local media can still work. |
| REQUIRES_CONFIGURATION | Required evidence or setup is missing, e.g. role, active voice service, default greeting, disclosure, storage or Device requirements. Correcting it cannot create a provider. |
| PARTIALLY_SUPPORTED | Local calling and library setup can be usable, with no live qualifying integration. |
| DEVELOPER_TEST_ONLY | Device adapter present without a current authorized call trial. |
| REQUIRES_PHYSICAL_VALIDATION | Active trial or a future integration requiring hardware evidence. Session state still does not imply active media permission. |
| NATIVE_INTEGRATION_AVAILABLE | Reserved for verified and currently usable native integration. Unreachable in the shipped packages. |
| FULLY_SUPPORTED | Reserved for verified and currently usable public platform integration. Unreachable in the shipped packages. |

## Trial lifetime

1. The [Windows runner](../tools/iris_trial.py) and handset establish registration, idle status, matching code and explicit owner approval. The instrumented process owns one volatile permit. No-call probes close each scope and end. Live setup releases the probes and waits unplugged for one ring.
2. Calls binds that exact ringing object. A single Send triggers resolution and an optional existing private-lock check. The worker re-probes authority. [TrialPermit.begin](../backend/experimental/java/app/iris/TrialPermit.java) requires the same owner, endpoint, mode and a recheck no older than two seconds. Answer or Decline can cancel pending work. Failure before pickup preserves normal ringing.
3. After pickup the owner requires confirmed mute and a stable call endpoint. Opening each scope checks the **effective** Android grant. A permission may correctly be absent outside that scope. No probe result can substitute for the live check. Greeting playback drains, followed by one tone for reply mode. The track and transmit scope close before verified downlink. No additional narration is injected.
4. Each accepted block requires continuing authority. Only verified progress renews the inactivity watchdog. Silence and speech wait policies are independent of total duration. A clean remote end may finalize verified speech. Takeover stops the worker and waits for verified release before unmuting. Identity uncertainty, invalid routes, lost grants or cleanup failure end the operation. See the [state table](state-machine.md) and [storage policy](database.md).

## Restart and environmental changes

| Event | Persistent data and required checks |
| --- | --- |
| Return to app or recreate activity | Restore guide progress and reload the committed catalog. Refresh checks on the compatibility and summary pages or through Settings. The active process alone can still own a trial. A recreated view cannot recreate one. |
| Process termination | Android may kill a [process without a final callback](https://developer.android.com/guide/components/activities/process-lifecycle). Keep committed data. Only the authenticated recovery protocol may finalize eligible storage. Never infer successful cleanup or resume a call from a report. |
| Screen lock, loss of focus or ordinary pickup | Local playback stops. Active supervised work must stop if ownership or privacy is lost. The expected transition from readiness to the ringing screen is separate. The phone UI still handles ordinary calls. |
| Battery saver, low battery and [Doze](https://developer.android.com/training/monitoring-device-state/doze-standby) | Display power state. No persistent helper, wake-on-boot service or exemption request. Timers use elapsed time. Do not rely on punctual background scheduling. Unverifiable progress or unsafe battery ends a trial. |
| Device reboot | App-private preferences and committed files normally survive. Unlock and check the Keystore, role, grants, hardware and active SIMs again. No running instrumentation, deadline or authority is restored. A new test needs fresh consent and authorization. |
| System or app update | Keep the same package and signing key. Recheck permissions, role, routes, providers and storage after update. Requalify actual firmware before a physical trial. |
| Bluetooth disconnect or reconnection | Losing a route invalidates the pinned plan. A matching accessory name is insufficient to rebind. Check the current Telecom endpoint, actual communication device and audio stream separately. |
| Network handover, VoLTE, Wi-Fi calling or SIM change | Local library needs no network. No transport is presumed compatible. Recheck the account, identity, actual route, source and progress. Abort on lost evidence. An invisible carrier-side change may affect delivery without an observable callback. Verify these cases physically. |

The [verification report](verification.md) distinguishes modeled process loss, fake transport and host checks from an actual reboot, carrier session or leak test.
