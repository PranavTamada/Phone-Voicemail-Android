# Backend

Everything that works without a screen: calls, greeting rules, storage, encryption, audio, the voicemail engine, phone contacts and diagnostics.

| Folder | What is in it |
| --- | --- |
| main | Shared by both apps. `Calls` owns calls and `CallOutputs` owns audio routes. `domain` is plain Java rules. `data` is the encrypted library. `core` is audio and security. `features/voicemail/MailStore` is the library the pages use. |
| ordinary | The ordinary app's `Voicemail`, which only explains that live voicemail is unavailable. |
| device | Iris Device only: the live voicemail flow and the PC-started session. |
| experimental | Iris Device only: caller audio capture and the call audio route. |
| test | Host tests with synthetic audio and test doubles. Never built into an app. |

## Rules

* No frontend classes, Activity, Dialog, View or widgets. The build fails on them.
* Tell a screen what happened through an interface. Add a method to `CallScreen`, `MailControl.Progress` or a listener instead of casting.
* Keep `domain` and `core` free of Android imports so host tests can run them.

## Test

```powershell
.\test.ps1
```

`build.ps1 -Device` followed by `test-views.ps1` runs the Android behavior tests.

## Where to look when it breaks

| Problem | Start at |
| --- | --- |
| Call does not ring, answer or end | `main/java/app/iris/Calls.java` |
| Wrong audio route or mute | `main/java/app/iris/CallOutputs.java` |
| Wrong greeting chosen | `main/java/app/iris/domain/Resolver.java` |
| Message missing or damaged | `main/java/app/iris/data/Vault.java`, `PcmFile.java` |
| Live voicemail stopped | `device/java/app/iris/Voicemail.java`, `ActiveMail.java`, then the diagnostics report |
| No sound to or from the caller | `experimental/android` |
