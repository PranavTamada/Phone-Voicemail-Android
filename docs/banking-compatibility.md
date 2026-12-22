# Iris 0.31 · Banking and UPI compatibility in India

Assessment for realme RMX3750, Android 15 / API 35, India. Public documents reviewed 22 December 2026. No financial application was opened, queried, inventoried or tested. No payment was attempted. **Compatibility is unverified for every app listed.** A provider may change a check independently of an Android or Iris update.

## Recommended configuration

Use ordinary Iris, keep Developer Options, USB debugging and Wireless debugging off, and retain Android and realme's existing protections. This configuration requires no paired debugging client, app with elevated privileges, persistent service, accessibility control, security-setting write or exception to authorization expiry. Choosing the phone role is optional for the library. The user controls the role and ordinary runtime prompts. Iris does not ask to become the SMS app.

A shared APK is an installation from outside the store. Verify the source and compare its digest with a trusted release record. Follow [Android's installation guidance](https://support.google.com/android/answer/9457058?hl=en-IN) and keep [Play Protect](https://support.google.com/android/answer/2812853?hl=en-IN) enabled. If installation is blocked by a protection, stop. Signing continuity establishes update identity only. It cannot predict a financial app's security decision or certify an unreviewed APK.

## What the providers publish

| Service | Evidence from the provider | Consequence for Iris |
| --- | --- | --- |
| ICICI iMobile | ICICI explicitly asks customers to disable [Developer Options for iMobile](https://www.icici.bank.in/developer-option) and separately [USB debugging for mobile banking](https://www.icici.bank.in/usb-debugging). | A concrete conflict exists even without a cable. Leaving only Developer Options enabled can still conflict. Avoid experimental setup on a primary phone. |
| Google Pay India | [Security alerts and compliance](https://support.google.com/pay/india/answer/16886058) describes blocking on device-security or unsafe-app signals, an original OS requirement and Play Protect checks. | The article supplies no guarantee for a sideloaded dialer. No claim that every Developer Options toggle alone blocks UPI. |
| PhonePe | [Device binding and SIM verification](https://www.phonepe.com/blog/trust-and-safety/why-kyc-is-your-financial-lifeline-data-safety-in-digital-payments/) and [transaction protections](https://www.phonepe.com/trust-and-safety/) tie access to the device and user authentication. | Iris leaves SIM and SMS registration alone. No explicit universal debugging rule established from these sources. |
| Paytm | [UPI activation](https://paytm.com/support/upi/how-to-activate-upi-on-paytm-app) describes mobile verification, working SMS and bank linkage. | Do not infer developer-mode acceptance from successful SIM verification. |
| BHIM | The [BHIM FAQ](https://www.bhimupi.org.in/faq-s) describes verification by SMS from the registered number and registration failure recovery. | No verified policy for wireless pairing or a third-party dialer was found here. |
| SBI YONO | [YONO registration](https://sbi.bank.in/web/customer-care/yono-registration) requires the handset to contain the SIM for the bank-registered number. | Registration requirements cannot establish the result of runtime security checks. |
| HDFC Bank | The [retail MobileBanking terms](https://www.hdfc.bank.in/ways-to-bank/mobilebanking/hdfc-bank-mobilebanking-app/terms-and-conditions) cover SIM registration and risks on modified devices. [CBX](https://www.hdfc.bank.in/important-messages/cbx-mobile-banking-android) and [SmartWealth](https://www.hdfc.bank.in/important-messages/adb-enabled-smartwealth-app) publish debugging warnings. | These are different products. The warnings establish a risk within the bank's offerings. The reviewed evidence does not establish the exact retail app block rule. |
| Axis Mobile / open | [Axis registration support](https://application.axis.bank.in/webforms/axis-support/sub-issues/digibkg-mobileapp-regnissues-2.aspx) describes activation SMS, including the bank-registered SIM on dual-SIM devices. | No specific assurance about debugging, pairing or sideloaded dialers identified. |
| Other banks and UPI apps | Versions, device checks and service-side policy vary. | Consult that provider's published guidance. An absent statement in this review is an unknown. |

## What Iris does and cannot certify

* No bank package discovery, app content inspection, credential handling, integrity modification, overlay, accessibility service, concealment of debugging or automatic changes to settings. Neither build controls Play Protect or tries to influence another app's policy.
* Android documents that [ADB_ENABLED](https://developer.android.com/reference/android/provider/Settings.Global#ADB_ENABLED) and [DEVELOPMENT_SETTINGS_ENABLED](https://developer.android.com/reference/android/provider/Settings.Global#DEVELOPMENT_SETTINGS_ENABLED) return zero to third-party apps. Iris does not use these values to certify that debugging is disabled. The diagnostics state the prerequisites and actual Iris capabilities only.
* The separate Device test still involves a development environment. Even temporary developer settings can trigger a security restriction. Disabling a transport, revoking trust and ending an active test are distinct actions. No guarantee of immediate access after a settings change. See [recovery](reboot-recovery.md).
* If a financial app or Android itself raises a warning, stop the experimental activity and follow the provider's official support guidance. Do not work around the check. Never paste OTPs, UPI PINs, account data or banking screenshots into a diagnostic report. Iris does not need a banking login or transaction for any test.
