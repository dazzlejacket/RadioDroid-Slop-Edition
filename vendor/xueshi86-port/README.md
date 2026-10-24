# Ported code from xueshi86/RadioDroid

This directory documents the code that was ported from
[xueshi86/RadioDroid](https://github.com/xueshi86/RadioDroid) into the
modern RadioDroid workspace.

RadioDroid is licensed under the **GNU General Public License, version 3 or
later**. The upstream attribution in `README.md` and the `LICENCE` file stay
untouched. Every ported file carries a header that names the original author
and the original project.

## What was ported

| Package | Donor package | What changed in the port |
|---------|---------------|---------------------------|
| `webdav/` | `webdav/` | Rewritten onto the modern foundation: OkHttp 5, Java 17, no `AsyncTask`. The remote file name is now an allow-list of the known backup types instead of a list of literals in the URL builder. The download limit and the directory creation were kept. |
| `lyrics/` | `lyrics/` | Only the provider interface, the result model, the matcher and the LRCLIB provider were ported. The NetEase provider was **not** ported: it depends on an unofficial Chinese service whose terms of use are unclear. `LyricsProvider` is the extension point for other sources. |
| `backup/` | `backup/` | Ported almost unchanged. The excluded key list was adapted to the keys that this workspace actually uses. |
| `ui/EqualizerActivity` | `ui/EqualizerActivity` | The activity was written from scratch against `android.media.audiofx.Equalizer`. The device capability check is explicit: the activity refuses to open when the device has no usable equalizer, and the band count and the level range are read from the device. |
| `updater/` | `updater/` | Ported as the check plus the download with a SHA-256 verification. The **Play** flavour never offers it - `BuildConfig.ALLOWS_SELF_UPDATE` is `false` there, because a Play build must be updated through the Play Store. |
| `service/WebDavBackupWorker` | `webdav/WebDavBackupWorker` | Rewritten on the modern WorkManager API and moved to the `service` package, next to the other background work. |

## What was deliberately not ported

* The old ExoPlayer, OkHttp, Picasso and Gradle code of the donor repository.
  The morckx / Media3 foundation of this workspace is kept.
* The `android.enableJetifier=true` and `jcenter()` build settings.
* The Chinese UI strings. The ported code uses the string resources of this
  workspace, so it can be translated with the rest of the app.
* The `ui/DatabaseUpdateProgressDialog` and `database/RadioStationRepository`
  of the donor repository. The station database of this workspace is built on
  the Room model that already exists here, and it is developed in the Room
  stage - not as a blind copy of a 96 kB repository class.
