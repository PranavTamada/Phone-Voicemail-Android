# Starts, checks and stops the Iris voicemail session from a Windows PC.
#
#   .\start-voicemail.ps1            start a session
#   .\start-voicemail.ps1 status     is voicemail ready?
#   .\start-voicemail.ps1 stop       switch voicemail off
#   .\start-voicemail.ps1 install    install or update Iris Device, keeping its data
#
# "Start voicemail.cmd" does the same as start with a double-click. The start command also leaves
# iris-watch.sh running on the phone, which restarts voicemail after the phone kills it.
# It never uninstalls, clears data, grants permissions, changes settings or places a call.
param(
    [ValidateSet('start', 'status', 'stop', 'install')]
    [string]$Command = 'start',
    [string]$Adb,
    [string]$Serial,
    [int]$WaitSeconds = 180
)

# 38 is the current build. 36 is the first one the watcher can restart. 39 is 0.36 again, to go back to.
$Versions = @('36', '37', '38', '39')
$Watcher = '/data/local/tmp/iris-watch.sh'
$Package = 'app.iris.device'

# Every message here is fixed text. Phone output is never echoed, except a refused install.
function Stop-Here([string]$Why) {
    Write-Host $Why -ForegroundColor Yellow
    exit 1
}

function Find-Adb {
    $places = @($Adb)
    if (-not $Adb) {
        $onPath = Get-Command adb.exe -ErrorAction SilentlyContinue
        if ($onPath) { $places += $onPath.Source }
        foreach ($sdk in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk")) {
            if ($sdk) { $places += Join-Path $sdk 'platform-tools\adb.exe' }
        }
        $places += Join-Path $PSScriptRoot 'platform-tools\adb.exe'
        # Where the Platform Tools download is usually unpacked.
        foreach ($folder in @("$env:USERPROFILE\Downloads", (Join-Path (Split-Path -Qualifier $PSScriptRoot) '\Downloads'))) {
            $places += @(Get-ChildItem -Path "$folder\platform-tools*\platform-tools\adb.exe", "$folder\platform-tools*\adb.exe" -ErrorAction SilentlyContinue |
                ForEach-Object { $_.FullName })
        }
    }
    foreach ($place in $places) {
        if ($place -and (Test-Path -LiteralPath $place)) { return $place }
    }
    Stop-Here 'adb.exe was not found. Install Android Platform Tools, or pass -Adb with its full path.'
}

function Invoke-Adb {
    $output = & $script:AdbPath @args 2>$null
    $script:AdbFailed = $LASTEXITCODE -ne 0
    return ($output | Out-String).Trim()
}

function Invoke-Phone {
    return Invoke-Adb -s $script:Phone @args
}

function Select-Phone {
    $rows = (Invoke-Adb devices) -split "`r?`n" | Where-Object { $_ -match "`t" }
    $ready = @($rows | Where-Object { $_ -match "`tdevice$" } | ForEach-Object { ($_ -split "`t")[0] })
    if (-not $ready) {
        if ($rows -match 'unauthorized') { Stop-Here 'Unlock the phone and allow USB debugging for this PC, then run this again.' }
        Stop-Here 'No phone found. Connect it by USB and turn on USB debugging.'
    }
    if ($Serial) {
        if ($ready -notcontains $Serial) { Stop-Here 'The phone named by -Serial is not connected.' }
        return $Serial
    }
    if ($ready.Count -eq 1) { return $ready[0] }
    Write-Host 'More than one phone is connected:'
    for ($i = 0; $i -lt $ready.Count; $i++) {
        $model = Invoke-Adb -s $ready[$i] shell getprop ro.product.model
        Write-Host ("  {0}. {1}  ({2})" -f ($i + 1), $model, $ready[$i])
    }
    $answer = 0
    $typed = Read-Host 'Which one? Type its number'
    if (-not [int]::TryParse($typed, [ref]$answer) -or $answer -lt 1 -or $answer -gt $ready.Count) {
        Stop-Here 'No phone chosen. Nothing was changed.'
    }
    return $ready[$answer - 1]
}

# The app answers with a fixed code. Only a holder of Android's DUMP permission, such as adb, can ask.
function Get-State([string]$Action = 'CHECK') {
    $reply = Invoke-Phone shell "am broadcast --receiver-foreground --include-stopped-packages -a $Package.$Action -n $Package/app.iris.TrialStatus"
    if ($reply -notmatch 'result=(28\d\d)') { return 'unknown' }
    switch ($Matches[1]) {
        '2800' { 'off' }
        '2801' { 'starting' }
        '2802' { 'starting' }
        '2803' { 'ready' }
        '2804' { 'call' }
        '2805' { 'closing' }
        '2806' { 'busy' }
        '2808' { 'restarting' }
        default { 'unknown' }
    }
}

