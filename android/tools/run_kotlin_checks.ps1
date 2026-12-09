<#
.SYNOPSIS
Compile the current curl sources, run their JVM tests, and optionally replay video landmarks.
.DESCRIPTION
Uses cached Kotlin 1.9.22 and JUnit 4.13.2 jars without Gradle or precompiled app classes.
The only Android substitute is a generated no-op android.util.Log.d implementation.
Each invocation creates a fresh build directory and preserves compilation/test/replay logs.
These checks do not build an APK or exercise the Android camera/UI.
.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\android\tools\run_kotlin_checks.ps1 -SkipReplay
.EXAMPLE
.\android\tools\run_kotlin_checks.ps1 -InputDirectory C:\captures -OutputDirectory C:\replays
.EXAMPLE
.\android\tools\run_kotlin_checks.ps1 -SkipReplay -CacheDirectory C:\cache\curl-gradle-home
#>
[CmdletBinding()]
param(
    [string]$ProjectRoot,
    [string]$JdkDirectory = 'C:\Program Files\Android\Android Studio\jbr',
    [string]$CacheDirectory,
    [string]$BuildDirectory,
    [string]$InputDirectory,
    [string]$OutputDirectory,
    [string]$ReportPath,
    [switch]$SkipReplay
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$utf8 = New-Object System.Text.UTF8Encoding($false)
if (-not $ProjectRoot) { $ProjectRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot) }

function Get-AbsolutePath([string]$Path) {
    return $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Path)
}

function Find-CachedJar([string[]]$Names) {
    foreach ($name in $Names) {
        # Prefer original Maven artifacts, then Gradle's own runtime, over instrumented jars.
        $matches = @($script:cachedJars | Where-Object {
            [System.IO.Path]::GetFileName($_) -eq $name -and $_ -notmatch '[\\/]instrumented[\\/]'
        } | Sort-Object @{ Expression = { if ($_ -match '[\\/]modules-2[\\/]') { 0 } else { 1 } } }, @{ Expression = { $_ } })
        if ($matches.Count -gt 0) { return $matches[0] }
    }
    throw "Missing cached dependency ($($Names -join ', ')). Populate the Gradle cache or pass -CacheDirectory."
}

function Invoke-JavaLogged([string[]]$Arguments, [string]$LogPath, [string]$Label) {
    # Windows PowerShell treats native stderr (including compiler warnings) as errors.
    # Capture both streams and judge success by Java's exit code instead.
    $savedPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $lines = @(& $script:javaExecutable @Arguments 2>&1 | ForEach-Object { $_.ToString() })
        $exitCode = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $savedPreference
    }
    [System.IO.File]::WriteAllLines($LogPath, [string[]]$lines, $script:utf8)
    foreach ($line in $lines) { Write-Host $line }
    if ($exitCode -ne 0) { throw "$Label failed (exit $exitCode). See $LogPath" }
}

$ProjectRoot = (Resolve-Path -LiteralPath $ProjectRoot).Path
$workspaceDirectory = Get-AbsolutePath (Join-Path $ProjectRoot '..\..')
if (-not $CacheDirectory) { $CacheDirectory = Join-Path $workspaceDirectory 'work\curl-gradle-home' }
if (-not $BuildDirectory) { $BuildDirectory = Join-Path $workspaceDirectory 'work\curl-kotlin-checks' }
if (-not $OutputDirectory) { $OutputDirectory = Join-Path $ProjectRoot 'ml\data\development\video-replays' }
if (-not $ReportPath) { $ReportPath = Join-Path $ProjectRoot 'docs\curl-kotlin-test-report.json' }
$explicitInput = -not [string]::IsNullOrWhiteSpace($InputDirectory)
if (-not $explicitInput) { $InputDirectory = Join-Path $ProjectRoot 'ml\data\development\videos' }
$CacheDirectory = (Resolve-Path -LiteralPath $CacheDirectory).Path
$BuildDirectory = Get-AbsolutePath $BuildDirectory
$InputDirectory = Get-AbsolutePath $InputDirectory
$OutputDirectory = Get-AbsolutePath $OutputDirectory
$ReportPath = Get-AbsolutePath $ReportPath
$javaExecutable = Join-Path $JdkDirectory 'bin\java.exe'
if (-not (Test-Path -LiteralPath $javaExecutable -PathType Leaf)) {
    throw "Java was not found at $javaExecutable. Pass -JdkDirectory with a JDK 11 or newer."
}

