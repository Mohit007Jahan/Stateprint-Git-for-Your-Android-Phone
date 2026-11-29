param(
    [ValidateSet("test", "debug", "debugOptimized", "release", "all")]
    [string]$Mode = "debug"
)

$ErrorActionPreference = "Stop"
$env:JAVA_HOME = "C:\Program Files\Java\jdk-19"
$env:ANDROID_HOME = "C:\Android\sdk"
$env:JAVA_TOOL_OPTIONS = "-XX:+UseSerialGC -Xmx256m"
$env:CMAKE_BUILD_PARALLEL_LEVEL = "1"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

Set-Location "$PSScriptRoot\android"

if ($Mode -eq "test" -or $Mode -eq "all") {
    .\gradlew.bat testDebugUnitTest --daemon --console=plain
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

if ($Mode -eq "debug" -or $Mode -eq "all") {
    .\gradlew.bat assembleDebug --daemon --console=plain -PreactNativeArchitectures=arm64-v8a
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "app\build\outputs\apk\debug\Stape Print.apk" -Force
    Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "$PSScriptRoot\Stape Print.apk" -Force
}

if ($Mode -eq "debugOptimized" -or $Mode -eq "all") {
    .\gradlew.bat assembleDebugOptimized --daemon --console=plain "-PreactNativeArchitectures=arm64-v8a,x86_64"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

if ($Mode -eq "release") {
    .\gradlew.bat assembleRelease --daemon --console=plain "-PreactNativeArchitectures=arm64-v8a,x86_64"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
