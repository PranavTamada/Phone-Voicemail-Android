# Connect one Android device with USB debugging authorized. Run with Iris in the foreground.
param([ValidateRange(5,90)][int]$Seconds=15,[string]$Serial="")
$ErrorActionPreference="Stop"
$adb=Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
if (!(Test-Path $adb)) { $adb=(Get-Command adb.exe).Source }
$target=@()
if($Serial){$target=@("-s",$Serial)}
function Read-IrisFrames {
    $data=& $adb @target shell dumpsys gfxinfo app.iris @args
    if($LASTEXITCODE){throw "Check the connected device and USB debugging authorization."}
    return $data
}
Read-IrisFrames reset | Out-Null
Write-Output "Sampling Iris for $Seconds seconds. Use the call preview or navigate in Iris."
Start-Sleep -Seconds $Seconds
$report=Read-IrisFrames framestats
($report -join [Environment]::NewLine).Split([string[]]@('HISTOGRAM:'),[StringSplitOptions]::None)[0] -split [Environment]::NewLine | Select-String '^(Total frames rendered|Janky frames|[0-9]+th percentile|Number Frame deadline missed|Number Missed Vsync)'
$span=@()
foreach ($line in $report) {
    if ($line.StartsWith("Flags,")) {
        $headers=$line.Split(',')
        $a=[Array]::IndexOf($headers,"IntendedVsync")
        $b=[Array]::IndexOf($headers,"FrameCompleted")
    } elseif ($headers -and $line.StartsWith("0,") -and $a -gt 0 -and $b -gt 0) {
        $values=$line.Split(',')
        if($values.Count -le $b){continue}
        $ns=([long]$values[$b])-([long]$values[$a])
        if($ns -gt 0 -and $ns -lt 60000000000){$span+=($ns/1000000.0)}
    }
}
if(!$span.Count){Write-Output "No frame records. Keep Iris visible during sampling.";return}
$fast=@($span | Where-Object {$_ -le (1000.0/120)}).Count
Write-Output "$fast of $($span.Count) recent frame records completed within 8.33 ms. This compares latency with a target and does not measure display Hz."
