$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$src='backend/main/java/app/iris'
$files=(Get-ChildItem "$src/domain","backend/experimental/java","backend/test/java" -Recurse -Filter '*.java').FullName
$files+=@("$src/core/audio/Wave.java","$src/core/audio/Reply.java","$src/core/security/Sealed.java","$src/core/security/Damaged.java","$src/data/CatalogCodec.java","$src/data/Vault.java","$src/data/PcmFile.java")
New-Item -ItemType Directory -Force build/tests | Out-Null
& javac --release 8 -Xlint:-options -encoding UTF-8 -d build/tests @files
if($LASTEXITCODE){throw 'Host test compilation failed'}
& java -ea -cp build/tests app.iris.tests.Offline
if($LASTEXITCODE){throw 'Host tests failed'}
& java -ea -cp build/tests app.iris.SessionPermitTest
if($LASTEXITCODE){throw 'Voicemail session checks failed'}
& java -ea -cp build/tests app.iris.tests.AutoAnswerTest
if($LASTEXITCODE){throw 'Automatic voicemail checks failed'}
& java -ea -cp build/tests app.iris.tests.NoiseTest
if($LASTEXITCODE){throw 'Speech detection checks failed'}
& java -ea -cp build/tests app.iris.data.RecoveryTest
if($LASTEXITCODE){throw 'Pending message recovery failed'}
& java -Xmx32m -ea -cp build/tests app.iris.tests.LongAudio
if($LASTEXITCODE){throw 'Streaming regression tests failed'}
& java -ea -cp build/tests app.iris.tests.ProviderTest
if($LASTEXITCODE){throw 'Provider selection failed'}
& powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\test-start-voicemail.ps1
if($LASTEXITCODE){throw 'PC script checks failed'}