function Test-Installed {
    $listing = Invoke-Phone shell "pm list instrumentation $Package"
    return $listing -like "*instrumentation:$Package/app.iris.UsbTrial *"
}

# The brackets keep pgrep and pkill from finding the shell that runs them.
function Test-Watcher {
    return (Invoke-Phone shell "pgrep -f '[i]ris-watch.sh'") -match '\d'
}
function Stop-Watcher {
    Invoke-Phone shell "pkill -9 -f '[i]ris-watch.sh'" | Out-Null
}

# Random, and only ever shown to the phone. It lets the watcher restart a session you approved.
function New-Token {
    $bytes = New-Object byte[] 16
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $random.GetBytes($bytes) } finally { $random.Dispose() }
    return -join ($bytes | ForEach-Object { $_.ToString('x2') })
}

function Send-Watcher {
    $source = Join-Path $PSScriptRoot 'iris-watch.sh'
    if (-not (Test-Path -LiteralPath $source)) { Stop-Here 'iris-watch.sh is missing. Keep it next to this script.' }
    # The phone needs plain line feeds, whatever Git or a zip tool did to the file.
    $copy = Join-Path ([IO.Path]::GetTempPath()) ('iris-watch-' + [Guid]::NewGuid() + '.sh')
    try {
        [IO.File]::WriteAllText($copy, [IO.File]::ReadAllText($source).Replace("`r`n", "`n"), (New-Object Text.UTF8Encoding $false))
        Invoke-Phone push $copy $Watcher | Out-Null
        if ($script:AdbFailed) { Stop-Here 'The watcher could not be copied to the phone. Check the cable.' }
    }
    finally { Remove-Item -LiteralPath $copy -ErrorAction SilentlyContinue }
}

function Get-Apk {
    foreach ($place in @((Join-Path $PSScriptRoot 'Iris-Device.apk'), (Join-Path $PSScriptRoot 'build\Iris-Device.apk'))) {
        if (Test-Path -LiteralPath $place) { return $place }
    }
    return $null
}

function Show-State([string]$State) {
    switch ($State) {
        'off' { Write-Host 'Voicemail is off.' }
        'starting' { Write-Host 'A session is starting. Look at the phone.' }
        'ready' { Write-Host 'Voicemail ready.' -ForegroundColor Green }
        'call' { Write-Host 'Voicemail ready. A call is in progress.' }
        'restarting' { Write-Host 'Voicemail is off. The phone is trying to restart it.' }
        'closing' { Write-Host 'The last session ended and is still closing. Wait for the phone to be idle.' }
        'busy' { Write-Host 'Voicemail is off. The phone is busy with a call or other audio.' }
        default { Write-Host 'The phone did not answer. Open Iris Device on it once, then try again.' }
    }
}

