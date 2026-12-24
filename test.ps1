$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$src='backend/main/java/app/iris'
$files=(Get-ChildItem "$src/domain","backend/experimental/java","backend/test/java" -Recurse -Filter '*.java').FullName
$files+=@("$src/core/audio/Wave.java","$src/core/audio/Reply.java","$src/core/audio/Loudness.java","$src/core/security/Sealed.java","$src/core/security/Damaged.java","$src/data/CatalogCodec.java","$src/data/Vault.java","$src/data/PcmFile.java")
New-Item -ItemType Directory -Force build/tests | Out-Null
& javac --release 8 -Xlint:-options -encoding UTF-8 -d build/tests @files
if($LASTEXITCODE){throw 'Host test compilation failed'}
# Git for Windows brings the shell that runs the phone's watcher script on the PC.
$sh=@(foreach($git in @(Get-Command git -All -ErrorAction SilentlyContinue)){
    $root=Split-Path (Split-Path $git.Source)
    foreach($place in "$root\bin\sh.exe","$root\usr\bin\sh.exe","$(Split-Path $root)\bin\sh.exe"){if(Test-Path -LiteralPath $place){$place}}
})[0]
if(!$sh){throw 'Git for Windows is needed to test iris-watch.sh'}
$java=@('-ea','-cp','build/tests')
# The suites share nothing, so they run side by side. Every one must pass.
$suites=@(
    @('Host tests','java',($java+'app.iris.tests.Offline')),
    @('Voicemail session checks','java',($java+'app.iris.SessionPermitTest')),
    @('Built-in starter checks','java',($java+'app.iris.StartingTest')),
    @('Automatic voicemail checks','java',($java+'app.iris.tests.AutoAnswerTest')),
    @('Answer time checks','java',($java+'app.iris.domain.AnswerTimesTest')),
    @('Speech detection checks','java',($java+'app.iris.tests.NoiseTest')),
    @('Playback loudness checks','java',($java+'app.iris.tests.LoudnessTest')),
    @('Pending message recovery','java',($java+'app.iris.data.RecoveryTest')),
    @('Streaming regression tests','java',(@('-Xmx32m')+$java+'app.iris.tests.LongAudio')),
    @('Provider selection','java',($java+'app.iris.tests.ProviderTest')),
    @('PC script checks','powershell',@('-NoProfile','-ExecutionPolicy','Bypass','-File','tools\test-start-voicemail.ps1')),
    @('Watcher checks',$sh,@('--login','tools/test-iris-watch.sh'))
)
$logs="build/test-logs"
New-Item -ItemType Directory -Force $logs | Out-Null
$running=foreach($suite in $suites){
    $log="$logs/"+$suite[0].Replace(' ','-')
    $p=Start-Process -FilePath $suite[1] -ArgumentList $suite[2] -NoNewWindow -PassThru -RedirectStandardOutput "$log.txt" -RedirectStandardError "$log-errors.txt"
    # Without this Windows PowerShell loses the exit code.
    $null=$p.Handle
    [pscustomobject]@{Name=$suite[0];Process=$p;Log=$log}
}
$failed=@()
foreach($r in $running){
    $r.Process.WaitForExit()
    Get-Content -LiteralPath "$($r.Log).txt"
    if($r.Process.ExitCode -ne 0){
        Get-Content -LiteralPath "$($r.Log)-errors.txt"
        $failed+=$r.Name
    }
}
if($failed){throw "Failed: $($failed -join ', ')"}
