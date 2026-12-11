param(
  [string]$Sdk = "$env:LOCALAPPDATA/Android/Sdk",
  [string]$Java = "C:/Program Files/Java/jdk-21",
  [string]$BuildDir = "$PSScriptRoot/app/build/manual"
)
$ErrorActionPreference = 'Stop'
$tools = Join-Path $Sdk 'build-tools/35.0.0'
$androidJar = Join-Path $Sdk 'platforms/android-35/android.jar'
$source = Join-Path $PSScriptRoot 'app/src/main'
New-Item -ItemType Directory -Force -Path $BuildDir,"$BuildDir/gen","$BuildDir/classes","$BuildDir/dex" | Out-Null
$manifest = (Get-Content -Raw -LiteralPath "$source/AndroidManifest.xml").Replace('${cleartext}', 'true').Replace('package="com.ledgerly.app"','package="com.ledgerly.app.debug" android:versionCode="1" android:versionName="0.1.0"').Replace('android:name=".MainActivity"','android:name="com.ledgerly.app.MainActivity"').Replace('android:label="Ledgerly"','android:label="Ledgerly Local"').Replace('<application ', '<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><application android:debuggable="true" ')
Set-Content -LiteralPath "$BuildDir/AndroidManifest.xml" -Value $manifest -Encoding utf8
& "$tools/aapt2.exe" compile --dir "$source/res" -o "$BuildDir/resources.zip"
if($LASTEXITCODE -ne 0){throw 'Resource compilation failed'}
& "$tools/aapt2.exe" link -o "$BuildDir/unsigned.apk" -I $androidJar --manifest "$BuildDir/AndroidManifest.xml" --java "$BuildDir/gen" "$BuildDir/resources.zip"
if($LASTEXITCODE -ne 0){throw 'Resource linking failed'}
$javaSources = @(Get-ChildItem -LiteralPath "$source/java" -Recurse -Filter '*.java' | Select-Object -ExpandProperty FullName) + @(Get-ChildItem -LiteralPath "$BuildDir/gen" -Recurse -Filter '*.java' | Select-Object -ExpandProperty FullName)
& "$Java/bin/javac.exe" -encoding UTF-8 -source 8 -target 8 -classpath $androidJar -d "$BuildDir/classes" @javaSources
if($LASTEXITCODE -ne 0){throw 'Java compilation failed'}
& "$Java/bin/jar.exe" cf "$BuildDir/classes.jar" -C "$BuildDir/classes" .
& "$Java/bin/java.exe" -cp "$tools/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $androidJar --output "$BuildDir/dex" "$BuildDir/classes.jar"
if($LASTEXITCODE -ne 0){throw 'DEX compilation failed'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$BuildDir/unsigned.apk", 'Update')
try { [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$BuildDir/dex/classes.dex",'classes.dex') | Out-Null } finally { $zip.Dispose() }
& "$tools/zipalign.exe" -f 4 "$BuildDir/unsigned.apk" "$BuildDir/aligned.apk"
if($LASTEXITCODE -ne 0){throw 'Zip alignment failed'}
if(-not (Test-Path -LiteralPath "$BuildDir/debug.keystore")){
  & "$Java/bin/keytool.exe" -genkeypair -keystore "$BuildDir/debug.keystore" -storepass android -keypass android -alias androiddebugkey -dname 'CN=Ledgerly Local Test,O=Local,C=IN' -keyalg RSA -keysize 2048 -validity 10000
  if($LASTEXITCODE -ne 0){throw 'Debug signing key creation failed'}
}
& "$Java/bin/java.exe" -jar "$tools/lib/apksigner.jar" sign --ks "$BuildDir/debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$BuildDir/ledgerly-debug.apk" "$BuildDir/aligned.apk"
if($LASTEXITCODE -ne 0){throw 'APK signing failed'}
& "$Java/bin/java.exe" -jar "$tools/lib/apksigner.jar" verify --verbose "$BuildDir/ledgerly-debug.apk"
if($LASTEXITCODE -ne 0){throw 'APK signature verification failed'}
Write-Output "Local test APK: $BuildDir/ledgerly-debug.apk"
