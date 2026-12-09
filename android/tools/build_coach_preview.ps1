<# Build, JVM-test and lint the Android preview using the existing offline caches.
   Run from any directory. The original debug keystore is required for upgrades.
   This does not install an app or test the physical phone camera/voice. #>
[CmdletBinding()]
param(
    [string]$JdkDirectory = 'C:\Program Files\Android\Android Studio\jbr',
    [string]$SdkDirectory = 'C:\Users\abdul\AppData\Local\Android\Sdk',
    [string]$LogName = 'curl-coach-build.log'
)
$ErrorActionPreference = 'Stop'
$androidDirectory = Split-Path -Parent $PSScriptRoot
$projectDirectory = Split-Path -Parent $androidDirectory
$workspaceDirectory = [System.IO.Path]::GetFullPath((Join-Path $projectDirectory '..\..'))
$workDirectory = Join-Path $workspaceDirectory 'work'
$env:JAVA_HOME = $JdkDirectory
$env:ANDROID_HOME = $SdkDirectory
$env:GRADLE_USER_HOME = Join-Path $workDirectory 'curl-gradle-home'
$env:GRADLE_RO_DEP_CACHE = Join-Path $env:USERPROFILE '.gradle\caches'
$env:ANDROID_USER_HOME = Join-Path $workDirectory 'curl-android-home'
$javaUserDirectory = (Join-Path $workDirectory 'curl-java-home').Replace('\', '/')
$env:JAVA_TOOL_OPTIONS = "-Duser.home=$javaUserDirectory -Djava.net.preferIPv4Stack=true"
if (-not (Test-Path -LiteralPath (Join-Path $env:ANDROID_USER_HOME 'debug.keystore'))) {
    throw 'Existing preview signing key is missing. Restore it before building an update.'
}
$logPath = Join-Path $workDirectory $LogName
Push-Location $androidDirectory
try {
    # Native stderr contains ordinary JVM messages; use the exit code for success.
    $ErrorActionPreference = 'Continue'
    & .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --offline --no-daemon --console=plain --max-workers=2 '-Pkotlin.compiler.execution.strategy=in-process' *> $logPath
    $buildExitCode = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    Get-Content -LiteralPath $logPath -Tail 65
    if ($buildExitCode -ne 0) { throw "Android checks failed. See $logPath" }
    Write-Output "Build, JVM tests and lint passed. APK: $androidDirectory\app\build\outputs\apk\debug\app-debug.apk"
} finally { Pop-Location }
