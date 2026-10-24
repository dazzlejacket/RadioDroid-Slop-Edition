# Building RadioDroid (modern workspace)

This document pins the toolchain that the modernization work is verified
against. Everything below was actually executed on the development machine;
the results are recorded in [`validation/modernization/RESULTS.md`](../validation/modernization/RESULTS.md).

## Pinned toolchain

| Component      | Version                          | Where it is pinned                                   |
|----------------|----------------------------------|------------------------------------------------------|
| JDK            | **17** (Temurin 17.0.20.1+1)     | `app/build.gradle` → `compileOptions` / `kotlin.jvmToolchain` |
| Gradle         | **9.7.1**                        | `gradle/wrapper/gradle-wrapper.properties`            |
| Android Gradle Plugin | **9.4.0**                   | `build.gradle` → `com.android.tools.build:gradle`     |
| Kotlin         | **2.4.0** (AGP built-in Kotlin)  | Bundled with the Gradle distribution used by AGP 9    |
| compileSdk     | **37**                           | `app/build.gradle` → `android { compileSdk 37 }`      |
| minSdk         | **23**                           | `app/build.gradle` → `android { minSdk 23 }`          |
| targetSdk      | **37**                           | `app/build.gradle` → `android { targetSdk 37 }`       |
| Media3         | **1.11.0**                       | `app/build.gradle` → `ext.media3Version`              |

AGP 9 removed `applicationVariants` and `outputFileName`, so the APK file
name is produced through the `androidComponents { onVariants { ... } }` API
(see the bottom of `app/build.gradle`).

## Required SDK packages

```
cmdline-tools;latest
platform-tools
platforms;android-37
build-tools;37.0.0
```

`build-tools;36.1.0` is also sufficient and is what the verification run used.
Platforms 33 / 35 / 36 are optional but handy for testing on older emulators.

## First-time setup

`local.properties` is git-ignored, so it has to be generated once per clone:

```powershell
scripts\setup-local.ps1
```

The script auto-detects the Android SDK and a JDK 17 and writes `local.properties`.
Pass `-SdkDir` / `-JdkDir` to override the detection.

## Building

```powershell
scripts\build-local.ps1 :app:assembleFreeDebug
scripts\build-local.ps1 :app:assemblePlayDebug
scripts\build-local.ps1 :app:testFreeDebugUnitTest
scripts\build-local.ps1 :app:lintFreeDebug
```

`scripts\build-local.ps1` sets `JAVA_HOME`, `ANDROID_HOME` and
`ANDROID_SDK_ROOT` and then delegates to the Gradle wrapper. Use
`-LogFile build-logs\foo.log` to capture a full transcript.

Equivalent raw invocation:

```powershell
$env:JAVA_HOME = 'C:\Users\<user>\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\<user>\.pipecast-tools\android-sdk'
.\gradlew.bat --no-daemon :app:assembleFreeDebug :app:assemblePlayDebug
```

## Product flavors and build types

| Flavor | Notes                                                                 |
|--------|-----------------------------------------------------------------------|
| `free`  | F-Droid / APK build. No Google Play services.                          |
| `play`  | Google Play build. Adds Cast (`play-services-cast`) and SafetyNet.    |

Both flavors share `applicationId` `net.programmierecke.radiodroid2`, so only
one flavor can be installed at a time. The `play` flavor adds the Cast SDK,
the `free` flavor does not.

Debug APKs are signed with the machine-local Android debug keystore
(`~/.android/debug.keystore`). Release builds are **not** signed by the build
script — see [Signing and upgrade compatibility](#signing-and-upgrade-compatibility).

## Signing and upgrade compatibility

* `applicationId` is unchanged from upstream: `net.programmierecke.radiodroid2`.
* `versionCode` is **101**; upstream `segler-alex/RadioDroid` ships **96**.
  The version ordering requirement for an in-place upgrade is therefore met.
* The **signing key is not** the upstream Play upload key. Debug APKs use the
  local `Android Debug` certificate (`CN=Android Debug`, SHA-256
  `6b30c5dafd271f57407ab383ec098d3c523e79e9ba4b1b6c80a462bcd3de12cd`),
  which was generated locally and is unrelated to the Play signing key.

**Consequence:** a locally built APK **cannot** upgrade an existing install
from the Play Store. Android refuses to replace an app whose signing
certificate differs, regardless of `versionCode`. To ship an upgrade for real
users the release build has to be signed with the upstream Play upload key
(or enrolled in Play App Signing with the same key set).

Do not claim that existing installations upgrade in place unless the build was
signed with that key.

## Licencing

GPL-3.0. `LICENCE` and the attribution in `README.md` are preserved from the
upstream project. Any derived work must keep the GPL-3.0 licence and the
original attribution.
