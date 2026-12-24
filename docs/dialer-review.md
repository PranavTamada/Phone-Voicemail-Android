# Dialer review · Iris 0.32

Reviewed 22 December 2026 from the source, the automated tests and public documentation.

**No part of 0.31 or 0.32 has been tested on a phone.** This review uses three kinds of evidence and names the one it relies on:

* **Code**: the behavior is written in the source. It may still fail on a real device.
* **Test**: an automated test on a PC passes. Robolectric imitates Android and has no radio, sensor, Bluetooth or real Keystore.
* **Phone**: someone observed it on a handset. For 0.31 and 0.32 there are no such observations. Older owner reports (0.28 and earlier, one realme RMX3750) are in [verification](verification.md).

"Iris" means the ordinary app unless Iris Device is named.

## 1. What is genuinely impressive

| Strength | Where to look | Evidence |
| --- | --- | --- |
| **Encrypted streaming storage.** Audio is sealed in small AES-GCM blocks bound to their recording and position. Long recordings can be played, searched and trimmed without loading them into memory. | [PcmFile](../backend/main/java/app/iris/data/PcmFile.java), [Sealed](../backend/main/java/app/iris/core/security/Sealed.java), [Vault](../backend/main/java/app/iris/data/Vault.java) | Test: LongAudio handles one hour under a 32 MiB heap. RecoveryTest covers damage, wrong keys, low storage and interrupted saves. |
| **Greeting rules that explain themselves.** Contact, group, time, calendar and SIM rules resolve in a fixed order. "What will they hear?" shows the winner and the next change. | [Resolver](../backend/main/java/app/iris/domain/Resolver.java), [MatchPreview](../frontend/main/java/app/iris/features/schedules/MatchPreview.java) | Test: priority, ties, overnight windows and daylight saving. Without live SIM voicemail, **no caller hears these greetings in the ordinary app.** |
| **Careful call ownership.** One class owns the calls. Answer and Decline take priority over voicemail work. Audio outputs count as selected only after Android confirms them, including two Bluetooth devices with the same name. | [Calls](../backend/main/java/app/iris/Calls.java), [CallOutputs](../backend/main/java/app/iris/CallOutputs.java), [SimChoice](../backend/main/java/app/iris/SimChoice.java), [Proximity](../backend/main/java/app/iris/Proximity.java) | Test: simulated Telecom only. |
| **A visual identity of its own.** Theme, dock and motion are drawn without a UI framework. Motion has several levels and can be turned off. | [Aurora](../frontend/main/java/app/iris/Aurora.java), [GlassDock](../frontend/main/java/app/iris/GlassDock.java), [IrisMotion](../frontend/main/java/app/iris/IrisMotion.java) | Code and synthetic renders. Frame rate on a phone is unknown. |
| **Real accessibility work.** The ringing circle also offers Answer, Decline, Message and Voicemail as named actions and as a list. Many controls have labels, 48 dp targets and live status announcements. | [Phone](../frontend/main/java/app/iris/Phone.java), [Base](../frontend/main/java/app/iris/Base.java), [PhoneChecks](../frontend/main/java/app/iris/features/settings/PhoneChecks.java) | Code. No TalkBack session has been recorded. |
| **Privacy enforced by the package.** Ordinary Iris has no Internet permission, Iris Device uses it only for this phone's own address, Android backup is off and the main screens block screenshots. | [Manifest](../frontend/AndroidManifest.xml), [Main](../frontend/main/java/app/iris/Main.java) | Code, and confirmed in the built APK. |
| **Unusual test depth for a project this size.** Failure paths such as lost routes, expired permission and broken files are tested as well as success. | [Host tests](../backend/test/java/app/iris), [view tests](../verification) | Test: see [verification](verification.md). |
| **A clean split between two APKs.** Protected audio code is only in Iris Device. | [build.ps1](../build.ps1), [ordinary](../backend/ordinary), [device](../backend/device), [LabChecks](../verification/LabChecks.java) | Test: package and DEX checks on both builds. |

## 2. Comparison

Fossify Phone is the open-source dialer used here. **NV** means not verified: we found no primary source that settles it. It does not mean the feature is missing. None of these apps was run for this review. Availability of Google and Samsung features depends on phone, country and carrier.

