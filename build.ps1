param([switch]$Device,[switch]$NewKey)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{"$env:LOCALAPPDATA\Android\Sdk"}
$bt="$sdk\build-tools\36.0.0"
$jar="$sdk\platforms\android-37.0\android.jar"
if(!$env:JAVA_HOME){$env:JAVA_HOME="C:\Program Files\Android\Android Studio1\jbr"}
$env:Path="$env:JAVA_HOME\bin;$env:Path"
function Invoke-Checked($exe){ & $exe @args; if($LASTEXITCODE){throw "$exe failed"} }
$ui="frontend"
$engine="backend"
$qr="build/zxing-core-3.5.3.jar"
New-Item -ItemType Directory build -Force|Out-Null
# Android only updates an installed app when the signing key matches. Never replace a key silently.
$key='build/debug.jks'
$hasKey=Test-Path -LiteralPath $key
if($NewKey -and $hasKey){throw "$key already exists. It was not changed. Run build.ps1 without -NewKey."}
if(!$NewKey -and !$hasKey){
    throw "Signing key $key is missing. Restore your backup to keep updating installed copies of Iris. Use -NewKey only for a first build: apps signed with a new key cannot update existing installations."
}
if($NewKey){Invoke-Checked keytool -genkeypair -keystore $key -storepass android -keypass android -alias iris -dname "CN=Iris Test" -keyalg RSA -validity 10000}
if(!(Test-Path $qr)){Invoke-WebRequest 'https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar' -OutFile $qr}
if((Get-FileHash $qr).Hash -ne '8D8064C1636FDAEF7189DD9055C7D59950A8940A12F2293956446EC3C109FD82'){throw 'Unexpected ZXing archive'}

