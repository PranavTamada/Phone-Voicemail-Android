param([string]$Gradle='gradle')
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
if(!(Test-Path build/iris-device-classes.jar)){throw 'Run build.ps1 -Device first.'}
& $Gradle -p verification deps --console=plain
if($LASTEXITCODE){throw 'Could not resolve Robolectric dependencies'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
Get-ChildItem -LiteralPath build/view-deps -Filter *.aar | ForEach-Object {
    $archive=[IO.Compression.ZipFile]::OpenRead($_.FullName)
    try{[IO.Compression.ZipFileExtensions]::ExtractToFile($archive.GetEntry('classes.jar'),($_.FullName+'.jar'),$true)}
    finally{$archive.Dispose()}
}
$cp="build/device-views;build/iris-device-classes.jar;build/zxing-core-3.5.3.jar;build/view-deps/*"
New-Item -ItemType Directory -Force build/device-views/com/android/tools/test_config | Out-Null
@(
    'android_resource_apk=build/Iris-Device.apk'
    'android_merged_manifest=build/device-manifest.xml'
    'android_custom_package=app.iris'
) | Set-Content -LiteralPath build/device-views/com/android/tools/test_config.properties -Encoding ascii
& javac -encoding UTF-8 -proc:none -classpath $cp -d build/device-views verification/IrisViews.java verification/LabChecks.java app/src/test/java/app/iris/domain/Simulation.java app/src/test/java/app/iris/domain/BufferedReply.java
if($LASTEXITCODE){throw 'Could not compile UI tests'}
& java '--add-opens=java.base/java.io=ALL-UNNAMED' '-Drobolectric.dependency.repo.url=https://repo.maven.apache.org/maven2' -classpath $cp org.junit.runner.JUnitCore app.iris.IrisViews app.iris.core.audio.trial.LabChecks
if($LASTEXITCODE){throw 'UI tests failed'}
# Load the distribution classes in a separate JVM so the experiment cannot satisfy the tests.
$ordinary="build/ordinary-views;build/iris-classes.jar;build/zxing-core-3.5.3.jar;build/view-deps/*"
New-Item -ItemType Directory -Force build/ordinary-views/com/android/tools/test_config | Out-Null
@(
    'android_resource_apk=build/Iris.apk'
    'android_merged_manifest=app/src/main/AndroidManifest.xml'
    'android_custom_package=app.iris'
) | Set-Content -LiteralPath build/ordinary-views/com/android/tools/test_config.properties -Encoding ascii
& javac -encoding UTF-8 -proc:none -classpath $ordinary -d build/ordinary-views verification/OrdinaryViews.java
if($LASTEXITCODE){throw 'Could not compile ordinary UI tests'}
& java '--add-opens=java.base/java.io=ALL-UNNAMED' '-Drobolectric.dependency.repo.url=https://repo.maven.apache.org/maven2' -classpath $ordinary org.junit.runner.JUnitCore app.iris.OrdinaryViews
if($LASTEXITCODE){throw 'Ordinary UI tests failed'}
