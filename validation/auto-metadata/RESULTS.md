# Automatic metadata discovery — Phase 1 results

Historical Phase 1 record. The [coverage expansion](../../METADATA_COVERAGE_EXPANSION.md) supersedes the initial external-publication limitation where rendered audio corroboration succeeds.

Date: 2026-10-31. Full report: [METADATA_DISCOVERY_IMPLEMENTATION.md](../../METADATA_DISCOVERY_IMPLEMENTATION.md).

## Commands and results

Run from the outer workspace:

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
& .\radiodroid-modern\gradlew.bat -p radiodroid-modern :app:testFreeDebugUnitTest :app:lintFreeDebug :app:assembleFreeDebug :app:assemblePlayDebug :app:assembleFreeDebugAndroidTest --console=plain
```

Result: **BUILD SUCCESSFUL**. [verification.txt](build-logs/verification.txt): 935 tests / 112 suites / zero failures and errors. Lint XML has zero Error/Fatal issues and 900 warnings. APK paths, sizes and SHA-256 values: [verification-summary.json](verification-summary.json). No release-signing claim; these are debug APKs.

```powershell
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
& $adb install -r '<free debug APK path in verification-summary.json>'
& $adb install -r '<free debug AndroidTest APK>'
& $adb shell am instrument -w -r -e preserveUserData true -e class net.programmierecke.radiodroid2.station.live.metadata.discovery.MetadataDiscoveryContractTest net.programmierecke.radiodroid2.test/net.programmierecke.radiodroid2.tests.CustomTestRunner
```

Result: install **Success**; final **OK (3 tests)** on Moto G Power 5G (2024), Android 15. See [device-contracts.txt](build-logs/device-contracts.txt). `preserveUserData=true` is essential; no full connected suite or reset runner was used.

An earlier contract requiring the live demo source to always be fresh failed on a repeat. That log is retained as [device-contracts-required-fresh-attempt.txt](build-logs/device-contracts-required-fresh-attempt.txt). The final test validates bounded completion and the freshness of accepted records, including safe absence, instead of assuming third-party availability. A passing contract alone is not counted as successful detection.

```powershell
python radiodroid-modern/validation/auto-metadata/validate-sources.py
python radiodroid-modern/validation/auto-metadata/snapshot-device.py
python radiodroid-modern/validation/auto-metadata/capture-runtime.py
```

Public endpoint validation: [live-source-validation.json](live-source-validation.json) records JSON/type/source timestamp checks. AzuraCast and the explicitly authorized Melodía endpoint returned fresh records; KEXP timed out. Scripts output fingerprints or bounded public-source summaries, never saved credentials or the full shared-origin response.

## Acceptance evidence

| Check | Result | Evidence / limit |
|---|---|---|
| Exact Prince apostrophe example | PASS | JVM raw-byte test + final Android session-field contract; live Prince broadcast during the UI check was a different song |
| Repeated tags | PASS | Two Prince snapshots 24 seconds apart stayed at 114 identical history rows; publication-gate tests repeat tags/headers 100 times |
| Missing ICY despite advertised interval | PASS (unit) | Background discovery has a 15-second grace, independent of incoming metadata; bounded request/backoff test |
| Ibero shared-host wrong mount | PASS (fixture) | Empty `/live` never takes `/autodj` title; wrong host/port/case/path/duplicate tests |
| KEXP stale feed | PASS (fixture); live unavailable | Old play log rejected; live request timeout, no live-song claim |
| Icecast / AzuraCast | PASS (fixtures); Azura live observed | Exact identities, timestamps, elapsed and response shape tested |
| SHOUTcast | SAFE LIMIT | XML exact-mount parser tested; undated titles intentionally rejected, no automatic detection claimed |
| Infomaniak | PARSER ONLY | Newest-date and empty-identity tests; no verified mapped station shipped |
| Melodía automatic discovery | PASS (device) | Exact registry streams; `METADATA_DISCOVERY result=matched-recent`; source artist/title shown, RECENT warning |
| Melodía HLS playback | PASS (short device sample) | Final `hls=true`; 50,014 ms rendered progress, zero errors/reconnects/underruns in 62,243 ms window |
| Melodía variable delays | SAFE LIMIT | 96-second feed age accepted as RECENT; 617-second age rejected; no measured audio-delay calibration or synchronized-song claim |
| Discovery cache/switching/offline/redirects | PASS (unit) | Successful endpoint refetched after switch; cancellation/generation, IOException, unsafe query and redirect tests |
| XMPlaylist | PASS (JVM); recent device record observed | Existing imported Grateful Dead station received `Feedback (2.11.69 New York, NY)` from xmplaylist; no fresh synchronized-audio claim |
| StellarTuner | JVM regression only | No user key used or altered |
| Android Auto / Pano fields | PASS (Android contract) | Real Android MediaMetadataCompat title/artist/album assertion; no head-unit, Android Auto emulator or Pano app test |
| Original saved stations | PASS | Same 188 identities, stream addresses, favorite/imported flags and combined digest before/after |
| History safety | PASS for new discovery | 113 → 115 from Prince/XM validation; no Melodía history/scrobble event; no original history rows were deleted |

## Screenshots and logs

* [Prince player](screenshots/prince-player.png): early phase candidate, normal in-band song fields.
* [Source options](screenshots/source-options.png): automatic/manual/disabled choices.
* [Final Melodía player](screenshots/melodia-player.png) and [Info warning](screenshots/melodia-info.png).
* [Final runtime](build-logs/device-runtime.txt) and [MediaSession summary](build-logs/media-session.txt).
* [Before data fingerprint](device-before.json), [Prince sample 1](device-prince-sample1.json), [sample 2](device-prince-sample2.json), [final fingerprint](device-after.json).

The pre-HLS-fix Melodía screenshot and failure log are intentionally retained, labelled `before-hls-fix`; they are not successful playback evidence. The found defect was query-format detection, repaired with a plain-Java rule and regression test; the playback engine was not rewritten.

## Outstanding acceptance items

The new discovery layer does not claim audio-verified external metadata. Such records do not enter song history, Last.fm or MediaSession song fields. Actual delay calibration, timestamp-free SHOUTcast publication, verified Infomaniak mappings, broader station coverage, and head-unit/Pano checks remain open. APK delivery and tested automatic recent-source lookup are complete; the full universal/synchronized discovery goal is not declared achieved.

No push, PR, application-ID change, new paid service, credential write, database migration or frozen-baseline edit.
