# The now-playing screen — what the other apps do, and what RadioDroid should do

**Date:** 2026-10-25
**Module:** `radiodroid-modern/`
**State of the code:** the certainty model (`VERIFIED` / `RECENT` / `STALE` /
`UNKNOWN`) was added in this round, together with the label that shows it.

Every link below was fetched and answered on 2026-10-25. The claims are marked
**[verified]** when they were read out of the page or the source, and
**[inferred]** when they are a reading of the evidence.

---

## 1. What the other apps do

### 1.1 AntennaPod

**The class names in the brief are not the ones in the code.** At tag
`3.12.3` there is no `PlayerFragment`, `PlayerControls`,
`PlaybackSpeedControl` or `Cover`. The equivalents are
`ui/screen/playback/audio/AudioPlayerFragment.java`,
`ui/screen/playback/SleepTimerDialog.java`,
`ui/screen/playback/VariableSpeedDialog.java` and
`storage/preferences/PlaybackPreferences.java`
([tree](https://api.github.com/repos/AntennaPod/AntennaPod/git/trees/3.12.3?recursive=1)).

**What it does [verified]:**

* The transport row carries **values next to the icons**: `butRev` + `txtvRev`,
  `butPlaybackSpeed` + `txtvPlaybackSpeed`, `butFF` + `txtvFF`
  ([layout](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/app/src/main/res/layout/audioplayer_fragment.xml)).
* The sleep timer lives in the **overflow** and the entry changes with the
  state: `toolbar.getMenu().findItem(R.id.set_sleeptimer_item).setVisible(!timerActive)`
  ([menu](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/app/src/main/res/menu/mediaplayer.xml)).
* The sleep timer opens as a **bottom sheet** with a type spinner, a time
  field, checkboxes and a **contextual hint** when the timer is longer than
  the rest of the episode, and a Snackbar for a wrong input
  ([SleepTimerDialog](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/app/src/main/java/de/danoeh/antennapod/ui/screen/playback/SleepTimerDialog.java)).
* The metadata of the session is split strictly: the episode is the title, the
  feed is the artist and the album, the feed is also the subtitle
  ([Media3PlaybackService](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/playback/service/src/main/java/de/danoeh/antennapod/playback/service/Media3PlaybackService.java)).
* **There is no notion of an uncertain name** — and that is not a gap but a
  different model: AntennaPod plays episodes that it owns, so the title of the
  episode is the title of the file. RadioDroid plays a stream of a third
  party, so the name of the song can be wrong, late or missing. **That gap is
  RadioDroid's own problem to solve, and this round is the start of it.**

### 1.2 Radio Browser

radio-browser is a **directory, not a player**
([radio-browser.info](https://www.radio-browser.info/)). It has **no field for
the song that plays now**. Its own FAQ sends the question elsewhere: "Extract
more meta information from stream … A good starting point would be
www.stream-meta.info" ([FAQ](https://www.radio-browser.info/faq)).

**What RadioDroid should take from it:** the directory keeps the *address* of
a station and the *name of the song* apart, and names the service that
supplies the second one. RadioDroid does the same, and the label in the
screen should keep naming the service.

### 1.3 iHeartRadio, TuneIn and the industry

* iHeartRadio runs a **separate now-playing database** instead of reading the
  tags of the stream: "Many third-party platforms such as TuneIn don't
  automatically read the information from your stream, but instead maintain
  their own database of now-playing information"
  ([Coleman Insights](https://colemaninsights.com/coleman-insights-blog/the-co-worker-who-can-save-your-new-music-image)).
* A stream of iHeart carries **rich tags** of its own — `text="So Amazing"`,
  `MediaBaseId=`, `amgArtistId=`, `amgArtworkURL=`, `length=`
  ([dump of a stream](https://aimp.ru/forum/index.php?topic=68146.0)).
* With the **raw** stream address the client shows "some unrelated media
  title" and never updates the cover, while the first-party surfaces get
  title, artist and cover continuously — because they are fed by the
  ingestion pipeline of iHeart
  ([discussion](https://github.com/orgs/music-assistant/discussions/4450)).
* The failure mode of the whole approach is **known and measured**: "ICY
  metadata is a hint, not a source of truth … a major station where the ICY
  metadata was consistently 10 minutes ahead of the audio … If you trust the
  tags and timestamp them on arrival, your entire play log is shifted by 10
  minutes" ([SonoVault](https://dev.to/christiaanrc/recognizing-every-song-played-on-internet-radio-3bk4)).
  A recognition service treats the delay as a hard requirement: "identification
  should land within seconds of a song starting so 'now playing' stays
  current" ([AudD](https://audd.io/resources/articles/real-time-music-recognition-for-radio-stations)).
* **No commercial app says where the name came from.** The store texts of
  iHeartRadio and TuneIn say nothing about the source of the name, the
  synchronisation or the delay
  ([iHeartRadio](https://apps.apple.com/us/app/iheart-radio-music-podcasts/id290638154),
  [TuneIn](https://apps.apple.com/us/app/tunein-radio-music-sports/id418987775)).
  iHeartRadio does have a **"NOW PLAYING"** tab in the car
  ([Cadillac support](https://www.cadillac.com/support/vehicle/entertainment/apps/iheart-radio)).

**What RadioDroid should take from it:** the commercial apps *hide* the
provenance, and the listener cannot tell whether the name matches the audio.
RadioDroid is **ahead** of them here and should keep the visible label. But
the wording should name the concrete source and the age, instead of a word
like "recent" that means nothing on its own.

### 1.4 Material 3 and the platform

* The m3.material.io pages are the canonical spec but are written by a
  client, so the **MDC-Android** documents are the source that can be read
  and that matches the views that RadioDroid uses:
  [Chip](https://github.com/material-components/material-components-android/blob/master/docs/components/Chip.md)
  (assist and filter variants, leading and trailing icon, `app:chipIconSize`
  18 dp),
  [BottomSheet](https://github.com/material-components/material-components-android/blob/master/docs/components/BottomSheet.md)
  (standard and modal, sheet and behaviour attributes),
  [lists](https://m3.material.io/components/lists/guidelines) and
  [bottom sheets](https://m3.material.io/components/bottom-sheets/overview).
* The system takes the name of the song out of the media session and shows it
  in the notification, on the lock screen and in the carousel: the keys are
  `METADATA_KEY_ALBUM_ART_URI`, `METADATA_KEY_TITLE`,
  `METADATA_KEY_DISPLAY_TITLE`, `METADATA_KEY_ARTIST` and
  `METADATA_KEY_DURATION`
  ([media controls](https://developer.android.com/media/implement/surfaces/mobile),
  [AOSP](https://source.android.com/docs/core/display/media-control)).
* A themed icon needs a single **`<monochrome>`** layer
  ([adaptive icons](https://developer.android.com/develop/ui/views/launch/icon_design_adaptive)).
* Per-app languages need `android:localeConfig`
  ([app languages](https://developer.android.com/guide/topics/resources/app-languages)).
* Predictive back is switched on with `android:enableOnBackInvokedCallback`
  ([predictive back](https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture)).

> **Note:** a page about "media resizable controls" of Android 14 does not
> exist under the address that is usually quoted (it answers 404). The only
> rule that could be verified is the compact mode of the system: in compact
> mode only the first three of the five action slots are shown
> ([media controls](https://developer.android.com/media/implement/surfaces/mobile)).

### 1.5 Accessibility

* **WCAG 2.2 SC 4.1.3 Status Messages (AA)** is the rule that governs the
  name of the song: a status message is "information to the user on the
  success or results of an action, on the waiting state of an application, on
  the progress of a process, or on the existence of errors" and is "not
  delivered via a change of context"
  ([SC 4.1.3](https://www.w3.org/WAI/WCAG22/Understanding/status-messages.html),
  [normative text](https://www.w3.org/TR/WCAG22/#status-messages)).
  The name of the song changes while the audio plays and the focus does not
  move — that is exactly a status message.
* **SC 4.1.2 Name, Role, Value (A)**: "For all user interface components …
  the name and role can be programmatically determined"
  ([SC 4.1.2](https://www.w3.org/WAI/WCAG22/Understanding/name-role-value.html)).
  The provenance has to be part of the name of the node, and it must not be
  carried by the colour alone (SC 1.4.1).
* **SC 3.3.1 Error Identification (A)** applies to the path where a name
  could not be found: "the item that is in error is identified and the error
  is described to the user in text"
  ([SC 3.3.1](https://www.w3.org/WAI/WCAG22/Understanding/error-identification.html)).
* On Android, every element that can be pressed needs a label that says what
  it does, and there are *accessibility actions* for the other commands
  ([principles](https://developer.android.com/guide/topics/ui/accessibility/principles),
  [`contentDescription`](https://developer.android.com/reference/android/view/View#contentDescription)).

**What this means for the label of the source:** it should be a **status
message that belongs to the name of the song**, and it should be read as
one sentence: *"Morning Dew – Grateful Dead. Song info from xmplaylist, may be
a few minutes old."* — not as a free-floating text that a screen reader has
to find on its own.

---

## 2. The twelve proposals, in the order that they should be done

The files are the ones of the `radiodroid-modern` module, checked against the
code of 2026-10-25.

| # | The change | Why | Size | Files |
|---|---|---|---|---|
| 1 | Put the source of the name **next to the name of the song** in the player, instead of on the "Info" tab, where the user has to go to see it. | The provenance is only useful while the song is shown. The label is on the "Info" tab today (`page_player_station_info.xml`, `textViewMetadataSource`), and the name of the song is in `layout_player_full.xml` (`textViewCurrentPlaying`). | small | `layout_player_full.xml`, `layout_player_small.xml`, `FragmentPlayerFull.java`, `FragmentPlayerSmall.java`, `strings.xml` |
| 2 | Give the name of the song **one composed label for the screen reader** ("Title – Artist. Song info from xmplaylist, may be a few minutes old") and mark it as a live region. | SC 4.1.3 and SC 4.1.2 (see 1.5). The name changes without a change of the focus — that is a status message. | small | `FragmentPlayerFull.java`, `FragmentPlayerSmall.java`, `strings.xml` |
| 3 | Show **how old** the name is ("updated 3 min ago") next to the source, not only whether it is fresh. | The 10-minute offset of the tags of a station is a documented failure mode ([SonoVault](https://dev.to/christiaanrc/recognizing-every-song-played-on-internet-radio-3bk4)); the service writes the time of the song into every entry, so the app can count the minutes. | small | `strings.xml`, `FragmentPlayerFull.java` |
| 4 | Write the source and the age into the **media session**, so the lock screen, the notification, the car and the screen of the system show it too. | The system takes the name of the song out of the media session ([media controls](https://developer.android.com/media/implement/surfaces/mobile)). Today the session carries the title, the artist and the album only. | small | `service/PlayerService.java`, `service/MediaMetadataFactory.java`, `strings.xml` |
| 5 | Split the **one line** "Title - Artist" into a name and a second line, and keep the name of the station in the other place. | The system reads `METADATA_KEY_TITLE` and `METADATA_KEY_ARTIST` apart (same source). AntennaPod maps the episode to the title and the feed to the artist and the album ([Media3PlaybackService](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/playback/service/src/main/java/de/danoeh/antennapod/playback/service/Media3PlaybackService.java)). | small–medium | `FragmentPlayerFull.java`, `layout_player_full.xml` |
| 6 | Show the same line of the source in the **page of the station** and in the **dialog of the history of the songs**, so that it is still there when the player is closed. | The same line is worth keeping in the places where the user looks for the history of the songs. | small | `page_player_station_info.xml`, `history/TrackHistoryInfoDialog.java`, `strings.xml` |
| 7 | Give the buttons of the transport a **value next to the icon** ("REC 2:14", "−15"), like AntennaPod does. | AntennaPod puts `txtvRev`, `txtvPlaybackSpeed` and `txtvFF` next to the buttons ([layout](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/app/src/main/res/layout/audioplayer_fragment.xml)). The buttons of RadioDroid (`layoutPlaybackControls`) show only icons. | medium | `layout_player_full.xml`, `FragmentPlayerFull.java` |
| 8 | Show the timer as a **chip** (assist variant, with a leading icon) instead of a plain line of text. | The anatomy of the chip ([MDC Chip](https://github.com/material-components/material-components-android/blob/master/docs/components/Chip.md)) fits a short label with an icon. | small | `layout_player_full.xml`, `strings.xml` |
| 9 | Move the **sleep timer** into a bottom sheet, with a hint when the timer is longer than the rest of the song, and an entry in the overflow that changes with the state. | AntennaPod's sleep timer sheet and its two menu entries ([SleepTimerDialog](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/app/src/main/java/de/danoeh/antennapod/ui/screen/playback/SleepTimerDialog.java), [menu](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/app/src/main/res/menu/mediaplayer.xml)). | medium | new `FragmentSleepTimer.java`, new layout, `strings.xml` |
| 10 | Give the app a **monochrome layer** in the icon, so the icon follows the colour of the user's system, and an `android:localeConfig`, so that the new texts can be translated per app. | ([adaptive icons](https://developer.android.com/develop/ui/views/launch/icon_design_adaptive), [app languages](https://developer.android.com/guide/topics/resources/app-languages)) | small | `res/mipmap-anydpi-v26/ic_launcher.xml`, `AndroidManifest.xml`, `res/xml/` |
| 11 | Let the user choose **how the source is shown**: always, only when it is not from the stream, or never. | The label is noise for a station whose name comes from the stream itself. The settings of RadioDroid are the AndroidX preference framework (`FragmentSettings.java`, `res/xml/preferences.xml`). | small | `FragmentSettings.java`, `res/xml/preferences.xml`, `strings.xml` |
| 12 | Move the session to **androidx.media3 `MediaSession` / `MediaLibraryService`**, so that the metadata and the notification follow the current guidance and the resumption of the media works. | The session of AntennaPod made exactly this move ([Media3PlaybackService](https://raw.githubusercontent.com/AntennaPod/AntennaPod/3.12.3/playback/service/src/main/java/de/danoeh/antennapod/playback/service/Media3PlaybackService.java)); the guidance is in the [media3 session](https://developer.android.com/media/media3/session/player) and in [connect to a media app](https://developer.android.com/media/media3/session/connect-to-media-app). | medium–large | `service/PlayerService.java`, `app/build.gradle`, the notification |

**The order.** 1–6 are small, change only the views, and use the certainty
model that now exists. 7–9 borrow proven ways from AntennaPod without
changing the structure. 10–12 are modernisation and should come last.

---

## 3. What was already done in this round

| What | Where |
|---|---|
| The name of the source says how fresh the name is: "Song info · xmplaylist", "Song info · xmplaylist (recent)", "Last known song · xmplaylist" | `res/values/strings.xml`, `FragmentPlayerFull.java` |
| The freshness is a part of the data of the name, not a text that is put together in the screen | `station/live/metadata/TrackFreshness.java`, `NormalizedTrackMetadata`, `StreamLiveInfo` |
| The log says which source, which rule, which text, and how fresh the name is | `service/PlayerService.java` (`logMetadataDecision`) |

**What is still open** from the list above: the label still sits on the "Info"
tab (proposal 1), it has no age yet (3), the media session does not carry the
source (4), and the name of the song has no composed label for the screen
reader (2).

---

## 4. A correction of the research

The research that this document is based on was done in the repository of the
outer project, whose `app` module is the **upstream** RadioDroid. The
certainty model does **not** exist there; it lives in the module
`radiodroid-modern`, and it was added there in this round. The file names in
the list above are therefore the ones of `radiodroid-modern` and were checked
against the code on 2026-10-25, not taken over from the research.
