# December 2026 implementation evidence

Product revision verified here is `08041054`. The release deliverables for this phase are debug APKs.

## Build and regression commands

From the fork with the workspace's JDK 17 and Android SDK:

```powershell
.\gradlew.bat :app:testFreeDebugUnitTest :app:assembleFreeDebug :app:assemblePlayDebug :app:lintFreeDebug --continue --offline --console=plain
```

The first offline multi-flavor attempt could not find cached Google Play and test artifacts. An online retry used the existing Gradle repositories and populated the cache before the final offline run. The JVM suite includes migration-chain fixtures, directory mirror and saved-station cases, custom parsers, metadata source ordinals, SRM confirmation, and playback retry regression tests.

```powershell
cargo build --manifest-path vendor/srm-songrecfp/Cargo.toml --release --target aarch64-linux-android --locked --offline
```

The locked native build with Android NDK 27.3.13750724 and the vendor README's linker settings completed. The rebuilt ARM64 shared library had the same SHA-256 as the packaged asset, `604c8853b38a5fd7b6631dfe585d2bee9c3f44f5b4591fcaa7453c9c348c520e`. [Native build log](srm-native.txt)

## Data preservation

All 84 existing preference keys remain. The only added top-level preference keys are `settings_dynamic_colors` and `settings_srm_enabled`. Per-station preferences are namespaced, with no Room migration, package-ID change, microphone permission or recording capture rewrite. The repository-level comparison is in [preservation.txt](preservation.txt).

## Build results

| Check | Result |
|---|---|
| JVM regression suite | 1,535 tests across 186 suites, with 0 failures, 0 errors and 3 skips |
| Free and Play debug variants | Both APKs assembled at product revision 08041054 |
| Free lint | Gradle completed. The lint report lists 0 errors, 937 warnings and 1 hint. The tool printed exceptions for two pre-existing pt-BR translation quick-fix suggestions. |

[Final Gradle log](shipping-gradle.txt) · [Test totals, lint totals and APK checksums](verification.txt)

- [Free APK](../../app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-08041054.apk)
- [Play APK](../../app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.912-morckx-08041054.apk)

## Isolated Android UI check

The disposable Android 14 x86_64 AVD used serial `emulator-5580` and the
workspace's test preferences marker. The fixture contained a saved station
with a legacy deletion flag. An earlier emulator build exposed an Expressive
dialog inflation failure. The corrected build used the existing compatible
dialog builder and the smoke check continued on the rebuilt Free APK.

```powershell
adb -s emulator-5580 shell getprop ro.kernel.qemu
adb -s emulator-5580 install -r app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-08041054.apk
adb -s emulator-5580 shell am start -n net.programmierecke.radiodroid2/.ActivityMain
adb -s emulator-5580 shell uiautomator dump /sdcard/radiodroid-walk.xml
```

The fixture was visible without a deletion label. The repair dialog saved
the replacement for that UUID. The custom metadata preview reported a public
endpoint that could not be reached, and the fixture could be switched to
Recognition Only with the global opt-in still off. The SHA-256 of the
favorite preferences fixture was
`2bcdfd11b5b76ad518222b35a17aa8b50cbcf42b4093d1be8905a7062be3daa2`
before the upgrade and after the edits. The dark Appearance screen displayed
the wallpaper-color option.

[Smoke steps](ui-smoke.py) · [Upgrade and repair log](ui-smoke-resume.txt) ·
[Metadata and Appearance log](ui-smoke-dialogs.txt) ·
[Home](home-light.png) · [Expanded favorite](favorite-expanded.png) ·
[Repair](station-repair.png) · [Custom metadata](metadata-light.png) ·
[Preview error](metadata-preview-error.png) · [Dark Settings](settings-dark.png) · [Dark Appearance](appearance-dark.png)

No real-phone, ARM64 runtime, Android Auto hardware, continuous recording, or
battery verification was performed. The emulator test used synthetic app data.
The native rebuild proves artifact reproducibility, and the JVM tests exercise
the two-window decision. Live recognition accuracy and audio-path behavior on
hardware remain open.

The dark Scheduled recordings screen also opened with the expected empty-state
text and Add a recording action. No recording was started by the smoke check.
[Recording screen](scheduled-recordings-dark.png) · [UI log](ui-smoke-recordings.txt)
