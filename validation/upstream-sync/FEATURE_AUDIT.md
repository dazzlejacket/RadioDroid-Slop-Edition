# The audit of the features of `xueshi86/RadioDroid`

**Date:** 2026-10-27
**Read:** `vendor/main` = `95000fbc` (2026-10-25), against our fork at `891cfa4`
**Method:** every row was read from the source of the other fork
(`git show vendor/main:<path>`), not from the subject of a commit. The commit
is given as the evidence of the row.

---

## 1. The stack

| | xueshi86 `main` | our fork |
|---|---|---|
| Player | ExoPlayer 2.18.2 | **Media3 1.11.0** |
| Room | 2.2.6 | 2.7.2 |
| OkHttp | 3.12.13 | 5.5.0 |
| Image | Picasso 2.8 | Glide 5.0.9 |
| Material | 1.8.0-beta01 | 1.14.0 |
| WorkManager | 2.7.1 | 2.11.2 |
| Paging | 3.1.1 | none |
| compile / target SDK | 33 | **37** |
| minSdk | 16 | **23** |

**Not one file of the other fork can be copied.** Everything is a rewrite
against `androidx.media3.*`, OkHttp 5 and Glide, and everything that imports
`com.google.android.exoplayer2.*` has to be translated. The only place where a
new dependency would be needed is their list with Paging.

---

## 2. What we already have

WebDAV backup and restore, the backup of the settings, the updater in the app,
the lyrics with a sheet and a provider, the equaliser, the work of the
WorkManager, the scrobbling to Last.fm, the sorting, the sleep timer, the
shortcuts of the home screen, the action at the start, the folders, the
stations nearby, the widget, the cast, the import of Xtream and M3U, the local
database of the stations with the full text search, and the filters of the
search (genre, country, language, codec, bitrate, favourites).

---

## 3. The defects of ours that the other fork has already fixed

These are the rows that were worth the reading. They are bugs in **our** code,
and they were found by comparing the two forks.

### 3.1 The length byte of the metadata of an icy stream — **ADOPTED**

| | |
|---|---|
| What it does | reads the length byte of the metadata block as a number without a sign, so a block of more than 127 blocks is not negative |
| We have it? | **No** — `IcyDataSource` still had `buffer[offset] * 16 + 1` on a signed byte |
| Fits our stack? | yes — pure byte arithmetic in the same class |
| Benefit | **high** — the source read before the start of the buffer and ended the playback with an exception |
| Dependencies | none |
| Difficulty / risk | 2 / 2 |
| Evidence | `502878e1` (2026-08-27), `players/exoplayer/IcyDataSource.java` |

### 3.2 The name of a recording file — **ADOPTED**

| | |
|---|---|
| What it does | limits every part of the path at 255 **bytes**, not at 120 characters |
| We have it? | **No** — `RecordingFileNaming.trimToLimit` cut at 120 characters |
| Fits our stack? | yes — the rule belongs in our `recording/RecordingFileNaming` |
| Benefit | **high** — a recording with a Chinese name was lost |
| Dependencies | none |
| Difficulty / risk | 1 / 1 |
| Evidence | `158a347f` (2026-10-20), `recording/RecordingsManager.java:203` |

### 3.3 The identity of the channel of a station — **ADOPTED**

The other fork has no equivalent; this defect was found by reading our own
code against the design. See `RESULTS.md`, section 4.

---

## 4. The features that are worth taking later

