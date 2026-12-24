# Proves that build.ps1 refuses network code outside LocalAdb. Needs the parts from build.ps1 -Device.
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot)
$tree=[Management.Automation.Language.Parser]::ParseFile((Resolve-Path build.ps1),[ref]$null,[ref]$null)
$guard=$tree.Find({param($n) $n -is [Management.Automation.Language.FunctionDefinitionAst] -and $n.Name -eq 'Test-DeviceNetwork'},$true)
if(!$guard){throw 'build.ps1 has lost Test-DeviceNetwork'}
. ([scriptblock]::Create($guard.Extent.Text))
$jar="$env:ANDROID_HOME/platforms/android-37.0/android.jar"
$client='build/adb-client'
$work="build/network-guard"
$cases=@{
    'new java.net.Socket("127.0.0.1",1);'=$true
    'new java.net.URL("http://a").openConnection();'=$true
    'java.nio.channels.SocketChannel.open();'=$true
    'new android.webkit.WebView((android.content.Context)null);'=$true
    'org.bouncycastle.asn1.DERNull.INSTANCE.toString();'=$true
    'java.net.InetAddress.getLoopbackAddress();'=$false
}
$n=0
foreach($code in $cases.Keys){
    $n++
    New-Item -ItemType Directory -Force "$work/$n/app/iris" | Out-Null
    [IO.File]::WriteAllText("$PWD/$work/$n/Other.java","package app.iris;final class Other{static void run()throws Exception{$code}}")
    & javac -nowarn -d "$work/$n" -cp "$jar;$client/client.jar" "$work/$n/Other.java"
    if($LASTEXITCODE){throw "Could not compile: $code"}
    $refused=$false
    try{Test-DeviceNetwork "$work/$n"}catch{$refused=$true}
    if($refused -ne $cases[$code]){throw "Network guard is wrong about: $code"}
}
"PASS  $n network guard checks"
