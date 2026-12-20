$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{"$env:LOCALAPPDATA\Android\Sdk"}
$bt="$sdk\build-tools\36.0.0"
$jar="$sdk\platforms\android-37.0\android.jar"
if(!$env:JAVA_HOME){$env:JAVA_HOME="C:\Program Files\Android\Android Studio1\jbr"}
$env:Path="$env:JAVA_HOME\bin;$env:Path"
function Invoke-Checked($exe){ & $exe @args; if($LASTEXITCODE){throw "$exe failed"} }
$src="app/src/main"
$b="build/"+[guid]::NewGuid()
New-Item -ItemType Directory "$b/classes" -Force | Out-Null
Invoke-Checked "$bt/aapt2.exe" compile --dir "$src/res" -o "$b/resources.zip"
Invoke-Checked "$bt/aapt2.exe" link -I $jar --manifest "$src/AndroidManifest.xml" --java $b -o "$b/base.apk" "$b/resources.zip"
$files=(Get-ChildItem "$src/java",$b -Recurse -Filter '*.java').FullName
Invoke-Checked javac -encoding UTF-8 --release 8 -classpath $jar -d "$b/classes" @files
Invoke-Checked jar cf "$b/code.jar" -C "$b/classes" .
Invoke-Checked "$bt/d8.bat" --lib $jar --min-api 29 --output $b "$b/code.jar"
Invoke-Checked jar uf "$b/base.apk" -C $b classes.dex
Invoke-Checked "$bt/zipalign.exe" -f 4 "$b/base.apk" "$b/aligned.apk"
if(!(Test-Path build/debug.jks)){Invoke-Checked keytool -genkeypair -keystore build/debug.jks -storepass android -keypass android -alias iris -dname "CN=Iris Test" -keyalg RSA -validity 10000}
Invoke-Checked "$bt/apksigner.bat" sign --ks build/debug.jks --ks-pass pass:android --out build/Iris.apk "$b/aligned.apk"
Invoke-Checked "$bt/apksigner.bat" verify --verbose build/Iris.apk

