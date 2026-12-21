# Packaging a GitHub Release — RadioDroid Slop Edition

This guide packages the built APK with a SHA-256 checksum and ready-to-paste release notes for GitHub Releases.

## 1. Build & verify

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

.\gradlew.bat :app:testFreeDebugUnitTest :app:lintFreeDebug :app:assembleFreeDebug
```

The APK is output to:
`app\build\outputs\apk\free\debug\RadioDroid-free-debug-*.apk`

*(Optional: to bake Last.fm app credentials into the APK without committing secrets to Git, add `lastfm.api.key=...` and `lastfm.api.secret=...` to git-ignored `local.properties` before building. For a signed release APK, configure your own keystore in `app/build.gradle` — never commit keystore files or passwords — and run `:app:assembleFreeRelease`.)*

## 2. Generate SHA-256 checksum

```powershell
$apk = Get-ChildItem 'app\build\outputs\apk\free\debug\RadioDroid-free-debug-*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
$hash = (Get-FileHash $apk.FullName -Algorithm SHA256).Hash.ToLower()
"$hash  $($apk.Name)" | Out-File -Encoding ascii "$($apk.DirectoryName)\SHA256SUMS.txt"
Get-Content "$($apk.DirectoryName)\SHA256SUMS.txt"
```

## 3. Publish to GitHub Releases

Either upload the APK + `SHA256SUMS.txt` on GitHub's **Releases → Draft a new release** page, or use the GitHub CLI (`gh`):

```powershell
gh release create v0.86.913-slop `
  "$($apk.FullName)" `
  "$($apk.DirectoryName)\SHA256SUMS.txt" `
  --title "RadioDroid — Slop Edition (v0.86.913)" `
  --notes-file RELEASE_NOTES_SLOP.md
```

## 4. Suggested Release Notes (`RELEASE_NOTES_SLOP.md`)

> **RadioDroid — Slop Edition** is an AI-assisted personal fork of [RadioDroid](https://github.com/segler-alex/RadioDroid) (based on [morckx/RadioDroid](https://github.com/morckx/RadioDroid)) where I added the features I wanted. Free, open-source (GPL-3.0), runs 100% on-device.
>
> ### Highlights
> - **Favorites first** in both the bottom navigation bar and drawer.
> - **Notification & MediaSession metadata for Pano Scrobbler** — fresh discovered tracks now publish separate Title, Artist, Album, and artwork so Pano Scrobbler and lock screens show the song instead of just the station name.
> - **On-device metadata providers (119 bundled stations)** — Spinitron (38 stations including KALX), NPR Cadence (7), NPR Composer (2), Live365, Radio.co, KEXP, KCRW, CHIRP, BBC, SomaFM, Icecast/SHOUTcast/AzuraCast, with automatic stream/homepage matching, stale-data rejection, and preserved manual custom URLs.
> - **Built-in Last.fm & ListenBrainz scrobbling**, universal M3U/Xtream import, Favorites folders with Undo, recording + pre-recording + scheduled recording, portable backup, dark mode, and Media3 stream reconnect reliability.
>
> ### Thanks
> Built with gratitude on [segler-alex/RadioDroid](https://github.com/segler-alex/RadioDroid) (GPL-3.0), [morckx/RadioDroid](https://github.com/morckx/RadioDroid), [xueshi86/RadioDroid](https://github.com/xueshi86/RadioDroid), [jbwharris/scrobblerad.io](https://github.com/jbwharris/scrobblerad.io) (MIT), [Radio Browser](https://www.radio-browser.info/), OpenRadio+, xmplaylist, and StellarTunerLog.
>
> **Upgrade note:** Debug builds are signed with a local debug key and cannot upgrade an existing Play Store or F-Droid install in place (uninstall first, or use Portable Backup to migrate your favorites/settings).
