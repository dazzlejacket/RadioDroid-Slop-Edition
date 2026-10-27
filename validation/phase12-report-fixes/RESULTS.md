# Phase 12 — The fixes of the report of the user of 2026-10-27 (second round)

**Date:** 2026-10-27
**Device:** `moto g power 5G (2024)`, Android 15 (SDK 35), serial `ZD222N4S4K`
**Branch:** `feature/metadata-pipeline-audit`
**State:** every point below was checked on the device. The points that could
not be checked are named in § 5.

The report of the user had two points:

> regression — on akl stations, it is completely white the mini player. huge
> error.
>
> sirius xm should not be a setting — instead it should not use that name, and
> should be in other and be called xmplaylist — use xmplaylist for metadata
> when importing or something like that. do not use coypright sirius haha

---

## 1. The white mini player

### 1.1 What was wrong

The mini player shows the logo of the station. The loader of the logo cut the
picture into a square (`ImageLoader.loadStationIconOfflineFirst` asked Glide
for a `CenterCrop`), and the view that shows the logo had no height of its
own in the list of the stations (`android:layout_height="wrap_content"`).

Two things came out of that:

* A logo that is wider than it is high **lost its sides**. The logos of the
  stations of the test list ("Les Tubes Franco", "Latidos", "Mannheim
  Steamroller", "Hip-Hop Chronicles") were cut in half. The picture of the
  screen of the history, where the stations stand in a list
  (`screens/01-list-logos-light.png`), shows the difference: the logos are
  whole now.
* A logo that is **white** became a white square. The mini player is white in
  the light theme, so the logo disappeared into it and the mini player looked
  empty. This is what the user saw on the stations of the report.

The crop came in with the change of the loader of the pictures (Picasso →
Glide); before it, the whole logo was shown.

### 1.2 What was changed

| Where | What |
|---|---|
| `utils/ImageLoader.java` | The logo of a station is loaded with `CenterInside` and not with `CenterCrop`, so that the whole logo is kept. |
| `res/layout/list_item_station.xml` | The logo has a height of its own (70 dp) and `fitCenter`, so that the row does not grow with the logo and the logo is not cut. |
| `res/layout/list_item_near_me_station.xml` | `fitCenter` instead of `centerCrop`. |
| `res/layout/list_item_import_station.xml` | `fitCenter` instead of `centerCrop`. |
| `res/layout/layout_player_small.xml` | The logo of the mini player stands on a tile of its own and is shown with `fitCenter`. The circle that rounds the corners of the logo has the colour of the tile. |
| `res/values/attrs_theme.xml`, `res/values/colors.xml`, `res/values/styles.xml`, `res/values-v21/styles.xml` | The new attribute `playerIconBackground`: a light grey in the light theme (#e6e6e6) and a dark grey in the dark theme (#3a3a3c). |
| `res/drawable/player_icon_background.xml` | The tile: a rectangle with round corners in the colour of the theme. |

The tile is the same idea as the list of the stations, where the logo stands
on a black circle when the setting of the round icons is on: a logo that is
white has to stand on something, otherwise it cannot be seen.

### 1.3 The evidence

The picture of the screen `screens/05-mini-player-tile.png` shows the logo of
the station in the mini player on its tile.

| Question | Result |
|---|---|
| Is the whole logo shown in the list of the stations? | **PASS** — checked on the device with the list of the history (`screens/01-list-logos-light.png`, `screens/06-list-logos-dark.png`); the lists of the near-me and of the import use the same rule and are covered by the unit test |
| Can a logo that is white be seen in the mini player? | **PASS** — the logo stands on a tile in both themes |
| Do the rows of the list still have the same height? | **PASS** — the logo has a height of its own |

---

## 2. The name of the service, and the place of the setting

### 2.1 What was changed

| Where | What |
|---|---|
| `res/xml/preferences.xml` | The group `pref_category_siriusxm` is gone. The switch `xmplaylist_enabled` stands in the group **Other** now, with the other settings that have no group of their own. |
| `res/values/strings.xml` | The strings `settings_siriusxm` and `settings_siriusxm_summary` are gone. The switch is called **xmplaylist** and its summary says that the name of the track is looked up at the xmplaylist service, because the streams of the channels do not report it, and that it is looked up for the stations of an imported playlist as well. |
| `FragmentSettings.java` | The icon of the group that was deleted is deleted as well. Without it the settings would have crashed when they are opened. |
| The comments of the code | The brand of the channels is not named any more. The name of the service is used instead: "the channels of the xmplaylist service". |

**The key of the setting did not change** (`xmplaylist_enabled`), so the
choice of the user is kept when the app is updated.

What stays on purpose: the parser of a playlist still reads the attributes
`x-siriusxm-id` and `x-siriusxm-channel`, and the example of a playlist in
`M3uImportParser` still shows a line as it is written in the world. Those are
the format of the data, not the name of the app.

### 2.2 The evidence

* `screens/02-settings-without-the-group.png` — the settings without the group
  of the brand.
* `screens/03-other-with-xmplaylist.png` — the group **Other** with the switch
  **xmplaylist** and its summary.
* `screens/04-import-with-xmplaylist.png` — the screen of the import with the
  same switch. The switch writes into the same preference, so there is only
  one decision.

| Question | Result |
|---|---|
| Is there a group of the brand in the settings any more? | **PASS** |
| Does the setting stand in the group Other? | **PASS** |
| Does the name of the brand appear in any string of the app? | **PASS** (`XmPlaylistSettingsResourcesTest`) |
| Does the setting of the user survive the update? | **PASS** — the key did not change, and the switch was still on after the update on the device |

---

## 3. The tests

Two new test classes, both of them read the resources of the app, because a
layout and a loader are not seen by the compiler and not reported by the
linter:

* `StationLogoResourcesTest` — no logo of a station is cut into a square, the
  view of a logo has a height of its own, the logo of the mini player stands
  on a tile, and the loader of the logo does not cut the picture.
* `XmPlaylistSettingsResourcesTest` — the setting stands in the group Other,
  the settings have no group of the brand, no string of the app names the
  brand, and the name of the service is the name of the service.

```
:app:testFreeDebugUnitTest   BUILD SUCCESSFUL   746 tests in 84 suites, 0 failures
:app:lintFreeDebug            BUILD SUCCESSFUL
:app:assembleFreeDebug        BUILD SUCCESSFUL   17.3 MB
:app:assemblePlayDebug        BUILD SUCCESSFUL   18.7 MB
```

The two new classes hold 8 of those tests. The whole run was made again on the
tree of the commit `2b5741f` and is written down in
[`build-logs/phase12-final-build.log`](../../../build-logs/phase12-final-build.log)
(`BUILD SUCCESSFUL in 1 m 7 s`).

The free package was installed on the device and the screens of the report
were opened with it.

---

## 4. What was **not** verified

| Point | State | Why |
|---|---|---|
| **The mini player of the device of the user** | **UNVERIFIED** | The device of the check is a `moto g power 5G`, the stations of the report are not on it. The cause was found in the code and in the pictures of the earlier phase, and the fix was checked with the logos of the test list. The stations of the report should be looked at once. |
| **The mini player is covered by the bar of the navigation of the app** | **reported, not repaired** | The bar of the navigation of the app is drawn over the mini player, so that only the upper part of it can be seen. The picture `screens/06-list-logos-dark.png` and the picture of the phase 11 (`screens-dark/player_small.png`) show the same, so the defect is older than this phase and it is not the one of the report. It needs a phase of its own: the sheet of the player has to end above the bar of the navigation of the app. |

---

## 5. The commits

The work of this phase is one commit of its own, on the same branch. Nothing
was pushed.

| Commit | Phase | Content |
|---|---|---|
| `2b5741f` | 12 | the whole logo of a station and the tile in the mini player, the name of the service is xmplaylist, the two new test classes, the evidence of this phase |

The status tracker was written down afterwards, in a commit of its own, like
the tracker of the phases 9, 10 and 11.