| Area | Iris 0.32 | Google Phone | Samsung Phone | Fossify Phone |
| --- | --- | --- | --- | --- |
| Basic calls, hold, swap, merge, keypad tones | Code and simulated tests | Long-established product, not run here | Long-established product, not run here | In use publicly, details NV |
| Dual SIM | Picker before and during dialing | NV | NV | [Yes][fossify], including the [in-call picker][fossify-call] |
| Screen off at the ear | Added in 0.32, simulated tests | NV | NV | [Yes][fossify-call] |
| Voicemail | Reads carrier voicemail that Android shares. Own encrypted library. **Cannot answer SIM calls** | [Visual voicemail][g-vvm] with some carriers. [Take a Message][g-message] records missed or declined calls on the phone, on supported Pixels | Direct Voicemail, [reported by press][s-direct], NV | NV |
| Call screening | None | [Call Screen][g-screen] on supported phones and countries | Reported for [One UI 8.5][s-screen], NV | NV |
| Spam and scam protection | Android's block list and local hints only | [Scam Detection][g-scam], off by default. [Fake call detection][g-fake] | NV | [Number blocking][fossify] |
| Call recording | None | [Yes][g-record], limited by phone and region, with a spoken notice | [Yes][s-record] on supported One UI 7 or later phones, with a notice | NV |
| Real-time text (RTT) | None | [Android documents a Phone app setting][rtt], device and carrier limits apply | NV | NV |
| Internet permission | None | NV | Transcripts need [an account and Internet][s-record] | [None][fossify-manifest] |
| Source | In a repository, **but without a license** | Closed | Closed | [GPL-3.0][fossify] |

[g-vvm]: https://support.google.com/phoneapp/answer/2811844
[g-message]: https://support.google.com/phoneapp/answer/16515613
[g-screen]: https://support.google.com/phoneapp/answer/9118387
[g-record]: https://support.google.com/phoneapp/answer/9803950
[g-scam]: https://blog.google/security/staying-one-step-ahead-strengthening-androids-lead-in-scam-protection/
[g-fake]: https://blog.google/security/android-fake-call-detection/
[s-record]: https://www.samsung.com/us/support/answer/ANS10004613
[s-screen]: https://www.androidauthority.com/one-ui-8-5-automatic-call-screening-3599737
[s-direct]: https://www.androidauthority.com/samsung-one-ui-8-5-direct-voicemail-3639084
[rtt]: https://support.google.com/accessibility/android/answer/9042284
[fossify]: https://github.com/FossifyOrg/Phone
[fossify-call]: https://github.com/FossifyOrg/Phone/blob/main/app/src/main/kotlin/org/fossify/phone/activities/CallActivity.kt
[fossify-manifest]: https://github.com/FossifyOrg/Phone/blob/main/app/src/main/AndroidManifest.xml

Source quality: the Google help, Samsung recording and Fossify pages were read directly. The two Google blog posts and both Android Authority articles were seen only as search summaries, so confirm them before quoting them. The Play Store listing for Google Phone could not be read.

## 3. Better, equal and behind

**Better**

* Greeting rules by contact, group, calendar, time and SIM, with an explanation of the result. We found nothing like this in the documentation we read for the other three.
* An encrypted local library with verified files, portable backup and explicit export.
* Stronger network privacy than features that need an account. Fossify also has no Internet permission, so this is not unique.

**Equal, on paper only**

* The core call controls, Bluetooth output choice, proximity and SIM selection have the same basic scope as Fossify. Fossify has real users and releases behind it. Iris has simulated tests.

**Behind**

* **Voicemail that answers the phone.** Take a Message already does on supported Pixels what people will expect from a "voicemail app". It has access that a normal app cannot get.
* Spam identification, call screening, call recording and real-time text.
* Proven reliability across phones, carriers and Android versions.
* Languages, distribution, updates, licensing and support.

## 4. Scores

These are judgments, not measurements. A score reflects what is proven, so missing phone evidence lowers it.