function Start-Session {
    if (-not (Test-Installed)) { Stop-Here 'Iris Device is not installed on this phone. Run: .\start-voicemail.ps1 install' }
    $details = Invoke-Phone shell "dumpsys package $Package | grep versionCode="
    if ($details -notmatch "versionCode=($($Versions -join '|'))(\D|$)") {
        Stop-Here "This script is for Iris version codes $($Versions -join ', '). Run: .\start-voicemail.ps1 install"
    }
    $dialer = Invoke-Phone shell 'telecom get-default-dialer 2>/dev/null'
    if ($dialer -match '^[\w.]+$' -and $dialer -ne $Package) {
        Stop-Here 'Make Iris Device the phone app first. Open it and follow Phone setup.'
    }
    # Without these the app ends the session at once. The first line is the owner's user.
    $grants = Invoke-Phone shell "dumpsys package $Package | grep 'permission.READ_PHONE_'"
    foreach ($name in @('READ_PHONE_STATE', 'READ_PHONE_NUMBERS')) {
        if ($grants -match "android\.permission\.${name}: granted=(true|false)" -and $Matches[1] -eq 'false') {
            Stop-Here "Iris Device is missing $name. On the phone: Voicemail, Voicemail settings, Voicemail session, Allow phone and audio."
        }
    }
    switch (Get-State) {
        'off' { }
        # The owner asked for a start, so do not wait for the watcher. It is replaced below.
        'restarting' { }
        'ready' {
            Show-State 'ready'
            if (-not (Test-Watcher)) {
                Write-Host 'Nothing on the phone will restart it if it stops. Run stop, then start, to fix that.' -ForegroundColor Yellow
            }
            return
        }
        'call' { Show-State 'call'; return }
        'starting' { Stop-Here 'A session is already starting. Finish it on the phone, or run: .\start-voicemail.ps1 stop' }
        default { Show-State $_; exit 1 }
    }
    $code = Get-Random -Minimum 100000 -Maximum 1000000
    $token = New-Token
    Stop-Watcher
    Send-Watcher
    # Two watchers stay on the phone in their own sessions, so they keep running after the cable is removed.
    Invoke-Phone shell -n -T "(nohup `$(command -v setsid) sh $Watcher start $code $token) </dev/null >/dev/null 2>&1 &" | Out-Null
    if ($script:AdbFailed) { Stop-Here 'The session could not be started. Check the cable and the phone.' }
    Write-Host ''
    Write-Host "On the phone, check that the code is $code, then tap Start voicemail." -ForegroundColor Cyan
    Write-Host 'Keep the cable connected until this window says you can unplug.'
    $deadline = (Get-Date).AddSeconds($WaitSeconds)
    $seen = $false
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Seconds 1
        $state = Get-State
        if ($state -eq 'ready') {
            Write-Host ''
            Write-Host 'Voicemail ready. You can unplug now.' -ForegroundColor Green
            Write-Host 'If the phone closes Iris, voicemail restarts by itself. It stays on until you stop it or the phone restarts.'
            Write-Host 'Leave USB debugging switched on in Developer options. Turning it off ends everything a PC started.'
            return
        }
        if ($state -eq 'starting') { $seen = $true }
        # One unanswered question is not a refusal. Ask again until the deadline.
        elseif ($state -ne 'unknown' -and ($seen -or $state -eq 'closing')) { break }
    }
    Stop-Here 'Voicemail did not start. The phone shows the reason under Voicemail. Calls ring as usual.'
}

function Stop-Session {
    $state = Get-State
    if ($state -eq 'off' -or $state -eq 'busy') {
        # No session is running. A watcher that is still waiting has nothing left to do.
        Get-State 'STOP' | Out-Null
        Stop-Watcher
        Show-State 'off'; return
    }
    if ($state -eq 'call') { Stop-Here 'A call is in progress. Run stop again when it has ended.' }
    Get-State 'STOP' | Out-Null
    for ($i = 0; $i -lt 30; $i++) {
        if ((Get-State) -eq 'off') { Stop-Watcher; Write-Host 'Voicemail is off.'; return }
        Start-Sleep -Seconds 1
    }
    Stop-Here 'Stop was not confirmed. Open Iris Device and tap Stop voicemail, or restart the phone.'
}

function Install-App {
    $apk = Get-Apk
    if (-not $apk) { Stop-Here 'Iris-Device.apk was not found next to this script or in build.' }
    $hashFile = "$apk.sha256"
    if (Test-Path -LiteralPath $hashFile) {
        $expected = (Get-Content -LiteralPath $hashFile -Raw).Trim()
        if ((Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash -ne $expected) {
            Stop-Here 'The APK does not match its checksum file. Nothing was installed.'
        }
    }
    $calls = Invoke-Phone shell 'dumpsys telephony.registry | grep mCallState='
    if (-not $calls -or $calls -match 'mCallState=[1-9]') { Stop-Here 'Install only while the phone has no call.' }
    if (Test-Installed) {
        $state = Get-State
        if ($state -eq 'ready' -or $state -eq 'restarting') { Stop-Here 'Stop voicemail first: .\start-voicemail.ps1 stop' }
        if ($state -eq 'starting' -or $state -eq 'call') { Stop-Here 'Iris Device is busy. Try again when it is idle.' }
    }
    Write-Host 'First make a backup inside Iris: Settings, then Export encrypted backup.'
    if ((Read-Host 'Type INSTALL to update this phone').Trim() -cne 'INSTALL') { Stop-Here 'Cancelled. Nothing was installed.' }
    # -r keeps the data. A refused update is shown and left alone. Never uninstall to force it.
    $result = & $script:AdbPath -s $script:Phone install -r $apk 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0 -or $result -notmatch 'Success') {
        Write-Host $result.Trim()
        Stop-Here 'The update was refused. Your app and data are unchanged. Do not uninstall it.'
    }
    Write-Host 'Installed. Open Iris Device and check Phone setup.'
}

$script:AdbPath = Find-Adb
$script:Phone = Select-Phone
switch ($Command) {
    'start' { Start-Session }
    'status' { Show-State (Get-State) }
    'stop' { Stop-Session }
    'install' { Install-App }
}
exit 0