# Screen types are forbidden in the backend. The source check catches an unused import,
# and jdeps catches a wildcard or fully qualified use.
function Test-BackendBoundary([string]$classes) {
    $screen='android\.(view|widget|webkit|animation|transition|hardware\.biometrics)\.|android\.app\.(\w*Activity\b|\w*Dialog\b|\w*Fragment\b)'
    $bad=@(Get-ChildItem -Path $engine -Recurse -Filter '*.java' |
        Select-String -Pattern "^\s*import\s+(static\s+)?($screen)" |
        ForEach-Object {"$($_.Path):$($_.LineNumber) $($_.Line.Trim())"})
    $found=& jdeps --multi-release base -verbose:class -cp $jar $classes
    if($LASTEXITCODE){throw 'jdeps failed'}
    # MediaCodec takes a Surface argument. It is not a screen type.
    $bad+=@($found | Where-Object {$_ -match "->\s+($screen)" -and $_ -notmatch 'android\.view\.Surface\s'} | ForEach-Object {$_.Trim()})
    if($bad){throw "Forbidden screen code in the backend:`n$($bad -join "`n")"}
}

# We open UiAutomation without accessibility, so getServiceInfo() on it always throws and would end
# every voicemail session. No Device source may call it.
function Test-DeviceAutomation {
    $bad=@(Get-ChildItem -Path "$engine/device","$engine/experimental","$ui/device" -Recurse -Filter '*.java' |
        Select-String -Pattern '(\.|::)\s*getServiceInfo\b' |
        ForEach-Object {"$($_.Path):$($_.LineNumber) $($_.Line.Trim())"})
    if($bad){throw "Device code must not call UiAutomation.getServiceInfo():`n$($bad -join "`n")"}
}

function Build-IrisPackage([bool]$device) {
    $b="build/"+[guid]::NewGuid()
    New-Item -ItemType Directory "$b/classes" -Force | Out-Null
    $manifest="$ui/AndroidManifest.xml"
    $dirs=@("$engine/main/java","$ui/main/java",$b)
    $target="build/Iris.apk"
    $classes="build/iris-classes.jar"
    if($device){
        Test-DeviceAutomation
        $target="build/Iris-Device.apk"
        $classes="build/iris-device-classes.jar"
        $dirs+=@("$engine/device/java","$engine/experimental/java","$engine/experimental/android","$ui/device/java")
        $xml=Get-Content -Raw -Encoding UTF8 -LiteralPath $manifest
        $xml=$xml.Replace('package="app.iris"','package="app.iris.device"').Replace('android:name=".','android:name="app.iris.')
        $xml=$xml.Replace('app.iris.vcards','app.iris.device.vcards').Replace('android:label="Iris"','android:label="Iris Device"')
        $xml=$xml.Replace('minSdkVersion="29"','minSdkVersion="34"').Replace('versionName="0.37"','versionName="0.37-device"')
        $extra='<uses-permission android:name="android.permission.MODIFY_PHONE_STATE"/><uses-permission android:name="android.permission.CAPTURE_AUDIO_OUTPUT"/><uses-permission android:name="android.permission.READ_PHONE_NUMBERS"/><uses-permission android:name="android.permission.FOREGROUND_SERVICE"/><uses-permission android:name="android.permission.FOREGROUND_SERVICE_PHONE_CALL"/>'
        $xml=$xml.Replace('<queries>',"$extra<queries>")
        $xml=$xml.Replace('<application ', '<instrumentation android:name="app.iris.UsbTrial" android:targetPackage="app.iris.device" android:label="Iris one-call test"/><application ')
        $xml=$xml.Replace('</application>', '<receiver android:name="app.iris.TrialStatus" android:exported="true" android:permission="android.permission.DUMP"/><receiver android:name="app.iris.OffWatch" android:exported="false"/><service android:name="app.iris.SessionService" android:exported="false" android:foregroundServiceType="phoneCall"/></application>')
        $manifest="$b/AndroidManifest.xml"
        [IO.File]::WriteAllText((Join-Path $PSScriptRoot $manifest),$xml,[Text.UTF8Encoding]::new($false))
        Copy-Item -LiteralPath $manifest -Destination build/device-manifest.xml -Force
    }else{$dirs+=@("$engine/ordinary/java","$ui/ordinary/java")}
    Invoke-Checked "$bt/aapt2.exe" compile --dir "$ui/res" -o "$b/resources.zip"
    Invoke-Checked "$bt/aapt2.exe" link -I $jar -A "$ui/assets" --manifest $manifest --custom-package app.iris --java $b -o "$b/base.apk" "$b/resources.zip"
    # The backend compiles first and alone, so it cannot lean on a screen.
    $back=@((Get-ChildItem -Path @($dirs | Where-Object {$_ -notlike "$ui/*"}) -Recurse -Filter '*.java').FullName)
    $front=@((Get-ChildItem -Path @($dirs | Where-Object {$_ -like "$ui/*"}) -Recurse -Filter '*.java').FullName)
    Invoke-Checked javac -encoding UTF-8 --release 8 "-Xlint:-options" -classpath "$jar;$qr" -d "$b/classes" @back
    Test-BackendBoundary "$b/classes"
    Invoke-Checked javac -encoding UTF-8 --release 8 "-Xlint:-options" -classpath "$jar;$qr;$b/classes" -d "$b/classes" @front
    Invoke-Checked jar cf "$b/code.jar" -C "$b/classes" .
    Invoke-Checked "$bt/d8.bat" --lib $jar --min-api 29 --output $b "$b/code.jar" $qr
    Invoke-Checked jar uf "$b/base.apk" -C $b classes.dex
    Invoke-Checked "$bt/zipalign.exe" -f 4 "$b/base.apk" "$b/aligned.apk"
    Invoke-Checked "$bt/apksigner.bat" sign --ks build/debug.jks --ks-pass pass:android --out $target "$b/aligned.apk"
    Invoke-Checked "$bt/apksigner.bat" verify --verbose $target
    [IO.File]::WriteAllText((Join-Path $PSScriptRoot "$target.sha256"),(Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash,[Text.Encoding]::ASCII)
    Copy-Item -LiteralPath "$b/code.jar" -Destination $classes -Force
}
Build-IrisPackage $false
if($Device){Build-IrisPackage $true}
