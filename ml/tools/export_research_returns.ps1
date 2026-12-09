$ErrorActionPreference = 'Stop'
$probeProject = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$probeWorkspace = (Resolve-Path (Join-Path $probeProject '..\..')).Path
$probeManifest = Get-Content -LiteralPath (Join-Path $probeWorkspace 'work\curl-kotlin-checks\latest-run.json') -Raw | ConvertFrom-Json
# Reuse installed compiler/libraries only; compile current resolver source rather
# than trusting old cached classes from an earlier app checkpoint.
$probeLibraries = (($probeManifest.runtimeClasspath -split ';') | Where-Object { $_.EndsWith('.jar') }) -join ';'
$probeClasses = Join-Path $probeWorkspace 'work\single-arm-probe\exporter-classes'
$probeOutput = Join-Path $probeProject 'ml\data\development\single-arm-probe-v1\video-windows'
$probeSources = @(
    (Join-Path $probeProject 'android\app\src\main\java\com\repai\dataset\armcheck\CurlCycleObserver.kt'),
    (Join-Path $probeProject 'android\app\src\main\java\com\repai\dataset\armcheck\CurlPendingReturn.kt'),
    (Join-Path $PSScriptRoot 'ExportResearchReturns.kt')
)
New-Item -ItemType Directory -Force -Path $probeClasses | Out-Null
& 'C:\Program Files\Android\Android Studio\jbr\bin\java.exe' -cp $probeManifest.compilerClasspath org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 -classpath $probeLibraries -d $probeClasses @probeSources
if ($LASTEXITCODE -ne 0) { throw 'Research return exporter compilation failed.' }
& 'C:\Program Files\Android\Android Studio\jbr\bin\java.exe' -cp "$probeClasses;$probeLibraries" com.repai.dataset.armcheck.ExportResearchReturnsKt (Join-Path $probeProject 'ml\data\development\video-replays') $probeOutput
if ($LASTEXITCODE -ne 0) { throw 'Research return export failed.' }
$probeSourceHashes = @($probeSources | ForEach-Object { @{path=$_;sha256=(Get-FileHash -LiteralPath $_ -Algorithm SHA256).Hash.ToLower()} })
@{sources=$probeSourceHashes;purpose='Current resolver research windows; no new pose extraction or app change'} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $probeOutput 'export-provenance.json') -Encoding UTF8
Get-ChildItem -LiteralPath $probeOutput | Select-Object Name,Length
