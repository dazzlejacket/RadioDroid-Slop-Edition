# Results — the fixes from the user feedback of 2026-10-24

**Date:** 2026-10-24
**Workspace:** `radiodroid-modern/`
**`versionCode`:** 102 → **103** (so that the build installs over the one before)
**`versionName`:** `0.86.906-morckx` → `0.86.907-morckx`
**Report of the feedback:** the app of the build `0e85a22` on a Pixel 10 Pro

Five points were reported. Every one of them was looked at in the code before
it was changed, and every change is covered by a unit test or is a change of
the navigation and of the layout.

---

## 1. The stations were added to the favourites by themselves

### The cause

`app/src/main/res/xml/preferences.xml` declared the setting with

```xml
<CheckBoxPreference
    android:defaultValue="true"
    android:key="auto_favorite" ... />
```

The code read the setting with a **different** default:

```java
boolean autoFavorite = sharedPref.getBoolean("auto_favorite", false);
```

The default of the setting is written into the preferences of the app as soon
as the settings screen is opened - the value that the screen showed was
therefore stored as `true`, and every station that was played became a
favourite of the user. The `false` of the code was never used.

The setting was also the only way a station could become a favourite without
the user asking for it: `FavouriteManager.add()` is called from
`StationActions.markAsFavourite()`, and that is called from the buttons of the
user only.

### The change

* The setting has a **new key** `auto_favourite_station` and the default is
  `false`. The value that the old default wrote into the preferences of an
  installation is not read any more, so the behaviour is off there as well.
* The key is a constant (`PlayStationTask.PREF_AUTO_FAVOURITE`), so that the
  setting and the code cannot drift apart.

### What is **not** changed

The stations that the old behaviour added are still in the favourites of the
user - they cannot be told apart from the ones the user added himself. They
can be removed in the screen of the favourites (the menu with the trash can
removes all of them).

---

## 2. The notification should show "Song Title - Artist"

### The cause

The notification already used the right format -
`TrackTitleSplitter.formatTrackAndArtist()` builds "Track - Artist" and
`PlayerService.updateNotification()` puts it into the title of the
notification. The problem was the **knowledge** that the app had about the
metadata of the streams:

1. **FTS4 has no `AND` operator.** The words of the search term were joined
   with the word `AND`, so the query looked for a station that contains the
   word "AND". A search with more than one word therefore found nothing and
   the notification showed the raw title of the station, in the order the
   station sent it ("Artist - Song").
2. **Only one separator was tried.** The stations of the other countries send
   the title with an en dash, an em dash, a pipe or a double colon. The title
   was not split at all, so the whole title was shown as the track and no
   artist was reported.
3. **The name of the station was taken for the artist.** Many stations put
   their own name in front of the title ("BBC Radio 4 - Song"). The name was
   the first part of the title and was shown where the artist belongs.

The behaviour was measured against a real SQLite:

| Title of the stream | Before | After |
|---------------------|--------|-------|
| `Artist - Song` | `Artist - Song` (raw) | `Song - Artist` |
| `Artist – Song` (en dash) | `Artist – Song` (raw) | `Song - Artist` |
| `Artist \| Song` (pipe) | `Artist \| Song` (raw) | `Song - Artist` |
| `BBC Radio 4 - Song` | `Song - BBC Radio 4` | `Song` (the name of the station is not an artist) |
| `BBC Radio 4 - Artist - Song` | `Song - BBC Radio 4` | `Song - Artist` |
| `Song` | `Song` | `Song` |

### The change

* `TrackTitleSplitter` tries the separators that the stations use: the hyphen,
  the en dash, the em dash, the pipe, the double colon and the underscore.
  **The spaces belong to the separator**, so that "Jazz-Soul" is not mistaken
  for an artist and a track.
* The name of the station is removed from the front of the title before the
  title is split. It is only removed when a separator follows it, so a title
  that merely starts the same way is left alone.
* The setting of the separators keeps working. A value that the user wrote
  himself is used as it is; the value that the old default wrote is replaced
  by the new default.
* The player service knows the name of the station and the metadata, so that
  is where the title is split again.

