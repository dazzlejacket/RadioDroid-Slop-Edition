# December 2026 — the Radio Archives (Android)

**Date:** 2026-12-22/23
**Device:** Motorola moto g power 5G (2024), Android 15 (API 35), arm64-v8a,
serial `ZD222N4S4K`
**QA package:** `net.programmierecke.radiodroid2.qa` — the user's installed
`net.programmierecke.radiodroid2` was never installed over, started,
stopped or edited.
**Branch:** `feature/phase6-scheduled-recording` — local commits only.

---

## 1. What was built

A new **Archives** section in the drawer, with three working connectors
and a player for historical broadcasts:

| Part | What it is |
|---|---|
| `archives/ArchiveDirectory` | The stations (WFMU, KEXP, KALX, WXYC, WUVT), the Internet Archive collections (radio recordings, airchecks, old time radio, Live Music Archive) and the genres. |
| `archives/ia/*` | The Internet Archive: the search of the collections (`identifier:(…*)` browses, year filter, sort, pages) and the metadata of one item (audio file, length, picture, description, `stream_only` note). |
| `archives/wfmu/*` | WFMU: the show directory of wfmu.org, the per-show MP3 RSS feeds, `listen.m3u` resolution and the playlist pages — **including the per-song start times** that the station logs in its "Approx. start time" column (with its own jump links). |
| `archives/kexp/*` | KEXP: the streaming archive endpoint (the hour's chunk and where the hour begins inside it), the shows/hosts/programs and the plays with exact airdates. The hour is asked for at its middle first, because the chunks begin at :50 and the boundary answer can be the chunk that is ending; a `sg-url` of an explicit JSON `null` is rejected (the JSON reader of Android turns such a null into the text `"null"`). |
| `database/archive/*` | Room version 7: the table `archive_shows` remembers the broadcasts, the favourites and the place of the listener. Hand-written migration 6→7, no destructive fallback, exported schema. |
| `archives/ui/ActivityArchiveShow` | The player: artwork, description, stream-only note, favourite, seek bar, progress, the playlist with the start-time chips (a tap goes to the song), scrobbling through the existing Last.fm/ListenBrainz path and the audio **Recognition Mode** (SrmRenderersFactory + SrmAudioTap + SrmProvider + SrmConfirmation — the same classes as live radio) for broadcasts that document no songs. |
| `FragmentArchives` + the browse fragments | The hub (continue listening, favourites, directory, search, random vintage), the WFMU shows/episodes, the KEXP shows/DJs/programs and the Internet Archive browse with **its own filter field** ("Filter this list by name or date…"). |

Every screen puts its strings in `res/values/strings_archives.xml`
(rule 14). The live playback engine (`ExoPlayerWrapper`,
`PlayerService`, the reconnect budget) was **not** touched: the archive
player follows the pattern of `ActivityRecordingTimeline`, its own
ExoPlayer for finite audio (rule 5).

### The rename

User-facing "Suzuki Recognition"/"SRM" is now **Recognition Mode**
(`strings_srm.xml`, `strings_metadata_config.xml`). The keys
(`settings_srm_enabled`, `station_metadata_config_*`) and the mode values
did not change — no migration, saved settings survive.

## 2. Commands and results

```
:app:testFreeDebugUnitTest   212 suites / 1644 tests / 0 failures
:app:lintFreeDebug           BUILD SUCCESSFUL (abortOnError true)
:app:assembleFreeDebug       BUILD SUCCESSFUL
:app:assemblePlayDebug       BUILD SUCCESSFUL
:app:assembleQaDebug         BUILD SUCCESSFUL (the package of the device)
```

The archive tests are fixture-based against **real answers of the real
services**, captured into `app/src/test/resources/archives/`:

| Fixture | What it proves |
|---|---|
| `ia/kalx-search.json`, `ia/kalx-item.json` | The search of the captures of a station, the item with its audio, its length (`60:39`), its picture and the `stream_only` mark. |
| `wfmu/directory-sample.html` | The directory of the shows of WFMU (name, host, code). |
| `wfmu/my-archives.xml` | The feed of the MP3 archives of one show (title, date, `listen.m3u` link). |
| `wfmu/show-171766.html`, `wfmu/show-171866-timestamps.html` | The playlists — the second one carries the per-song start times (`0:00:00`, `0:06:28`, `0:08:51`, `0:11:21` …) that become the places of the songs. |
| `kexp/streaming-url.json`, `kexp/plays-window.json`, `kexp/programs.json`, `kexp/hosts.json` | The address of an hour with its offset, the songs with their airdates, the programs and the hosts. |

## 3. The walk on the phone

`device_archives_check.py` drove the whole feature on the device; the
final run ended with `DONE` and exit code 0. Every screenshot named below
is next to this file.

| # | What | Result |
|---|---|---|
| 1 | The hub opens from the drawer | **PASS** — continue listening, favourites, the stations (WFMU, KEXP, KALX, WXYC, WUVT), the collections, search, random vintage. `archives-hub.png` |
| 2 | The directory of the shows of WFMU | **PASS** — 581 shows with their hosts. `archives-wfmu-shows.png` |
| 2b | The search of the section | **PASS** — the filter "Scott" leaves `Scott Williams`, `The Long Rally`, `Take Another Hit` (the hosts of the row are searched too). `archives-wfmu-show-filtered.png` |
| 3 | The episodes of one show | **PASS** — `Wake with Clay Pigeon from Dec 22, 2026 … Dec 14, 2026`, each with its date. `archives-wfmu-episodes.png` |
| 4 | Play a real WFMU broadcast | **PASS** — `0:10 / 3:06:16` after six seconds: a real three-hour show from wfmu.org, with its full playlist. `archives-episode-screen.png` |
| 5 | The playlist carries the start times | **PASS** — `0:00, 3:21, 6:49, 12:29, 16:07, 18:44, 22:08, 26:38 …` — parsed from the station's own "Approx. start time" column. |
| 5b | A tap on a song goes to the song | **PASS** — tapped `3:21` (target `201000 ms` in the log), the position reads `3:27` nine seconds later (the elapsed time of the slow UI reading accounts for the rest). `archives-seeked-to-song.png` |
| 6 | Pause, leave | **PASS** — `archives-paused.png`, `archives-hub-after-play.png` |
| 7 | The place is remembered | **PASS** — reopened the broadcast, it resumed at `3:48` (the saved place of the pause). `archives-resumed.png` |
| 8 | The Internet Archive browse (KALX) | **PASS** — year chips (`All years`, `2019`), the oldest-first switch, dated rows, `Load more`. `archive-kalx-browse.png` |
| 8b | A captured hour plays, honestly | **PASS** — `0:09 / 1:01:20`, the note *"Streaming only — this recording may only be streamed from the archive, the app offers no download of it."* and *"The archive names no songs for this broadcast."* `archive-kalx-hour.png` |
| 9 | The search over the historical broadcasts | **PASS** — `aircheck` returns real airchecks (WTWW, Qmusic NL, …) with dates and `Load more`. `archive-search-aircheck.png` |
| 9b | KEXP hour with its playlist | **PASS** — `The Afternoon Show · Supreme La Rock`, tagline, `10:02 / 3:10:21`, the playlist with file positions (`11:45, 16:07, 18:38 …`) — never wall-clock moments. A tap on `16:07` moved the position to `16:10` (measured against the elapsed reading time). `archive-kexp-shows.png`, `archive-kexp-hour.png`, `archive-kexp-seeked.png` |
| 9c1 | Recognition Mode in the settings | **PASS** — the category *Metadata* holds the switch *Recognition Mode*; tapping it turns the preference off and on again (`true → false → true` read back from the preferences). `settings-recognition-mode.png`, `settings-recognition-title.png` |
| 10 | The rename | **PASS** — no user-facing "Suzuki Recognition" remains on any screen the walk opened. |

## 4. The recognition on archive audio

With `settings_srm_enabled=true` the player of an archive broadcast arms
the recognition tap exactly like live radio, and the source that
documents no songs is the one the tap runs for (a WFMU or KEXP playlist
wins over the recognition by design). What the device shows:

* The engine receives correctly shaped audio from the archive playback:
  `DIAG what=archive_srm window=ready samples=529200 rate=44100 rms=…`
  — a twelve-second window at the rate of the file, with the power of
  real audio (`rms` 700–3100 in the runs below, far above the silence
  gate), twelve times in a row.
* The provider is reached and answers honestly:
  `DIAG what=archive_srm result=no_match id=… rms=…` — no provider
  error, no exception, no fabricated match.
* Runs: a KALX freeform capture (deep college-radio selections) and two
  BBC Radio 1 captures (`0:25 / 1:51:50`, then a seek to `17:26 /
  45:31` with `archive-bbc-hour.png`). Every sampled window fell in the
  first minutes of an hour (news, jingles, the introduction of the DJ)
  or in a talk segment — content the catalogue does not match — and no
  confirmation came in about forty windows.

Confirmation needs the endpoint to answer twice for the same song. Two
confirmed recognitions from real audio were produced by the desktop
build of the same pipeline in this phase (`Mierador` — Foutloos and
`Sense of Purpose` — Pretenders, see the desktop RESULTS §8.2), and the
Android pipeline's confirmations on live radio were verified in the
previous phase (december-2026-real-phone §6). No recognition is claimed
for these archive windows — the log says `no_match`, and that is what
the app shows.

## 5. Repairs found on the way

1. **The QA package's preferences were corrupted by an earlier phase's
   check**: `lastfm_minimum_listening_seconds` and
   `listenbrainz_minimum_listening_seconds` were written as `<int>` by a
   `set_pref` call, and the settings screen (an `EditTextPreference`
   reads a string) crashed with `ClassCastException` when it was opened.
   The two entries were rewritten as `<string>` in the **QA package's**
   preferences; the user's package was not touched. No product code
   writes those keys.
2. **A playing screen could not be read by `uiautomator`**: the position
   of the player changes every second and the UI hierarchy dump waits for
   a quiet moment. The show screen now writes the position and the seek
   bar only when the shown value changes (whole seconds) — fewer
   relayouts, a quieter screen for a screen reader — and the driver
   retries the dump patiently. The recording timeline screen, which does
   not autoplay, was not affected.

## 6. Honest limits

1. **Not every broadcast documents its songs.** WFMU and KEXP carry the
   times; the captures of the Internet Archive name no songs, and the app
   says so instead of inventing a playlist. The recognition is the source
   for those, when it confirms.
2. The seek of a VBR file without a table can be off by a moment on some
   files; the measured WFMU and KEXP seeks landed on their songs.
3. KEXP chunks have gaps (one hour of 2026-12-22 has no chunk covering
   it); the connector falls back toward the hour start and refuses
   honestly when the archive holds nothing for the hour.
4. `stream_only` recordings are streamed from the archive's own servers;
   the app offers no download and keeps no copy (rule: respect the
   restrictions of the archive).
5. Android Auto does not carry the Archives tree (the drawer screen is
   phone-only this phase).
6. The scrobbling of a song of a broadcast uses the moment the listener
   heard it (the same rule as the screen of the songs of a recording);
   the broadcast id carries the saved id and the offset, so the same song
   at the same place is never scrobbled twice.

## 7. The state of the phone after the checks

The checks raised the screen timeout of the phone to 30 minutes so that
a long walk would not sleep in the middle; afterwards it was set back to
the 30-second default and stayon was switched off. **The original
user value of the timeout was not recorded before the checks** - the
30-second default was the closest honest restoration. The QA package
(
et.programmierecke.radiodroid2.qa) stays installed, as the previous
phase left it; the user's package 
et.programmierecke.radiodroid2 was
never installed over, started, stopped or edited by this phase.