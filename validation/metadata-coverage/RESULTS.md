# Metadata coverage expansion — results

Date: 2026-10-31. [Implementation and measured station table](../../METADATA_COVERAGE_EXPANSION.md).

## Reproduce checks

From the outer workspace, with JAVA_HOME pointing to the documented JDK17 and ANDROID_HOME/ANDROID_SDK_ROOT to the documented SDK:

```powershell
& .\radiodroid-modern\gradlew.bat -p radiodroid-modern :app:testFreeDebugUnitTest :app:lintFreeDebug :app:assembleFreeDebug :app:assemblePlayDebug :app:assembleFreeDebugAndroidTest --console=plain
```

[verification.txt](verification.txt): BUILD SUCCESSFUL; 950 tests / 115 suites, zero failures/errors. Lint zero Error/Fatal issues, 900 warnings. [APK paths, sizes, SHA-256](verification-summary.json). Debug builds, no release-signing claim.

```powershell
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
& $adb install -r '<free APK from verification-summary.json>'
& $adb install -r '<app/build/outputs/apk/androidTest/free/debug APK>'
& $adb shell am instrument -w -r -e preserveUserData true -e class net.programmierecke.radiodroid2.station.live.metadata.discovery.RealStationCoverageTest net.programmierecke.radiodroid2.test/net.programmierecke.radiodroid2.tests.CustomTestRunner
& $adb exec-out run-as net.programmierecke.radiodroid2 cat cache/metadata-coverage.json
& $adb shell am instrument -w -r -e preserveUserData true -e class net.programmierecke.radiodroid2.station.live.metadata.discovery.MetadataDiscoveryContractTest net.programmierecke.radiodroid2.test/net.programmierecke.radiodroid2.tests.CustomTestRunner
```

Install Success; [real stream test](device-live-coverage.txt) OK (1 test), 199.453 seconds; [contracts](device-contracts.txt) OK (3 tests), 15.561 seconds on final APK. Nine streams rendered with zero player errors. Four new named stations plus one unbranded Icecast mount reached real Android controller callbacks with corroborated external metadata. Infomaniak external bindings remain unverified; LFM/One FM native tags worked. Sillylaird's divergent unproven proxy candidate and Ibero's neighboring mount were withheld. Actual counts come from [device-coverage.json](device-coverage.json), not the test's minimum-one-audio assertion. Availability can change.

The initial harness failed due to creating a session with the instrumentation package context; fixed to target context. [Failure retained](device-harness-context-error.txt). An intermediate READY-based attempt played audio but published no external metadata; [initial data](device-initial-coverage.json) and [log](device-ready-anchor-attempt.txt) retained. The final implementation uses actual audio progress. Final settings-summary text changed after the successful nine-stream test; Java behavior did not. The rebuilt APK was installed and the three contracts repeated.

```powershell
python radiodroid-modern/validation/metadata-coverage/probe.py
python radiodroid-modern/validation/metadata-coverage/headers.py
python radiodroid-modern/validation/metadata-coverage/icy-sample.py
python radiodroid-modern/validation/metadata-coverage/hls-timing.py
python radiodroid-modern/validation/auto-metadata/snapshot-device.py
& $adb shell sha256sum '<installed path returned by pm path net.programmierecke.radiodroid2>'
```

Research scripts make bounded public requests; `probe.py` takes endpoint arguments (see source); saved probe batches retain attempted URLs and failures. They are research tools, not production discovery. No audio is saved. Recorded public API fixtures are regression-tested at their original capture time rather than presented as current songs. HLS manifests show no standard programme-date-time clock. [Installed binary digest](installed-apk-sha256.txt) matches delivered free APK.

[Before](device-before.json) and [after](device-after.json) data fingerprints compare equal: 188 saved station tuples, 115 full history rows, counts and credential digest unchanged. No destructive/reset runner, preference write or live scrobble. Test session/wrappers released after use.

## Limits

Real Panoscrobbler app, head unit, full PlayerService UI switching and long-duration variable-delay calibration were not verified in this follow-up. Timing corroboration relies on rendered native metadata, not audio fingerprinting. No extrapolated future song publication. New evidence is logs/JSON; prior Phase 1 screenshots remain historical. No push/PR, frozen-baseline edit, new paid service or migration.