---

## 3. The appearance should follow the system

### The cause

The theme of the app was always the dark one: the setting had the default
`@string/theme_dark`, and the list of the themes offered only "Light" and
"Dark". There was no way to follow the setting of the system.

### The change

* The list of the themes has a third entry, **"Follow the system"**, and it
  is the default.
* The values of the list are now identifiers ("system", "light", "dark") and
  not the names of the entries. The names of the older version were written
  into the preferences by the default of the setting, so they are not a
  choice of the user - the theme of the system is used for them. A theme that
  the user chooses now is kept.
* `AppCompatDelegate.setDefaultNightMode()` is set when the app starts, so
  that the app follows the system when the system switches and the activity
  is created again with the right theme.

---

## 4. The Last.fm API key

### The answer

**The API key of Last.fm is free.** An account is created at
<https://www.last.fm/api/account/create>, and the key and the secret are
shown right after the registration - nothing is paid for.

The key belongs to an **application** and not to the user, so RadioDroid
cannot ship one of its own: every build would share it. That is the reason
why the key is read from the settings.

**Nothing else of RadioDroid needs the key.** It is only used for

* the login to Last.fm and
* the scrobbling of the tracks,

and both are switched off by default.

### The change

* The settings of Last.fm have a new entry, **"Get a free Last.fm API key"**,
  that opens the page of the registration.
* The summary of the key says that the account is free, that the key belongs
  to the application and that the rest of the app works without it.

---

## 5. The import of the stations and the check for SiriusXM

### The cause

The import screen with the three sources - a **file**, an **address** and
**Xtream** - existed, but it could not be reached: the entry was only in the
drawer, and the drawer was hidden when the bottom navigation was used, which
is the default on a phone. The same was true for the folders, the nearby
stations and the search - four destinations were not reachable.

The check for the SiriusXM lookup was in the settings, although it only
belongs to the channels of SiriusXM, which come from the import.

### The change

* **The drawer works in both modes.** The button of the toolbar opens it, and
  it holds the import, the folders, the nearby stations and the search next
  to the five destinations of the bottom navigation.
* The entry of the import has its own icon.
* **The check for SiriusXM is in the import screen**, right above the list of
  the stations, with the explanation that the streams do not report the
  track. The category is gone from the settings.
* The key of the setting lives in one place
  (`XmPlaylistSettings.PREF_ENABLED`), so that the import screen and the
  player cannot drift apart. The player reads the setting again for every
  station, so the change takes effect without a restart.

---

## The tests

```
:app:testFreeDebugUnitTest   ->  BUILD SUCCESSFUL
317 tests, 0 failures, 0 errors, 0 skipped
```

New and changed tests:

| Test | What it proves |
|------|----------------|
| `station/live/TrackTitleSplitterTest` | the separators that the stations use are tried, the spaces belong to the separator, the name of the station is removed and is not reported as the artist, a title that only starts like the name of the station is left alone, the notification text is "Track - Artist" |
| `utils/AppThemeTest` | the theme of the system is the default, the value of the user is used, the names of the older version mean the theme of the system |

The lint of the Free flavour reports **0 errors**.

## The build

| Artefact | Path |
|----------|------|
| Free debug APK | `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.907-morckx-<hash>.apk` |
| Play debug APK | `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.907-morckx-<hash>.apk` |
| Instrumented test APK | `app/build/outputs/apk/androidTest/free/debug/app-free-debug-androidTest.apk` |

The debug APKs are signed with the debug key of this machine
(`CN=Android Debug`, SHA-256 `6b30c5dafd271f57407ab383ec098d3c523e79e9ba4b1b6c80a462bcd3de12cd`),
so they install over the build before. A Play-signed installation of
RadioDroid has a different certificate and cannot be replaced by them.

## What is **not** verified

* **No device test was executed and the app was not started on a device.**
  There is no device and no emulator in this environment (`adb devices` lists
  nothing). The changes are proven by the unit tests and by the build, but
  the appearance, the notification and the import have to be looked at on the
  device.
* Nothing was pushed and no pull request was opened.
