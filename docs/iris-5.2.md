# Iris 0.32 • Device test guide

**0.32 physical validation pending.** The owner reported successful 0.28 no-call permission probes and release on realme RMX3750 with Android 15. The earlier Bluetooth call was in 5.1. A fresh Device run is required for every attempt. Ordinary Iris has no standalone SIM audio access. See [platform feasibility](standalone-authorization.md).

This optional laboratory procedure requires a computer. Do not use it as ordinary onboarding on a primary financial phone. See [banking risks](banking-compatibility.md). The [ordinary phone checks](device-compatibility.md) need no debugging or external device and make no claim about live audio.

## 1. Prepare without a call

Use Windows, uv, Android SDK Platform Tools and one already authorized USB phone with Android 14 or newer. End every call first. Instrumentation can restart the dialer. Do not use an emergency or important call for testing. The phone and developer computer must be trusted.

Preserve a verified private backup. Extract the entire device kit and open PowerShell there. Each command runs separately. Stop on an error.

```powershell
uv run --python 3.12 iris_trial.py check
uv run --python 3.12 iris_trial.py install
uv run --python 3.12 iris_trial.py doctor
```

* **check** reads the local APK, validates ZIP entries, checks device code and compares the SHA-256 sidecar. It does not use ADB. Compare the digest with the verification report from a trusted copy.
* **install** is optional for an already updated phone. It asks for INSTALL, verifies USB identity and idle evidence again and uses an in-place update. Stop on signature mismatch. Do not uninstall, clear data or force a downgrade. Only app.iris.device can update the earlier 0.28, 0.29, 0.30 or 0.31 Device installation in place. The ordinary app has a separate package.
* **doctor** checks the installed version code 32, registration, dialer role and package flags. The runner compares the installed base APK SHA-256 with the kit when readable. A mismatch blocks launch. An unconfirmed Android process report alone is inconclusive. The independent Iris session report must say idle before launch. A previous test marked ended can still be finishing. Close the test and wait until idle before reconnecting.
* If needed append `--adb 'D:\Downloads\platform-tools-latest-windows\platform-tools\adb.exe'` to a USB command. The script never changes roles, developer settings or permission grants.

Opening Iris Device from the launcher may show Phone setup. Complete it once or skip it. It never starts instrumentation or an incoming call. Open **Iris Device → Status → Settings → Voicemail controls → Advanced · Device test access**. On **Device readiness**, use **Run readiness check** for local checks. Check ordinary phone, recording and notification access and the default phone role. Stop if required access is missing. The ordinary role and app-level permission flags cannot establish test authorization.

## 2. Configure the greeting once

1. In **Voicemail → Greetings**, create, record outside calls, or import a clip. Use Play greeting and check the selected media output before Play. Include a clear statement that the caller can leave a recorded message after the tone. Explain any relevant time and pause limits.
2. Choose **Review disclosure** and confirm only when the recording notice and required consent are in place. Editing audio resets review and default assignments. No extra voice announcement is added.
3. For a general greeting choose **Set as default** and confirm it is safe for every eligible caller. Use **Set for unsaved callers** for an optional separate public greeting. Save known callers in Iris Contacts. Use **Assign or schedule** for contact, group, time, calendar or SIM rules. Verify the winning greeting with **What will they hear?** for the intended caller, time and SIM.
4. Connect call-capable Bluetooth earbuds. Pause music and video, stop other recording, and keep the phone awake and unlocked. A headset candidate alone cannot establish the actual call route.

## 3. Run the no-call preflight

```powershell
uv run --python 3.12 iris_trial.py preflight
```

Type **CHECK**. Match the six-digit code and the no-call mode on the handset. Select **Authorize no-call check** within 120 seconds. Keep USB connected until **Unplug USB now** appears. Remove all external power within 90 seconds and keep the screen visible. After at least three stable seconds without power, Iris checks the library, recording mode, storage, route candidates and temporary authorization. Each requested permission is checked and released separately. No call can be answered in this mode. No player or recorder is started.

Expect **No-call checks passed. No call was armed.** The session ends deliberately. Check cleanup and the dated report. If verification fails, use **Copy last voicemail failure** or **Copy Diagnostics** and stop. A successful no-call result does not verify the actual SIM, active route, caller receipt, microphone privacy or first-word timing. On closing the test, wait for the instrumented process to finish while idle. Reconnect USB for a fresh trial.

## 4. Authorize exactly one live trial

Both participants must explicitly agree to the test and any recording. Keep other calls idle. Choose one command for the intended route.

```powershell
uv run --python 3.12 iris_trial.py start --route bluetooth
uv run --python 3.12 iris_trial.py start --route earpiece
uv run --python 3.12 iris_trial.py start --route wired
```

Use `--greeting-only` for a matching greeting with replies disabled. Preflight accepts the same route and mode options.

1. Type **ONE TRIAL**, compare the fresh code and mode, and tap **Authorize one trial**. Unplug only when prompted. The PC stops observing at the handoff. Do not reconnect to run doctor while waiting or recording. Reconnecting power ends the test.
2. Wait for **Ready for one incoming test call**, active session Yes and a positive countdown. **DONE**, expired, unavailable, a different code or a missing handset prompt means stop. Released probes while waiting are expected. Iris repeats the checks before answering and verifies actual access during use.
3. Within three minutes have the consenting person call the assigned SIM with caller ID available. The first call consumes the attempt. Keep the call screen in front. Tap **Send to voicemail** once. No extra playback or recording confirmation is required. If the owner's optional private lock is enabled, its Android credential check still applies. Answer and Decline cancel pending work.
4. Iris checks the ringing identity and route, answers via Telecom, requests and verifies microphone mute, and plays the greeting and one 250 ms tone. For recording-enabled greetings the only permitted input is verified caller downlink. The initial wait defaults to 12 seconds. After speech, eight quiet seconds end capture. About 500 ms of trailing silence is kept. There is no reply duration ceiling. In Voicemail controls you can allow 20-second pauses, set a custom silence timeout or record until disconnect. The last option also disables the initial wait timer. Check available storage before long calls.
5. A saved message produces a private notification. Check the inbox and the same contact with one private playback device. Use **Take over** to stop voicemail and return to the same call only after audio release. An unfinished reply is discarded on takeover. If release or identity cannot be verified, Iris ends the call. Use **Stop voicemail** to cancel and end the call. Save now finalizes verified speech. If Android cannot disconnect, end manually.
6. Return to the readiness sheet for detailed status within 90 seconds. Use the clipboard buttons to export only fixed status, reasons and timestamps. The last redacted timeline is kept locally across process restarts. No authorization is restored from it.

If Android denies **MODIFY_PHONE_STATE**, greeting transmission is blocked. If it denies **CAPTURE_AUDIO_OUTPUT** or ordinary recording access, reply capture is blocked. A missing route, muted input, storage failure or unknown identity stops the operation. There is no loudspeaker or room microphone fallback. Android may close the app after cleanup. Every new trial requires another explicit authorization.
