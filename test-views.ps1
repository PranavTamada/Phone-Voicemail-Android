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
$cp="build/device-views;build/iris-device-classes.jar;build/zxing-core-3.5.3.jar;build/view-deps/*;build/adb-client/client.jar"
New-Item -ItemType Directory -Force build/device-views/com/android/tools/test_config | Out-Null
@(
    'android_resource_apk=build/Iris-Device.apk'
    'android_merged_manifest=build/device-manifest.xml'
    'android_custom_package=app.iris'
) | Set-Content -LiteralPath build/device-views/com/android/tools/test_config.properties -Encoding ascii
& javac -encoding UTF-8 -proc:none -classpath $cp -d build/device-views verification/IrisViews.java verification/ViewRunner.java verification/LabChecks.java backend/test/java/app/iris/domain/Simulation.java backend/test/java/app/iris/domain/BufferedReply.java
if($LASTEXITCODE){throw 'Could not compile UI tests'}
& ./tools/test-network-guard.ps1
# Load the distribution classes in a separate JVM so the experiment cannot satisfy the tests.
$ordinary="build/ordinary-views;build/iris-classes.jar;build/zxing-core-3.5.3.jar;build/view-deps/*"
New-Item -ItemType Directory -Force build/ordinary-views/com/android/tools/test_config | Out-Null
@(
    'android_resource_apk=build/Iris.apk'
    'android_merged_manifest=frontend/AndroidManifest.xml'
    'android_custom_package=app.iris'
) | Set-Content -LiteralPath build/ordinary-views/com/android/tools/test_config.properties -Encoding ascii
& javac -encoding UTF-8 -proc:none -classpath $ordinary -d build/ordinary-views verification/OrdinaryViews.java
if($LASTEXITCODE){throw 'Could not compile ordinary UI tests'}
# Eleven JVMs side by side. Every test method runs in exactly one of them.
$options=@('-XX:+UseSerialGC','-XX:TieredStopAtLevel=1','-XX:ReservedCodeCacheSize=240m','--add-opens=java.base/java.io=ALL-UNNAMED','-Drobolectric.dependency.repo.url=https://repo.maven.apache.org/maven2')
$runs=@(
    @('views-1',$cp,'app.iris.ViewRunner','app.iris.IrisViews','1/9'),
    @('views-2',$cp,'app.iris.ViewRunner','app.iris.IrisViews','2/9'),
    @('views-3',$cp,'app.iris.ViewRunner','app.iris.IrisViews','3/9'),
    @('views-4',$cp,'app.iris.ViewRunner','app.iris.IrisViews','4/9'),
    @('views-5',$cp,'app.iris.ViewRunner','app.iris.IrisViews','5/9'),
    @('views-6',$cp,'app.iris.ViewRunner','app.iris.IrisViews','6/9'),
    @('views-7',$cp,'app.iris.ViewRunner','app.iris.IrisViews','7/9'),
    @('views-8',$cp,'app.iris.ViewRunner','app.iris.IrisViews','8/9'),
    @('views-9',$cp,'app.iris.ViewRunner','app.iris.IrisViews','9/9'),
    @('lab',$cp,'org.junit.runner.JUnitCore','app.iris.core.audio.trial.LabChecks'),
    @('ordinary',$ordinary,'org.junit.runner.JUnitCore','app.iris.OrdinaryViews')
)
New-Item -ItemType Directory -Force build/test-logs | Out-Null
$running=foreach($run in $runs){
    $log="build/test-logs/$($run[0])"
    $list=$options+@('-classpath',$run[1])+$run[2..($run.Count-1)]
    $p=Start-Process -FilePath java -ArgumentList $list -NoNewWindow -PassThru -RedirectStandardOutput "$log.txt" -RedirectStandardError "$log-errors.txt"
    $null=$p.Handle
    [pscustomobject]@{Name=$run[0];Process=$p;Log=$log}
}
$failed=@()
foreach($r in $running){
    $r.Process.WaitForExit()
    if($r.Process.ExitCode){Get-Content -LiteralPath "$($r.Log).txt","$($r.Log)-errors.txt";$failed+=$r.Name}
    else{"$($r.Name): "+(Get-Content -LiteralPath "$($r.Log).txt" | Select-String '^OK|^PASS')}
}
if($failed){throw "UI tests failed: $($failed -join ', ')"}
