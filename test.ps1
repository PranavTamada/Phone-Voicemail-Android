$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$src='app/src/main/java/app/iris'
$files=(Get-ChildItem "$src/domain","app/src/experimental/java","app/src/test/java" -Recurse -Filter '*.java').FullName
$files+=@("$src/core/audio/Wave.java","$src/core/audio/Reply.java","$src/core/security/Sealed.java","$src/core/security/Damaged.java","$src/data/CatalogCodec.java","$src/data/Vault.java","$src/data/PcmFile.java")
New-Item -ItemType Directory -Force build/tests | Out-Null
& javac --release 8 -Xlint:-options -encoding UTF-8 -d build/tests @files
if($LASTEXITCODE){throw 'Host test compilation failed'}
& java -ea -cp build/tests app.iris.tests.Offline
if($LASTEXITCODE){throw 'Host tests failed'}
& java -ea -cp build/tests app.iris.TrialPermitTest
if($LASTEXITCODE){throw 'Instrumentation lifecycle checks failed'}
& java -ea -cp build/tests app.iris.tests.NoiseTest
if($LASTEXITCODE){throw 'Speech detection checks failed'}
& java -ea -cp build/tests app.iris.data.RecoveryTest
if($LASTEXITCODE){throw 'Pending message recovery failed'}
& java -Xmx32m -ea -cp build/tests app.iris.tests.LongAudio
if($LASTEXITCODE){throw 'Streaming regression tests failed'}
& java -ea -cp build/tests app.iris.tests.ProviderTest
if($LASTEXITCODE){throw 'Provider selection failed'}
