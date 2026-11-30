$ErrorActionPreference = "Stop"

$jdkDir = "$env:LOCALAPPDATA\Android\jdk-17"
$sdkDir = "$env:LOCALAPPDATA\Android\Sdk"
$localGradle = "$env:LOCALAPPDATA\Android\gradle-8.10.2\bin\gradle.bat"

if (Test-Path "$jdkDir\bin\javac.exe") {
    $env:JAVA_HOME = $jdkDir
    $env:PATH = "$jdkDir\bin;$env:PATH"
}
if (Test-Path $sdkDir) {
    $env:ANDROID_HOME = $sdkDir
    $env:ANDROID_SDK_ROOT = $sdkDir
}

Write-Host "Building KotoFloat Debug APK..." -ForegroundColor Cyan
if (Test-Path $localGradle) {
    & $localGradle assembleDebug --no-daemon
} else {
    & "$PSScriptRoot\gradlew.bat" assembleDebug --no-daemon
}

$apkPath = Join-Path $PSScriptRoot "app\build\outputs\apk\debug\app-debug.apk"
if (Test-Path $apkPath) {
    $sizeMb = [math]::Round((Get-Item $apkPath).Length / 1MB, 2)
    Write-Host "`nBuild succeeded! APK ($sizeMb MB):" -ForegroundColor Green
    Write-Host $apkPath -ForegroundColor Yellow
}