| Feature | What it does | We have it? | Fits our stack? | Benefit | Dependencies | Difficulty / risk | Verdict |
|---|---|---|---|---|---|---|---|
| Fade-in of the gain at the start | the volume is 0 before the player starts and is raised when the stream is ready, so there is no click | no | yes — Media3 `setVolume` and `STATE_READY`; must not touch the ring buffer | **high** | none | 2 / 2 | ADOPT next |
| The url of a `.pls` / `.m3u` stream | the playlist is read and the first entry that can be played is taken | no | yes — plain Java with our OkHttp 5 | **medium** — many stations publish only a playlist | none | 2 / 1 | ADOPT next |
| Delete, export and share of a recording | the list of the recordings can delete with a question, export and share | partly — we can only hand a recording to another app | yes — the `FileProvider` is already there | **medium** — a recording cannot be deleted in the app today | none | 3 / 2 | ADAPT |
| The buffer of every station | light, enhanced or extreme, set for every station | no | adapt — the same Media3 API, but it must be composed with our rewind | **medium** | new keys, no schema | 3 / 2 | ADAPT |
| A note at a station | free text at every station, in the search, exported on its own | no | yes — keep it out of Room, as a json in the settings | **medium** | two new keys | 3 / 2 | ADAPT |
| The presets of the equaliser | voice, music, bass and so on, on top of the bands | no | yes — wraps our equaliser | **medium** | none | 2 / 2 | ADAPT |
| The volume of the alarm rises | the alarm starts quiet and rises over some seconds | no | yes — our alarm | **medium** — a radio alarm at full volume is startling | none | 2 / 2 | ADAPT |
| The language of the app | the user chooses the language of the app | no | yes — the locales of AndroidX | **medium** | new resources | 2 / 2 | ADAPT |
| The kind of the network in the player | a sign for Wi-Fi or mobile data | no | yes — `ConnectivityManager` | **medium** | none | 1 / 1 | ADAPT |
| The decoder of the hardware first | the decoder of the hardware is preferred | no | adapt — ExoPlayer 2 `MediaCodecSelector` → Media3 | **medium** | none | 2 / 2 | ADAPT |
| The station takes its missing data from the database | a favourite without a picture takes it from the local database | no | yes — the columns are there | **medium** | none | 2 / 2 | ADAPT |
| The list of the recordings shows the station | the picture of the station is in the list | no | yes | **medium** | none | 2 / 2 | ADAPT |
| The place of the icon of the station | the first letter of the name on a colour, when there is no picture | no | yes — Glide | **low** | none | 2 / 1 | ADAPT |
| The buffer in the picture of the player | the share of the buffer and the rate of the data | partly — we show the bitrate | yes | **low** | none | 1 / 1 | ADAPT |
| The stop after some minutes | the stream stops by itself after a time | no | yes | **medium** | two new keys | 2 / 2 | ADAPT |
| The choice of the mirror of the radio-browser | the fastest mirror is measured and kept | partly — we probe, but we take a random one | yes | **medium** | none | 2 / 2 | ADAPT |
| The address of the lyrics server | the user names their own server of the lyrics | no | yes — our provider is a plain OkHttp client | **medium** | new keys | 2 / 2 | ADAPT |
| The texts of the accessibility | the texts that a reader of the screen says | partly | yes | **medium** | none | 2 / 1 | ADAPT |
| The sound of the device | the playing stops when the headphones are taken off | no | partly — it needs `BLUETOOTH_CONNECT` and the rules of the background on API 33+ | **medium** | a permission | 4 / 3 | ADAPT |
| The difference of the station database | only the stations that changed are fetched | partly — we do a full refresh every 12 hours | hard — it needs a server we do not control | **medium** | the server | 4 / 3 | FUTURE |
| The sound out of the decoder (API 33+) | the decoding is left to the hardware | no | partly — Media3 has it, but our engine is not set up for it | **low** | it touches the engine | 4 / 4 | FUTURE |
| The equaliser of every station | the equaliser per station | no | partly | **low** | a new place for the settings | 3 / 3 | FUTURE |
| The colours of the theme | six accents with a picture in the dialog | no — we have three themes | yes | **low** | a new key, our `theme_name` stays | 3 / 2 | FUTURE |
| The play of a random favourite | one entry in the menu | no | yes | **low** | none | 1 / 1 | FUTURE |
| The report of the play to the radio-browser | the station sees that it was played | no | yes | **low** — it helps the station, not the user | it must stay a choice | 2 / 2 | FUTURE |
| The root of the ISRG for the old Android | the certificates of Let's Encrypt are trusted on API 23 | no | possible, but a root of a certificate is a serious thing | **low** | a certificate | 3 / 4 | FUTURE |

---

## 5. What we will not take

| What | Why not |
|---|---|
| The screen of the search with many rules | we already filter by genre, country, language, codec, bitrate and favourites |
| The screen of the numbers of the server | it only shows what the server says; there is nothing to do with it |
| The chain of the pictures and the two levels of the cache | Glide already has a cache; a second layer is only more work |
| The six keys for the buttons of the bar | six settings for the look; that is bloat |
| The small clock of the alarm | ours with the clock of the system is enough |
| The provider of the lyrics of NetEase | the right of the texts and the privacy are not clear |
| The hand-over of the lyrics to another app | we have a sheet of the lyrics; that is enough |
| The export of the whole database of the stations | a file of many megabytes for a rare case; WebDAV already covers the favourites and the settings |
| The dialog with a list and a search | a tool without a place where it is needed |
| The slimming of their repository | a work of maintenance for *their* tree; we must not copy their deletions into ours |
| The big change of the look of 2026 (gradients, blur, the animations) | it carries no capability and it would fight our own themes |

---

## 6. The things that were not looked at in the code of our fork

The offload of the sound, the difference of the database and the announcements
with the voice of the device were read in the list of the other fork, but not
in our code. They are written down here so that they are not forgotten.

The build of the other fork was not run. The audit is a reading of the source.