$rg = Get-Command rg -CommandType Application -ErrorAction SilentlyContinue
if ($rg) {
    $cachedJars = @(& $rg.Source --files --hidden --no-ignore -g '*.jar' -- $CacheDirectory)
    if ($LASTEXITCODE -ne 0) { throw "Could not discover cached jars under $CacheDirectory." }
}
else {
    $cachedJars = @(Get-ChildItem -LiteralPath $CacheDirectory -Recurse -File -Filter '*.jar' | ForEach-Object { $_.FullName })
}
$compiler = Find-CachedJar @('kotlin-compiler-embeddable-1.9.22.jar')
$stdlib = Find-CachedJar @('kotlin-stdlib-1.9.22.jar')
$scriptRuntime = Find-CachedJar @('kotlin-script-runtime-1.9.22.jar')
$reflection = Find-CachedJar @('kotlin-reflect-1.9.0.jar')
$trove = Find-CachedJar @('trove4j-1.0.20200330.jar')
$annotations = Find-CachedJar @('annotations-24.0.1.jar', 'jetified-annotations-23.0.0.jar')
$gson = Find-CachedJar @('gson-2.10.1.jar', 'jetified-gson-2.10.1.jar')
$junit = Find-CachedJar @('junit-4.13.2.jar')
$hamcrest = Find-CachedJar @('hamcrest-core-1.3.jar')

$sourceRoot = Join-Path $ProjectRoot 'android\app\src\main\java\com\repai\dataset'
$sourceFiles = @(
    (Join-Path $sourceRoot 'armcheck\ArmCheckCore.kt'),
    (Join-Path $sourceRoot 'rep\RepDetector.kt'),
    (Join-Path $sourceRoot 'rep\CurlRepDetector.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlDemoPresentation.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlSetReview.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlMovementReview.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlVideoTiming.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlVideoRange.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlCoachGuidance.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlRepMeasurements.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlPendingReturn.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlFormAssessment.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlLearnedMath.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlLearnedInput.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlLearnedModels.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlCoachingPolicy.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlSpeechPolicy.kt'),
    (Join-Path $sourceRoot 'armcheck\CurlCoachSession.kt')
)
$observer = Join-Path $sourceRoot 'armcheck\CurlCycleObserver.kt'
if (Test-Path -LiteralPath $observer -PathType Leaf) { $sourceFiles += $observer }
$replayCli = Join-Path $ProjectRoot 'android\tools\CurlVideoReplay.kt'
$sourceFiles += $replayCli
$testRoot = Join-Path $ProjectRoot 'android\app\src\test\java\com\repai\dataset'
$testFiles = @(Get-ChildItem -LiteralPath (Join-Path $testRoot 'armcheck') -Recurse -File -Filter '*Test.kt' |
    Sort-Object FullName | ForEach-Object { $_.FullName })
$testFiles += Join-Path $testRoot 'ExampleUnitTest.kt'
$sourceFiles += $testFiles
foreach ($source in $sourceFiles) {
    if (-not (Test-Path -LiteralPath $source -PathType Leaf)) { throw "Required Kotlin source is missing: $source" }
}
$testSuites = @($testFiles | ForEach-Object {
    $source = Get-Content -LiteralPath $_ -Raw
    $package = [regex]::Match($source, '(?m)^\s*package\s+([A-Za-z_][\w.]*)')
    if (-not $package.Success) { throw "No Kotlin package found in $_" }
    $package.Groups[1].Value + '.' + [System.IO.Path]::GetFileNameWithoutExtension($_)
})

