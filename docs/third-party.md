# Third-party parts

The ordinary app contains only ZXing Core for QR codes. Iris Device also contains a Wireless debugging client, so that voicemail can be turned on without a PC. build.ps1 downloads fixed versions, checks their SHA-256 and lets R8 keep only what Iris uses.

| Part | Version | Licence | Used for |
| --- | --- | --- | --- |
| [libadb-android](https://github.com/MuntashirAkon/libadb-android/) | 3.1.1 | GPL-3.0-or-later or Apache-2.0. Iris uses it under Apache-2.0. | Pairing, TLS and the connection |
| [spake2-android](https://github.com/MuntashirAkon/spake2-java) | 2.2.1 | LGPL-3.0 | The 6-digit pairing code |
| [Bouncy Castle](https://www.bouncycastle.org/) | 1.81 | Bouncy Castle licence, MIT style | The client certificate |
| [Conscrypt](https://github.com/google/conscrypt) | 2.5.3 | Apache-2.0 | TLS 1.3 |

Iris contains no cryptography of its own here. The author of libadb-android says that the library was never audited. That is one reason why Iris lets it reach only 127.0.0.1.

What Iris does about the weak points of the library:

* It writes the phone's debugging identity to the log. R8 removes all of its logging.
* It connects to any address. LocalAdb refuses all but this phone. Its methods that connect to whatever the network announces are not in the app at all.
* It remembers the first key for the whole process. AdbKey therefore keeps one key per process.
* It only recognises one wording of a refused key. Starter asks twice and then says that the pairing is lost.

Anyone who gets the app also has rights under these licences. The LGPL part may be replaced by a changed version: change its line in build.ps1 and build again. Pass on frontend/assets/THIRD_PARTY.txt, which is inside the app, and offer the source of Iris Device to people who receive it.
