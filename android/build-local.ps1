param([string]$Java = 'C:/Program Files/Java/jdk-21')
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME=$Java
$env:ANDROID_HOME="$env:LOCALAPPDATA/Android/Sdk"
Push-Location $PSScriptRoot
try {
    & ./gradlew.bat --no-daemon :app:assembleDebug :app:testDebugUnitTest
    if ($LASTEXITCODE -ne 0) { throw 'Native Android build failed. See Gradle output.' }
    Write-Output "Native test APK: $PSScriptRoot/app/build/outputs/apk/debug/app-debug.apk"
} finally { Pop-Location }
