# Kotlin logic checks and development replay

From the project root, compile the current geometry, counter, cycle observer,
measurement component, replay CLI, and JVM tests without Gradle:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\android\tools\run_kotlin_checks.ps1 -SkipReplay
```

The runner uses the existing workspace Gradle cache for Kotlin 1.9.22, Gson
2.10.1, and JUnit 4.13.2. Set `-CacheDirectory`, `-JdkDirectory`, or
`-BuildDirectory` if those dependencies are elsewhere. It installs nothing and
never uses previously compiled application classes. Only `android.util.Log.d`
is replaced with a no-op implementation for JVM execution.

Each run preserves fresh classes, the exact source SHA-256 hashes, dependency
classpath, and compiler/test logs under `../../work/curl-kotlin-checks/`. Its
`latest-run.json` identifies the current classes and Java executable. The test
report is saved at `docs/curl-kotlin-test-report.json`. The demo suite includes
the saved four-session phone replay fixture and checks every existing counter
update. This does not build an APK or test the camera, Android UI, or a device.

`CurlVideoReplay.kt` is compiled by the same command. To replay a development
landmark file separately with the compiled current sources:

```powershell
$run = Get-Content ..\..\work\curl-kotlin-checks\latest-run.json -Raw | ConvertFrom-Json
& $run.java -Dfile.encoding=UTF-8 -cp $run.runtimeClasspath `
    com.repai.dataset.tools.CurlVideoReplayKt `
    .\ml\data\development\videos\example.landmarks.json `
    .\ml\data\development\video-replays\example.replay.json
```

Omitting `-SkipReplay` from the runner also processes existing
`ml/data/development/videos/*.landmarks.json` files after passing tests; explicit
`-InputDirectory` and `-OutputDirectory` overrides are supported.

The CLI recalculates normalized and pixel-scaled 2D angles from raw landmarks,
replays both physical sides independently, and keeps the original counter
separate from the provisional cycle observer. Its JSON includes every computed
angle/counter step and per-cycle measurement summaries; raw landmarks remain in
the referenced input file, whose SHA-256 is recorded. Neither filenames nor
observed cycles are used as physical-arm, rep-count, or form ground truth.
