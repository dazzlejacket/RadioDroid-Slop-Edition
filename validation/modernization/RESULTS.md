# RadioDroid Modernization — Results

**Execution date:** 2026-10-24
**Workspace:** `radiodroid-modern/` (separate Git repository, forked from `morckx/RadioDroid`)
**Base commit:** `8745ccb` (morckx HEAD)
**Upstream remote:** `segler-alex/RadioDroid` @ `4325633a`
**Input audit:** [`validation/radiodroid-audit/`](../radiodroid-audit/) — FINDINGS, FORK_COMPARISON, FEATURE_MATRIX, ROADMAP

This file records **what was actually executed and observed**. Every "Done"
entry is backed by a command that ran in this environment. Everything that was
*not* verified is listed explicitly under
[Not verified](#not-verified--not-claimed).

---

## 0. Environment

| Component | Version / path |
|-----------|----------------|
| OS | Windows 11 (10.0.26300 x64) |
| JDK | Eclipse Temurin **17.0.20.1+1** — `C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1` |
| Gradle | **9.7.1** (wrapper, `gradle/wrapper/gradle-wrapper.properties`) |
| AGP | **9.4.0** (`com.android.tools.build:gradle:9.4.0`) |
| Android SDK | `C:\Users\grego\.pipecast-tools\android-sdk` — platforms 33/35/36/37.0, build-tools 30.0.3/35.0.0/36.0.0/36.1.0/37.0.0 |
| aapt2 | `build-tools/36.1.0/aapt2.exe` |
| apksigner | `build-tools/36.1.0/apksigner.bat` |
| compileSdk / targetSdk / minSdk | 37 / 37 / 23 |
| Media3 | 1.11.0 |

---

## 1. Phase 0 — Foundation

### 1.1 Separate modern workspace from morckx HEAD

```
$ git clone https://github.com/morckx/RadioDroid.git radiodroid-modern
$ git remote add upstream https://github.com/segler-alex/RadioDroid.git
$ git fetch upstream --tags
```

| Check | Result |
|-------|--------|
| `git remote -v` | `origin → morckx/RadioDroid`, `upstream → segler-alex/RadioDroid` |
| `git merge-base HEAD upstream/master` | `4325633ab3eb9e1f7f3afb19d281cc0e89bf1c9d` — identical to the upstream clone in the parent workspace |
| `git rev-list --left-right --count upstream/master...HEAD` | `0  145` → **0 behind, 145 ahead** — a clean descendant, no history rewritten or dropped |
| Branch renamed | `master` → `main` (`git branch -m master main`) |
| `LICENCE` | GPL-3.0, unchanged from upstream |
| `README.md` attribution | preserved, unchanged |

The parent workspace (`C:\Users\grego\Documents\Codex Projects\RadioDroid`)
remains the pristine `segler-alex/RadioDroid` clone at `4325633a`, untouched.

### 1.2 applicationId / signing / versionCode

```
$ aapt2 dump badging app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.905-morckx-8745ccb.apk
package: name='net.programmierecke.radiodroid2' versionCode='101' versionName='0.86.905-morckx'
          compileSdkVersion='37'
minSdkVersion:'23'
targetSdkVersion:'37'
```

| Item | Upstream `segler-alex` | This workspace | Verdict |
|------|------------------------|----------------|---------|
| `applicationId` | `net.programmierecke.radiodroid2` | `net.programmierecke.radiodroid2` | **preserved** |
| `versionCode` | 96 | **101** | higher → satisfies the in-place-upgrade ordering rule |
| `versionName` | 0.86 | 0.86.905-morckx | — |
| `targetSdk` | 33 | **37** | Play-eligible |
| Debug signing cert | n/a | `CN=Android Debug`, SHA-256 `6b30c5da…de12cd` | **local debug key** |

```
$ apksigner verify --print-certs <apk>
Signer #1 certificate DN: C=US, O=Android, CN=Android Debug
Signer #1 certificate SHA-256 digest: 6b30c5dafd271f57407ab383ec098d3c523e79e9ba4b1b6c80a462bcd3de12cd
```

> **Upgrade compatibility — stated precisely.**
> The `versionCode` is high enough for an in-place upgrade, but Android refuses
> to replace an installed app whose signing certificate differs. The certificate
> above is the machine-local Android debug key (the keystore
> `~/.android/debug.keystore` was created on 2026-10-24 during this run); it is
> **not** the upstream Play upload key. **Therefore the APKs built here cannot
> upgrade an existing Play Store installation.** Producing an upgrade-capable
> release requires the upstream Play upload key (or Play App Signing with the
> same key set), which is not available in this environment.
> No claim of in-place upgrade for existing installs is made anywhere.

### 1.3 Reproducible debug builds

```
$ gradlew --no-daemon :app:assembleFreeDebug :app:assemblePlayDebug
BUILD SUCCESSFUL in 1m 29s
80 actionable tasks: 80 executed
```

Artifacts:

| Variant | Path | Size |
|---------|------|------|
| Free debug | `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.905-morckx-8745ccb.apk` | 16 633 007 B |
| Play debug | `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.905-morckx-8745ccb.apk` | 18 023 050 B |

Full transcript: [`build-logs/phase0-baseline-build.log`](../../build-logs/phase0-baseline-build.log).

### 1.4 Toolchain pinned & documented

* `scripts/setup-local.ps1` — auto-detects the Android SDK and a JDK 17, writes
  the git-ignored `local.properties`.
* `scripts/build-local.ps1` — sets `JAVA_HOME` / `ANDROID_HOME` /
  `ANDROID_SDK_ROOT` and delegates to the Gradle wrapper; accepts extra Gradle
  arguments and an optional `-LogFile`.
* `docs/BUILD.md` — pinned versions, required SDK packages, flavour matrix,
  signing/upgrade semantics, licence statement.

### 1.5 The four Phase 0 fixes

#### (a) Radio Browser mirror allowlist + availability checks on by default

`app/src/main/java/net/programmierecke/radiodroid2/RadioBrowserServerManager.java`

* The morckx allowlist was **verified** and **tightened**. The suffix check is
  now `.api.radio-browser.info` (constant `ALLOWED_MIRROR_SUFFIX`) instead of
  the looser `.radio-browser.info`. Confirmed against live DNS:
  `all.api.radio-browser.info → 91.98.4.78 → de1.api.radio-browser.info`.
  The round-robin name is pinned as `ROUND_ROBIN_SERVER`.
* **Availability probe switched from `GET` to `HEAD`.** The original code
  carried the comment `// Use HEAD request to avoid downloading content` but
  called `.get()`, which downloads the multi-megabyte station index from
  *every* mirror. Enabling the probe by default without this fix would have
  been a serious regression.
* **Availability checks are now on by default.**
  `res/xml/preferences.xml` → `settings_check_radio_browser_server`
  `android:defaultValue` `false` → **`true`**, and the code-side fallback
  `getBoolean("settings_check_radio_browser_server", false)` → `true`.
* **No-zero-server regression guard.** If every allowlisted mirror fails the
  probe (e.g. a transient network outage), the allowlisted hosts are used
  anyway; only if none were discovered at all does the round-robin entry get
  used unconditionally. Previously a failed probe could leave the app with an
  empty server list and therefore no station list at all.

#### (b) Last.fm endpoint HTTP → HTTPS

`app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/lastfm/LfmMetadataSearcher.java`

* `API_GET_TRACK_METADATA`: `http://ws.audioscrobbler.com/2.0/?…` →
  `https://ws.audioscrobbler.com/2.0/?…`.
* Added `static String toHttps(String)` and applied it to every album-art URL
  returned by the API, so a legacy/cached response can no longer produce a
  clear-text artwork URL.
* No behavioural change to the album-art feature itself: the user-supplied
  `last_fm_api_key` preference, the `RateLimiter` and the per-track
  artist/title gate are untouched.

#### (c) `AlarmReceiver` → `android:exported="false"`

`app/src/main/AndroidManifest.xml`

The alarm path was verified before the flag was flipped:
`RadioAlarmManager.java:193` (and `:246` for cancellation) builds the intent
with `new Intent(context, AlarmReceiver.class)` — an **explicit** intent whose
`PendingIntent` is created by the app itself. A `PendingIntent` created by the
app is delivered under the app's own UID, so a non-exported receiver still
receives it. `AlarmReceiver` appears in exactly two places in the source tree
and both are that explicit intent; nothing in the codebase or any other app
sends the vestigial `.AlarmReceiver` action. The receiver is therefore now
`android:exported="false"`, closing an unnecessary external entry point.

#### (d) Duplicate country in the Android Auto description

`app/src/main/java/net/programmierecke/radiodroid2/service/RadioDroidBrowser.java:157`

```
- .setDescription(station.Country + " " + station.Country + " " + station.TagsAll)
+ .setDescription(station.Country + " " + station.TagsAll)
```

### 1.6 AGENTS.md + PROJECT_STATUS.md

* `AGENTS.md` — build/test commands, code conventions, the no-`jcenter` rule,
  the `targetSdk` policy, the Media3-first rule, licence/attribution rules,
  the `applicationId` rule, the "no device-verification claims without a real
  device run" rule.
* `PROJECT_STATUS.md` — phase tracker mirroring ROADMAP §5, with an explicit
  "Known gaps / not verified" section.

### 1.7 Phase 0 test + lint baseline

```
$ gradlew --no-daemon :app:testFreeDebugUnitTest :app:lintFreeDebug
BUILD SUCCESSFUL in 1m 58s
```

| Suite | Tests | Failures | Errors | Skipped |
|-------|-------|----------|--------|---------|
| `IcyDataSourceTest` | 4 | 0 | 0 | 0 |
| `UtilsTest` | 1 | 0 | 0 | 0 |
| **Total** | **5** | **0** | **0** | **0** |

Lint (`lintFreeDebug`): **0 errors**, 841 warnings, 1 hint.
`lint { abortOnError true }` is active, so lint errors fail the build.
Transcript: [`build-logs/phase0-unit-tests-lint.log`](../../build-logs/phase0-unit-tests-lint.log).

---

## 2. Phase 1 — Android modernization

*(filled in below as the phase completes)*

---

## 3. Phase 2 — Metadata + Android Auto

*(filled in below as the phase completes)*

---

## Not verified / not claimed

* **No device or emulator verification.** No instrumented (Espresso) test was
  executed — there is no connected device or emulator in this environment. The
  whole `app/src/androidTest/` suite (18 test/support files, including
  `UIPlaybackTest`, `UINotificationTests` and `UIHistoryFragmentTest`) remains
  **unexecuted**.
* **No CI runner.** The API 24 / 30 / 34 / 37 instrumented matrix required by
  ROADMAP §5 Phase 0 is not wired up in this workspace.
* **No Play-signed release build.** The Play upload key is unavailable, so no
  upgrade-capable release artifact was produced.
* **No upstream push and no pull request.** Forbidden by the task brief.
* **xueshi86 features were not ported.** Deliberately deferred to a later
  phase; `vendor/xueshi86-port/` is reserved for them.
* **The playback engine was not rewritten.** `ExoPlayerWrapper` and the ring
  buffer keep their existing structure.
* **No device-level confirmation of the Phase 1 / Phase 2 UI changes**
  (edge-to-edge, notification permission prompt, MediaSession metadata). Those
  are backed by unit tests and by the build, not by a device run.