| Area | Score | Reason | Evidence |
| --- | ---: | --- | --- |
| Call reliability | **4/10** | Sound logic and good failure tests, but 0.32 fixed two basic faults: calls stuck on "ask every time" and no screen-off at the ear. More may appear on real phones. | Code and Test. Phone: none for this version. |
| Features | **5/10** | Good calling controls, contacts, statuses and library. The headline feature, voicemail, cannot answer a SIM call. No screening, caller lookup, recording or RTT. | Code, section 2. |
| Privacy | **9/10** | No Internet permission, authenticated encryption, no Android backup, explicit export. Not 10: there has been no outside audit and real Keystore behavior is untested here. | Code, APK inspection and Test. |
| Design | **7/10** | Distinct and consistent. Dense in places, and smoothness and small screens are unproven. | Code and synthetic renders. |
| Accessibility | **5/10** | Good foundations. No TalkBack or switch-access session, no RTT and English only. | Code. |
| Code quality | **6/10** | Clear ownership, host-testable core and few dependencies. Older files are hard to read: 121 lines exceed 160 characters, and [Phone](../frontend/main/java/app/iris/Phone.java) is 643 dense lines. No continuous integration. | Code. |
| Daily-driver readiness | **3/10** | Nobody has recorded a normal day of calls on this version. Do not rely on it as the only phone app yet. | Phone: none. |

## 5. What is missing

### For daily use

* A recorded handset pass of the [physical checklist](physical-checklist.md): incoming, outgoing, waiting and conference calls, both SIMs, Bluetooth, locked screen, reboot and a week of normal use.
* A decision on [interrupted voicemail](decisions.md). This affects Iris Device only.
* Confirmation that the emergency dialer, missed-call notices and carrier voicemail work as expected with Iris as the default app. Never place a test emergency call.
* Plain wording at first launch that Iris does not answer SIM calls for you.

### For the Play Store

* **Target API.** Iris targets API 35. New apps and updates [must target API 36](https://support.google.com/googleplay/android-developer/answer/11926878) since 31 August 2026, and the extension ended on 1 November. **Google Play would not accept this build today.**
* **Release signing.** Both APKs use a development key. A release needs its own protected key and a plan for existing installations, because a different key cannot update them.
* **Declarations.** [Call Log access](https://support.google.com/googleplay/android-developer/answer/9047303) is limited to approved uses such as the default Phone app. [Full-screen call alerts](https://support.google.com/googleplay/android-developer/answer/13392821) need a declaration too.
* **Privacy policy.** [Every app needs one](https://support.google.com/googleplay/android-developer/answer/10144311), even an offline app, both in Play Console and in the app.
* **Closed testing.** Personal developer accounts created after 13 November 2023 [need 12 testers for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465).
* **Product basics.** Text is written directly in Java, so it cannot be translated. There is also no license and no crash reporting route that fits the offline promise.
* **Scope.** Publish only the ordinary app. Iris Device is a laboratory package.

## 6. Top five improvements

Ranked by impact against effort.

| Rank | Improvement | Impact | Effort | Why |
| ---: | --- | --- | --- | --- |
| 1 | Run the phone-only checklist on the realme phone and one other brand, then fix what fails | Very high | Low to medium | Every reliability claim is waiting for it. |
| 2 | Move to target API 36 and test the behavior changes | High | Medium | Required for Google Play, and it exposes layout and background changes early. |
| 3 | Say clearly that Iris is a private dialer and greeting library, not an answering service | High | Low | It prevents the biggest disappointment for a new user. |
| 4 | Move text into string resources and complete a TalkBack and large-font pass | High | Medium | It opens the app to more people and more countries. |
| 5 | Add continuous integration and split Phone.java, the largest call-screen file, into smaller views | Medium | Medium | It makes later fixes safer. Do it without reformatting unrelated code. |

Release signing and Play declarations follow once these are done. Live SIM voicemail is not on the list: Android does not offer it to normal apps, and Iris should not try to get around that.

## 7. Pitch

Iris is a private Android dialer with no Internet permission, an encrypted voicemail and greeting library, and clear rules for which greeting belongs to which caller. It cannot answer SIM calls with those greetings, because Android reserves call audio for system apps. Its code is well tested on a PC, but version 0.32 has not yet been tried on a real phone, so treat it as a promising preview and not a replacement for your phone app.
