# Runs start-voicemail.ps1 against a fake adb. No phone, no network.
$ErrorActionPreference = 'Stop'
$script = Join-Path (Split-Path $PSScriptRoot) 'start-voicemail.ps1'
$work = Join-Path ([IO.Path]::GetTempPath()) ('iris-voicemail-test-' + [Guid]::NewGuid())
New-Item -ItemType Directory -Path $work | Out-Null

# The fake answers like adb. state.txt sets the scene; log.txt records what was asked.
$fake = @'
$here = $PSScriptRoot
$line = $args -join ' '
Add-Content -LiteralPath "$here\log.txt" -Value $line
$scene = @{}
Get-Content -LiteralPath "$here\state.txt" | ForEach-Object { $k, $v = $_ -split '=', 2; $scene[$k] = $v }
if ($line -eq 'devices') {
    'List of devices attached'
    foreach ($s in $scene['phones'] -split ',') { if ($s) { "$s`t$($scene['auth'])" } }
}
elseif ($line -match 'ro.product.model') { 'Test phone' }
elseif ($line -match 'pm list instrumentation') {
    if ($scene['installed'] -eq '1') { 'instrumentation:app.iris.device/app.iris.UsbTrial (target=app.iris.device)' }
}
elseif ($line -match 'permission\.READ_PHONE_') {
    "      android.permission.READ_PHONE_STATE: granted=true"
    "      android.permission.READ_PHONE_NUMBERS: granted=$($scene['numbers'])"
    "      android.permission.READ_PHONE_NUMBERS: granted=false, userId=11"
}
elseif ($line -match 'versionCode='){ "    versionCode=$($scene['version']) minSdk=34" }
elseif ($line -match 'get-default-dialer') { $scene['dialer'] }
elseif ($line -match 'telephony.registry') { "  mCallState=$($scene['ringing'])" }
elseif ($line -match 'am broadcast') {
    # codes is a queue: each question takes the next answer and the last one repeats.
    $codes = @(Get-Content -LiteralPath "$here\codes.txt")
    if ($codes.Count -gt 1) { $codes[1..($codes.Count - 1)] | Set-Content -LiteralPath "$here\codes.txt" }
    "Broadcast completed: result=$($codes[0])"
}
elseif ($line -match ' install -r ') {
    if ($scene['refuse'] -eq '1') { 'Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]'; exit 1 }
    'Success'
}
exit 0
'@
Set-Content -LiteralPath "$work\adb.ps1" -Value $fake
Copy-Item -LiteralPath $script -Destination "$work\start-voicemail.ps1"
Set-Content -LiteralPath "$work\Iris-Device.apk" -Value 'synthetic'

$count = 0
function Run([string]$Command, [hashtable]$Change, [string[]]$Codes, [string]$Typed) {
    $scene = @{ phones = 'AAA'; auth = 'device'; installed = '1'; version = '33'; dialer = 'app.iris.device'; ringing = '0'; refuse = '0'; numbers = 'true' }
    if ($Change) { $Change.Keys | ForEach-Object { $scene[$_] = $Change[$_] } }
    $scene.Keys | ForEach-Object { "$_=$($scene[$_])" } | Set-Content -LiteralPath "$work\state.txt"
    $Codes | Set-Content -LiteralPath "$work\codes.txt"
    Set-Content -LiteralPath "$work\log.txt" -Value ''
    $output = $Typed | powershell -NoProfile -ExecutionPolicy Bypass -File "$work\start-voicemail.ps1" $Command -Adb "$work\adb.ps1" -WaitSeconds 6
    $script:exit = $LASTEXITCODE
    $script:asked = Get-Content -LiteralPath "$work\log.txt" -Raw
    return ($output | Out-String)
}
function Check([bool]$Ok, [string]$What) {
    if (-not $Ok) { throw "start-voicemail: $What" }
    $script:count++
}

