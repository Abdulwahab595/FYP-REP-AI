param([string]$InputDirectory, [string]$OutputDirectory, [switch]$SkipCompile)
$ErrorActionPreference = 'Stop'
$squatProject = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..\..')).Path
$squatWorkspace = (Resolve-Path -LiteralPath (Join-Path $squatProject '..\..')).Path
$squatCompiler = Get-Content -LiteralPath (Join-Path $squatWorkspace 'work\curl-kotlin-checks\latest-run.json') -Raw | ConvertFrom-Json
$squatLibraries = (($squatCompiler.runtimeClasspath -split ';') | Where-Object { $_.EndsWith('.jar') }) -join ';'
$squatClasses = Join-Path $squatWorkspace 'work\squat-kotlin-checks\classes'
$squatConfig = Join-Path $squatProject 'ml\config\squat_observer_v1.json'
$squatSources = @(
    (Join-Path $squatProject 'android\app\src\main\java\com\repai\dataset\armcheck\CurlCycleObserver.kt'),
    (Join-Path $PSScriptRoot 'ExportSquatCycles.kt'),
    (Join-Path $PSScriptRoot 'CheckSquatObserver.kt')
)
$squatProvenance = Join-Path $squatWorkspace 'work\squat-kotlin-checks\compiled-sources.json'
New-Item -ItemType Directory -Force -Path $squatClasses | Out-Null
if (-not $SkipCompile) {
    & $squatCompiler.java -cp $squatCompiler.compilerClasspath org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 11 -classpath $squatLibraries -d $squatClasses @squatSources
    if ($LASTEXITCODE -ne 0) { throw 'Squat observer helper compilation failed.' }
    & $squatCompiler.java -cp "$squatClasses;$squatLibraries" com.repai.dataset.armcheck.CheckSquatObserver $squatConfig
    if ($LASTEXITCODE -ne 0) { throw 'Squat observer state checks failed.' }
    @{sources=@($squatSources | ForEach-Object { @{path=$_;sha256=(Get-FileHash -LiteralPath $_ -Algorithm SHA256).Hash.ToLower()} })} |
        ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $squatProvenance -Encoding utf8
} else {
    $squatRecorded = Get-Content -LiteralPath $squatProvenance -Raw | ConvertFrom-Json
    foreach ($source in $squatRecorded.sources) {
        if ((Get-FileHash -LiteralPath $source.path -Algorithm SHA256).Hash.ToLower() -ne $source.sha256) {
            throw 'Squat helper source changed; recompile before replay.'
        }
    }
}
if ($InputDirectory -and $OutputDirectory) {
    & $squatCompiler.java -cp "$squatClasses;$squatLibraries" com.repai.dataset.armcheck.ExportSquatCyclesKt $InputDirectory $OutputDirectory $squatConfig
    if ($LASTEXITCODE -ne 0) { throw 'Squat cycle replay failed.' }
}