$runName = (Get-Date -Format 'yyyyMMdd-HHmmss-fff') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$runDirectory = Join-Path $BuildDirectory $runName
$classesDirectory = Join-Path $runDirectory 'classes'
[System.IO.Directory]::CreateDirectory($classesDirectory) | Out-Null
$logStub = Join-Path $runDirectory 'Log.kt'
[System.IO.File]::WriteAllText($logStub, @'
package android.util

object Log {
    @Suppress("UNUSED_PARAMETER")
    @JvmStatic fun d(tag: String, message: String): Int = 0
}
'@, $utf8)
$sourceFiles += $logStub
$testReporter = Join-Path $runDirectory 'JvmTestReport.kt'
[System.IO.File]::WriteAllText($testReporter, @'
package com.repai.dataset.tools

import com.google.gson.GsonBuilder
import java.io.File
import org.junit.runner.JUnitCore
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    require(args.size >= 2) { "Expected report path and test classes." }
    val suites = args.drop(1).map { name ->
        val result = JUnitCore().run(Class.forName(name))
        println("$name: ${result.runCount} tests, ${result.failureCount} failures, ${result.ignoreCount} ignored")
        result.failures.forEach { println(it.trace) }
        linkedMapOf<String, Any>("name" to name, "tests" to result.runCount,
            "failures" to result.failureCount, "ignored" to result.ignoreCount,
            "time_ms" to result.runTime, "failure_details" to result.failures.map {
                mapOf("description" to it.description.toString(), "message" to (it.message ?: ""), "trace" to it.trace)
            })
    }
    val tests = suites.sumOf { it.getValue("tests") as Int }
    val failures = suites.sumOf { it.getValue("failures") as Int }
    val report = linkedMapOf<String, Any>(
        "schema_version" to "direct-kotlin-jvm-validation-v1",
        "completed_at_utc" to java.time.Instant.now().toString(),
        "run_manifest" to System.getProperty("curl.run.manifest"),
        "method" to "Compile current Kotlin sources with Kotlin 1.9.22; JUnit 4.13.2; only android.util.Log.d replaced with no-op.",
        "scope" to "JVM logic and phone JSON replay only; no APK, camera, UI, or physical-device test.",
        "tests" to tests, "failures" to failures, "passed" to (failures == 0), "suites" to suites)
    val file = File(args[0])
    file.parentFile?.mkdirs()
    file.writeText(GsonBuilder().setPrettyPrinting().create().toJson(report) + "\n", Charsets.UTF_8)
    println("Total: $tests tests, $failures failures. Report: ${file.path}")
    if (failures != 0) exitProcess(1)
}
'@, $utf8)
$sourceFiles += $testReporter

$compilerClasspath = @($compiler, $stdlib, $scriptRuntime, $reflection, $trove, $annotations) -join [System.IO.Path]::PathSeparator
$libraries = @($stdlib, $gson, $junit, $hamcrest, $annotations)
$compileClasspath = $libraries -join [System.IO.Path]::PathSeparator
$resourcesDirectory = Join-Path $ProjectRoot 'android\app\src\test\resources'
$runtimeEntries = @($classesDirectory) + $libraries
if (Test-Path -LiteralPath $resourcesDirectory -PathType Container) { $runtimeEntries += $resourcesDirectory }
$runtimeClasspath = $runtimeEntries -join [System.IO.Path]::PathSeparator

$manifest = [ordered]@{
    kotlinVersion = '1.9.22'
    junitVersion = '4.13.2'
    jvmTarget = '11'
    java = $javaExecutable
    project = $ProjectRoot
    sources = $sourceFiles
    suites = $testSuites
    compilerClasspath = $compilerClasspath
    runtimeClasspath = $runtimeClasspath
    replayInputDirectory = $InputDirectory
    replayOutputDirectory = $OutputDirectory
    reportPath = $ReportPath
    classesDirectory = $classesDirectory
    sourceSha256 = @($sourceFiles | ForEach-Object { [ordered]@{ path = $_; sha256 = (Get-FileHash -LiteralPath $_ -Algorithm SHA256).Hash.ToLowerInvariant() } })
    phoneReplayFixtureSha256 = (Get-FileHash -LiteralPath (Join-Path $resourcesDirectory 'curl_phone_replay.json') -Algorithm SHA256).Hash.ToLowerInvariant()
}
[System.IO.File]::WriteAllText((Join-Path $runDirectory 'run-manifest.json'), ($manifest | ConvertTo-Json -Depth 5), $utf8)
[System.IO.File]::WriteAllText((Join-Path $BuildDirectory 'latest-run.json'), ($manifest | ConvertTo-Json -Depth 5), $utf8)
Write-Host "Build and logs: $runDirectory"
Write-Host "Compiling $($sourceFiles.Count) current Kotlin files with Kotlin 1.9.22..."
$compileArguments = @('-Dfile.encoding=UTF-8', '-cp', $compilerClasspath,
    'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-jvm-target', '11',
    '-classpath', $compileClasspath, '-d', $classesDirectory) + $sourceFiles
Invoke-JavaLogged -Arguments $compileArguments -LogPath (Join-Path $runDirectory 'compile.log') -Label 'Kotlin compilation'
Write-Host "Running $($testSuites.Count) JUnit suites..."
$testArguments = @('-Dfile.encoding=UTF-8', ('-Dcurl.run.manifest=' + (Join-Path $runDirectory 'run-manifest.json')),
    '-cp', $runtimeClasspath, 'com.repai.dataset.tools.JvmTestReportKt', $ReportPath) + $testSuites
Invoke-JavaLogged -Arguments $testArguments -LogPath (Join-Path $runDirectory 'tests.log') -Label 'JUnit tests'

if ($SkipReplay) {
    Write-Host 'Tests passed. Replay skipped by request.'
    return
}
if (-not (Test-Path -LiteralPath $InputDirectory -PathType Container)) {
    if ($explicitInput) { throw "Tests passed, but the requested replay input directory does not exist: $InputDirectory" }
    Write-Host 'Tests passed. No default video input directory exists; replay skipped.'
    return
}
$inputs = @(Get-ChildItem -LiteralPath $InputDirectory -File -Filter '*.landmarks.json' | Sort-Object Name)
if ($inputs.Count -eq 0) {
    Write-Host 'Tests passed. No *.landmarks.json inputs found; replay skipped.'
    return
}
[System.IO.Directory]::CreateDirectory($OutputDirectory) | Out-Null
foreach ($inputFile in $inputs) {
    $stem = $inputFile.Name.Substring(0, $inputFile.Name.Length - '.landmarks.json'.Length)
    $outputFile = Join-Path $OutputDirectory ($stem + '.replay.json')
    $replayLog = Join-Path $runDirectory ($stem + '.replay.log')
    Write-Host "Replaying $($inputFile.Name)..."
    Invoke-JavaLogged -Arguments @('-Dfile.encoding=UTF-8', '-cp', $runtimeClasspath,
        'com.repai.dataset.tools.CurlVideoReplayKt', $inputFile.FullName, $outputFile) -LogPath $replayLog -Label "Replay of $($inputFile.Name)"
}
Write-Host "Tests passed; $($inputs.Count) replay(s) saved to $OutputDirectory"
