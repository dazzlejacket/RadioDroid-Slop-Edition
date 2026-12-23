# Packaging a GitHub Release — RadioDroid Slop Edition (Android)

This guide builds signed **release** APKs (`free` and `play`) with SHA-256 checksums. **Never publish debug or QA builds as stable releases.**

## 1. Configure release signing (local or GitHub Actions)

Never commit keystores or passwords to Git.

### Option A — GitHub Actions (recommended)
Add these four repository secrets in **Settings → Secrets and variables → Actions**:
- `RELEASE_KEYSTORE_BASE64` — base64-encoded `.jks` / `.keystore` file
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Then push a tag (`git tag v0.86.914-slop && git push slop v0.86.914-slop`) or run **Actions → Build Signed Release APKs & Create GitHub Release**.

### Option B — Local signed build
```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:RELEASE_STORE_FILE = 'C:\path\to\your-release.keystore'
$env:RELEASE_STORE_PASSWORD = '...'
$env:RELEASE_KEY_ALIAS = '...'
$env:RELEASE_KEY_PASSWORD = '...'

.\gradlew.bat :app:testFreeDebugUnitTest :app:lintFreeDebug :app:assembleFreeRelease :app:assemblePlayRelease -PexcludeLocalSecrets=true --no-daemon --console=plain
```

Pass `-PexcludeLocalSecrets=true` so machine-local `local.properties` credentials (such as personal Last.fm keys) are never baked into public APKs.

## 2. Generate SHA-256 checksums

```powershell
$free = Get-ChildItem 'app\build\outputs\apk\free\release\RadioDroid-free-release-*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
$play = Get-ChildItem 'app\build\outputs\apk\play\release\RadioDroid-play-release-*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
@($free, $play) | ForEach-Object {
  "$((Get-FileHash $_.FullName -Algorithm SHA256).Hash.ToLower())  $($_.Name)"
} | Out-File -Encoding ascii 'SHA256SUMS.txt'
Get-Content 'SHA256SUMS.txt'
```

## 3. Companion Desktop App

Desktop releases live in the separate repository: **[dazzlejacket/RadioDroid-Slop-Edition-Desktop](https://github.com/dazzlejacket/RadioDroid-Slop-Edition-Desktop)**.
