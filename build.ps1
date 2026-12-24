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

# The Wireless debugging client for Iris Device. Every file is pinned. See docs/third-party.md.
# R8 keeps only what Iris uses and removes the library's logging. The result is reused until the rules change.
$client="build/adb-client"
$parts=@(
    @('libadb-android-3.1.1.aar','https://jitpack.io/com/github/MuntashirAkon/libadb-android/3.1.1/libadb-android-3.1.1.aar','E6FCB495A20A507CA4A125AFC9C554E838A84B3A15FBCC29F7DEAFD0F88BBB58'),
    @('spake2-android-2.2.1.aar','https://jitpack.io/com/github/MuntashirAkon/spake2-java/spake2-android/2.2.1/spake2-android-2.2.1.aar','8798FB6C04B5D53A6307ED9481E9AFE563227ABD4E8B9E917C8514FA850071BB'),
    @('bcprov-jdk15to18-1.81.jar','https://repo1.maven.org/maven2/org/bouncycastle/bcprov-jdk15to18/1.81/bcprov-jdk15to18-1.81.jar','0EF9C4D9536719AAA1C92A7C694D87981FA9D4D64DD9479CC322A08AEBBC651E'),
    @('conscrypt-android-2.5.3.aar','https://repo1.maven.org/maven2/org/conscrypt/conscrypt-android/2.5.3/conscrypt-android-2.5.3.aar','551AE4E301C571760D1791E647DB6ED1DCB10D34DCAE7AA12B67F220F2CE98D1')
)
function Get-AdbClient {
    New-Item -ItemType Directory -Force $client | Out-Null
    foreach($part in $parts){
        $file="$client/$($part[0])"
        if(!(Test-Path $file)){Invoke-WebRequest $part[1] -OutFile $file}
        if((Get-FileHash $file).Hash -ne $part[2]){throw "Unexpected contents of $($part[0])"}
    }
    $rules=(Get-FileHash tools/adb-client.pro).Hash
    if((Test-Path "$client/rules.txt") -and (Get-Content "$client/rules.txt") -eq $rules){return}
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $jars=@()
    foreach($part in $parts){
        $file="$client/$($part[0])"
        if($file -notlike '*.aar'){$jars+=$file;continue}
        $archive=[IO.Compression.ZipFile]::OpenRead((Resolve-Path $file))
        try{
            foreach($entry in $archive.Entries){
                if($entry.FullName -eq 'classes.jar'){
                    [IO.Compression.ZipFileExtensions]::ExtractToFile($entry,"$PSScriptRoot/$file.jar",$true);$jars+="$file.jar"
                }elseif($entry.FullName -match '^jni/(arm64-v8a|armeabi-v7a|x86_64)/lib\w+\.so$'){
                    New-Item -ItemType Directory -Force "$client/lib/$($Matches[1])" | Out-Null
                    [IO.Compression.ZipFileExtensions]::ExtractToFile($entry,"$PSScriptRoot/$client/lib/$($Matches[1])/$($entry.Name)",$true)
                }
            }
        }finally{$archive.Dispose()}
    }
    Invoke-Checked java -cp "$bt/lib/d8.jar" com.android.tools.r8.R8 --classfile --release --lib $jar --pg-conf tools/adb-client.pro --output "$client/client.jar" @jars
    Set-Content "$client/rules.txt" $rules
}
# LocalAdb is the only way to the network, and it reaches this phone only.
function Test-DeviceNetwork([string]$classes) {
    $net='java\.net\.(Socket|ServerSocket|DatagramSocket|MulticastSocket|URL|URLConnection|HttpURLConnection|SocketImpl)\s|java\.nio\.channels\.\w*(Socket|Datagram)\w*\s|javax\.net\.|android\.net\.(http|LocalSocket|LocalServerSocket)|android\.webkit\.|android\.app\.DownloadManager\s|android\.net\.Network\s'
    $found=@(& jdeps --multi-release base -verbose:class -cp "$jar;$client/client.jar" $classes)
    if($LASTEXITCODE){throw 'jdeps failed'}
    $from='';$bad=@()
    foreach($line in $found){
        if($line -match '^\s+(app\.iris\.\S+)'){$from=$Matches[1]}
        if($line -match "->\s+($net)" -and !($from -eq 'app.iris.Phones' -and $line -match 'android\.net\.Network\s')){$bad+="$from $($line.Trim())"}
        if($line -match '->\s+(io\.github\.muntashirakon|org\.conscrypt|org\.bouncycastle)' -and
            $from -notin 'app.iris.LocalAdb','app.iris.Starter','app.iris.AdbKey'){$bad+="$from $($line.Trim())"}
    }
    if($bad){throw "Only LocalAdb may use the network:`n$($bad -join "`n")"}
}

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
    $assets="$ui/assets"
    $libs=$qr
    if($device){
        Test-DeviceAutomation
        Get-AdbClient
        $libs="$client/client.jar"
        # The phone's own shell copies the watcher out of the installed app.
        $assets="$b/assets"
        Copy-Item -Recurse "$ui/assets" $assets
        $script=[IO.File]::ReadAllText("$PSScriptRoot/iris-watch.sh").Replace("`r`n","`n")
        if(!$script.EndsWith("`n# end`n")){throw 'iris-watch.sh must end with its end mark'}
        [IO.File]::WriteAllText("$PSScriptRoot/$assets/iris-watch.sh",$script,[Text.UTF8Encoding]::new($false))
        $target="build/Iris-Device.apk"
        $classes="build/iris-device-classes.jar"
        $dirs+=@("$engine/device/java","$engine/experimental/java","$engine/experimental/android","$ui/device/java")
        $xml=Get-Content -Raw -Encoding UTF8 -LiteralPath $manifest
        $xml=$xml.Replace('package="app.iris"','package="app.iris.device"').Replace('android:name=".','android:name="app.iris.')
        $xml=$xml.Replace('app.iris.vcards','app.iris.device.vcards').Replace('android:label="Iris"','android:label="Iris Device"')
        $xml=$xml.Replace('minSdkVersion="29"','minSdkVersion="34"').Replace('versionName="0.37"','versionName="0.37-device"')
        $extra='<uses-permission android:name="android.permission.MODIFY_PHONE_STATE"/><uses-permission android:name="android.permission.CAPTURE_AUDIO_OUTPUT"/><uses-permission android:name="android.permission.READ_PHONE_NUMBERS"/><uses-permission android:name="android.permission.FOREGROUND_SERVICE"/><uses-permission android:name="android.permission.FOREGROUND_SERVICE_PHONE_CALL"/><uses-permission android:name="android.permission.INTERNET"/><uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/><uses-permission android:name="android.permission.WRITE_SECURE_SETTINGS"/><uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/><uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"/>'
        $xml=$xml.Replace('<queries>',"$extra<queries>")
        $xml=$xml.Replace('<application ', '<instrumentation android:name="app.iris.UsbTrial" android:targetPackage="app.iris.device" android:label="Iris one-call test"/><application android:extractNativeLibs="true" ')
        $xml=$xml.Replace('</application>', '<receiver android:name="app.iris.TrialStatus" android:exported="true" android:permission="android.permission.DUMP"/><receiver android:name="app.iris.OffWatch" android:exported="false"/><service android:name="app.iris.SessionService" android:exported="false" android:foregroundServiceType="phoneCall"/><receiver android:name="app.iris.StarterReceiver" android:exported="false"><intent-filter><action android:name="android.intent.action.BOOT_COMPLETED"/></intent-filter></receiver></application>')
        $manifest="$b/AndroidManifest.xml"
        [IO.File]::WriteAllText((Join-Path $PSScriptRoot $manifest),$xml,[Text.UTF8Encoding]::new($false))
        Copy-Item -LiteralPath $manifest -Destination build/device-manifest.xml -Force
    }else{$dirs+=@("$engine/ordinary/java","$ui/ordinary/java")}
    Invoke-Checked "$bt/aapt2.exe" compile --dir "$ui/res" -o "$b/resources.zip"
    Invoke-Checked "$bt/aapt2.exe" link -I $jar -A $assets --manifest $manifest --custom-package app.iris --java $b -o "$b/base.apk" "$b/resources.zip"
    # The backend compiles first and alone, so it cannot lean on a screen.
    $back=@((Get-ChildItem -Path @($dirs | Where-Object {$_ -notlike "$ui/*"}) -Recurse -Filter '*.java').FullName)
    $front=@((Get-ChildItem -Path @($dirs | Where-Object {$_ -like "$ui/*"}) -Recurse -Filter '*.java').FullName)
    Invoke-Checked javac -encoding UTF-8 --release 8 "-Xlint:-options" -classpath "$jar;$qr;$libs" -d "$b/classes" @back
    Test-BackendBoundary "$b/classes"
    if($device){Test-DeviceNetwork "$b/classes"}
    Invoke-Checked javac -encoding UTF-8 --release 8 "-Xlint:-options" -classpath "$jar;$qr;$libs;$b/classes" -d "$b/classes" @front
    Invoke-Checked jar cf "$b/code.jar" -C "$b/classes" .
    Invoke-Checked "$bt/d8.bat" --lib $jar --min-api 29 --output $b "$b/code.jar" @(@($qr,$libs) | Select-Object -Unique)
    Invoke-Checked jar uf "$b/base.apk" -C $b classes.dex
    if($device){Invoke-Checked jar uf "$b/base.apk" -C $client lib}
    Invoke-Checked "$bt/zipalign.exe" -f 4 "$b/base.apk" "$b/aligned.apk"
    Invoke-Checked "$bt/apksigner.bat" sign --ks build/debug.jks --ks-pass pass:android --out $target "$b/aligned.apk"
    Invoke-Checked "$bt/apksigner.bat" verify --verbose $target
    [IO.File]::WriteAllText((Join-Path $PSScriptRoot "$target.sha256"),(Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash,[Text.Encoding]::ASCII)
    Copy-Item -LiteralPath "$b/code.jar" -Destination $classes -Force
}
Build-IrisPackage $false
if($Device){Build-IrisPackage $true}
