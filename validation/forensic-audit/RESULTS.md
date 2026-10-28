# Phase 16 — Corrective forensic audit

Date: 2026-10-27 (America/New_York). Product implementation commits: `00cac0f5` and `9ed2d0cd`.
Status: functional repairs verified on the existing Android 15 installation; measured live-playback limitations remain. This is not a blanket regression-free claim.

Checkpoints: `codex/forensic-checkpoint-20261027`; product start `9ff85483`, outer start `5855d24b`. Both worktrees were clean at entry. The frozen outer app was not changed. No push or pull request.

## Build and tests

From the workspace root:

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
& .\radiodroid-modern\gradlew.bat -p radiodroid-modern :app:testFreeDebugUnitTest :app:lintFreeDebug :app:assembleFreeDebug :app:assemblePlayDebug :app:assembleFreeDebugAndroidTest --console=plain
```

Result: 894 JVM tests / 105 suites, zero failures/errors/skips; lint no Error/Fatal issues, existing warnings remain; both APKs and test APK built. `build-network-committed.log`: BUILD SUCCESSFUL in 34s. Earlier failures remain in build logs. Initial cached baseline is not an independent rerun.

Direct instrumentation (no orchestrator, preserveUserData=true, clearPackageData=false) ran IcyDataSourceContractTest, ImportIdentityContractTest, MigrationTest, StationFtsDatabaseTest and NetworkMonitorContractTest: OK (17 tests), `instrumented-network-final.log`. No `pm clear`, uninstall, destructive migration or default data-clearing connectedAndroidTest was used. Failed initial instrumentation evidence is retained and explained in the outer reports.

## Device and data

`adb install -r -t ...RadioDroid-free-debug-DEV-0.86.912-morckx-9ed2d0cd.apk`: Success. Force-stop and launcher restart retained 188 imports, 10 Favorites, 19 station History entries, 113 track-history rows and all target UUIDs. Saved deleted flags: zero. Original counts were 185/9/16/113; increases are the three intentional imports, one Favorite and playback History additions. The original twelve false History flags were repaired in place.

Real UI authentication loaded 13,600 channels. Three picks across separate filters reimported with parsed=13600, selected=3, added=0, existing=3, updated=0, failed=0. Normal global search shows the private imports first without merging different sources by name; all three were played from search. Offline Grateful search also exposed the imported row after Wi-Fi/mobile were disabled; original enabled states were restored.

Safe screenshots under screenshots/ cover Search, Favorites, History, Imported and Import in light/dark. Mini-player controls, artwork, name and live metadata are visible above navigation. Existing phase-13 layout needed no new repair. Follow the system theme restored. Fresh xmplaylist metadata changes were observed on Pearl Jam and Hits 1.

## Playback evidence and limits

See the outer XM_PLAYBACK_COMPARISON.md for exact durations/counters and measurement semantics. Numeric logs distinguish renderer start, state time, sampled progression, underruns, timestamp errors and actual reconnect attempts. Pearl Jam exposes timestamp/sink discontinuities. Hits 1 recovered through one transport reconnect. The exact Pearl Jam URL was also tested in installed OpenRadio+ on this phone/network; its live sample ended at automatic ClosedRadio fallback after 394.454 seconds and was stopped. Post-fallback output is excluded.

The first Grateful post-redirect archive is empty; it is not presented as raw proof. A final committed-build continuous sample is captured separately. Controlled network interruption is logged separately from uninterrupted runs.

The current phone data was backed up with Windows CurrentUser DPAPI before updates. Private backups stay outside the repository. No account values or authenticated stream URLs belong in exported evidence.

## Deliverables

Free APK: app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-9ed2d0cd.apk (17,359,623 bytes).
Play APK: app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.912-morckx-9ed2d0cd.apk (18,761,833 bytes).

Workspace reports: outer validation/forensic-audit/CODEX_FORENSIC_AUDIT.md, XTREAM_AND_STATION_IDENTITY_TESTS.md, XM_PLAYBACK_COMPARISON.md, REGRESSION_RESULTS.md. The regression matrix marks head-unit/recording/alarm/Cast/release/API-matrix checks that were not freshly verified.

## Repaired controlled interruption

The first 45-second interruption exposed a wrong-thread process crash in NetworkMonitor -> ExoPlayerWrapper.reopenStream. The original network-interruption.json, grateful-network-recovery.jsonl and network-crash-sanitized.json remain as failed evidence. Repair 9ed2d0cd posts connectivity callbacks to the application main looper and cancels queued delivery after unregister; four JVM lifecycle/owner-thread tests and the real Android callback contract pass.

The repaired APK was installed in place and the test repeated after verified renderer progress. Wi-Fi/mobile were disabled for 45.297 seconds, then their original enabled states restored. PID 28551 remained the same before interruption, after restoration and at the final progress sample. One reconnect attempt completed; the first recovered-renderer metric was observed within 35.555 seconds after restoration. Its error-to-renderer recovery_ms was 77.302 seconds, including the offline wait. Sampled media progress subsequently increased from 45.260 to 101.233 seconds. There were zero extractor/decoder/timestamp errors and zero unexpected stops in the repaired trace. No Play tap or manual restart was used to recover.

Evidence: network-fixed-interruption.json, network-fixed-playback.jsonl, network-fixed-progress-tail.jsonl and network-fixed-summary.json. This confirms automatic recovery but also a substantial remaining recovery delay; it is not instant recovery or an acoustic measurement. After the test, playback was intentionally paused, the final APK restarted for persistence checks, the original Follow the system theme retained, and free rotation restored.

The backup comparison in user-data-preservation.json also confirms every original station/Favorite/History UUID retained and all 113 original track-history rows exactly unchanged.
