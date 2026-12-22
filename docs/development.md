# Development

Open PowerShell in the clone. The main build needs JDK 21, Android platform android-37.0 and build tools 36.0.0. Set JAVA_HOME and ANDROID_HOME to the actual locations. For the machine used during this change the following commands worked.

```powershell
$env:JAVA_HOME = 'D:\Apps\Java\jdk-21'
$env:ANDROID_HOME = 'D:\Android\Sdk'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
powershell -NoProfile -ExecutionPolicy Bypass -File .\test.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -Device
powershell -NoProfile -ExecutionPolicy Bypass -File .\test-views.ps1 -Gradle 'D:\Android\gradle\gradle-8.10.2\bin\gradle.bat'
uv run --python 3.12 tools/test_iris_trial.py -v
uv run --python 3.12 tools/iris_trial.py check
uv run --python 3.12 --with-requirements legacy/server/requirements.txt legacy/server/test_iris.py -v
git diff --check
git status --short
```

The host suite uses javac and JVM assertions. It exercises the shared 5.2 engine and experimental/java with virtual ports and an ephemeral encrypted catalog. It requires no SDK or external library. The application build uses aapt2, javac with Java 8 language compatibility, d8, zipalign and apksigner. It fetches hash-pinned ZXing 3.5.3 on first use. The local build directory holds the APK, generated development signing key, class archive and transient build directories. build.ps1 stops with an error when build/debug.jks is missing. It creates a key only with the explicit -NewKey switch and refuses that switch when a key already exists. Back up the key outside the repository: a new key cannot update an existing installation.

Sources are in [backend](../backend/README.md) and [frontend](../frontend/README.md). build.ps1 compiles the backend first and fails on screen code in it. The default build uses the ordinary folders. With -Device the build also produces a separate app.iris.device APK from the device and experimental folders. The view tests use both APKs with separate JVMs for the Device and ordinary class archives. Only Iris Device registers the real UsbTrial instrumentation. Both packages exclude fixtures, test doubles and synthetic sessions. Each signed APK has a matching SHA-256 sidecar. The Windows runner check command verifies the local device build without opening ADB. The doctor, install, preflight and start commands require a separately authorized device. See [one-call setup](iris-5.2.md).

The view suite is separate from the application build. Run it after a fresh build. Gradle 8.10.2 resolves JUnit and Robolectric 4.14.1 only for verification. It can also be found via PATH. First run needs network access for Maven Central and Google test dependencies. The test JVM opens java.io to Robolectric for the simulated MediaStore file descriptor. Windows x64 native graphics generate PNGs in build. No adb commands or device are involved. The legacy server regression suite uses uv and runs entirely separately.

When the compiler reports a missing platform, check the SDK folder spelling and tools version in build.ps1. When the library will not open, protect the existing files and key. A signing mismatch or missing key cannot be repaired by replacing a key or by clearing the app. Keep test output and personal data out of Git.