try {
    $out = Run start $null '2800', '2801', '2802', '2803'
    Check ($exit -eq 0 -and $out -match 'You can unplug now') 'a normal start ends ready'
    Check ($asked -match 'am instrument -w -e approval SESSION -e ticket \d{6} ') 'starts one session with a code'
    Check ($asked -notmatch 'uninstall|pm clear|pm grant|settings put|am start') 'changes nothing else'

    $out = Run start $null '2803'
    Check ($exit -eq 0 -and $asked -notmatch 'am instrument') 'does not start a second session'
    $out = Run start @{ installed = '0' } '2800'
    Check ($exit -eq 1 -and $asked -notmatch 'am instrument') 'needs the app'
    $out = Run start @{ version = '32' } '2800'
    Check ($exit -eq 1 -and $asked -notmatch 'am instrument') 'needs the matching version'
    foreach ($code in '34', '35') {
        $out = Run start @{ version = $code } '2800', '2801', '2803'
        Check ($exit -eq 0 -and $out -match 'You can unplug now') "starts version code $code"
    }
    $out = Run start @{ dialer = 'com.example.dialer' } '2800'
    Check ($exit -eq 1 -and $asked -notmatch 'am instrument') 'needs the phone role'
    $out = Run start $null '2806'
    Check ($exit -eq 1 -and $asked -notmatch 'am instrument') 'never starts during a call'
    $out = Run start $null '2800', '2801', '2805'
    Check ($exit -eq 1 -and $out -match 'did not start') 'reports a refused session'
    $out = Run start @{ numbers = 'false' } '2800'
    Check ($exit -eq 1 -and $asked -notmatch 'am instrument' -and $out -match 'missing READ_PHONE_NUMBERS') 'names a missing permission'
    $out = Run start $null '2800', '2801', '9999', '2803'
    Check ($exit -eq 0 -and $out -match 'You can unplug now') 'one unanswered check is not a failure'
    $out = Run start @{ auth = 'unauthorized' } '2800'
    Check ($exit -eq 1 -and $out -match 'allow USB debugging') 'explains authorization'
    $out = Run start @{ phones = '' } '2800'
    Check ($exit -eq 1 -and $out -match 'No phone found') 'explains a missing phone'

    $out = Run status @{ phones = 'AAA,BBB' } '2803' '2'
    Check ($exit -eq 0 -and $asked -match '-s BBB shell am broadcast' -and $asked -notmatch '-s AAA shell am') 'asks which phone'
    $out = Run status @{ phones = 'AAA,BBB' } '2803' '7'
    Check ($exit -eq 1 -and $asked -notmatch 'am broadcast') 'a wrong choice does nothing'

    $out = Run stop $null '2803', '2805', '2800'
    Check ($exit -eq 0 -and $asked -match 'app\.iris\.device\.STOP' -and $out -match 'Voicemail is off') 'stops'
    $out = Run stop $null '2804'
    Check ($exit -eq 1 -and $asked -notmatch 'STOP') 'never stops during a call'

    $out = Run install $null '2800' 'INSTALL'
    Check ($exit -eq 0 -and $asked -match ' install -r ' -and $out -match 'backup') 'updates in place after asking'
    $out = Run install $null '2800' 'no'
    Check ($exit -eq 1 -and $asked -notmatch ' install ') 'installs only when told'
    $out = Run install @{ refuse = '1' } '2800' 'INSTALL'
    Check ($exit -eq 1 -and $out -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE' -and $asked -notmatch 'uninstall') 'shows a refused update'
    $out = Run install @{ ringing = '1' } '2800' 'INSTALL'
    Check ($exit -eq 1 -and $asked -notmatch ' install ') 'never installs during a call'
    $out = Run install $null '2803' 'INSTALL'
    Check ($exit -eq 1 -and $asked -notmatch ' install ') 'never installs over a running session'

    Write-Host "PASS  $count start-voicemail checks against a fake adb"
}
finally {
    Remove-Item -LiteralPath $work -Recurse -Force
}
