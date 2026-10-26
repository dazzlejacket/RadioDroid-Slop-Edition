# Results — the Android Auto experience (modern workspace)

**Date:** 2026-10-25
**Workspace:** `radiodroid-modern/` (separate Git repository, see
[`PROJECT_STATUS.md`](../../PROJECT_STATUS.md))
**Package:** `net.programmierecke.radiodroid2` — unchanged
**`versionCode`:** 104 → **105**
**`versionName`:** `0.86.908-morckx` → `0.86.909-morckx`
**Scope:** the browse tree that the car shows, the playback that the car
starts, the search of the car and the voice search of the car.

---

## 1. What was wrong

The Android Auto part of the app was the part that had been touched the
least. The tree worked, but it was slow, it could crash the car and it could
silently do nothing.

### 1.1 Every station of every list had the same identifier

`RadioDroidBrowser.buildStationItems()` built the item of every station with
one prefix, no matter which list the station came from:

```java
// RadioDroidBrowser.java, before this phase
MediaItem item = BrowserItemFactory.stationItem(
        MEDIA_ID_MUSICS_HISTORY + LEAF_SEPARATOR + station.StationUuid, ...);
```

A favourite and a station of the genre "Rock" therefore had the same shape
of identifier. Nothing in the tree could tell them apart.

### 1.2 The stations of the older lists were thrown away

`sendStations()` began with `stationIdToStation.clear()`. The map that
`getStationById()` read only ever held the stations of the list that was
built **last**.

The car keeps the list that it shows on the screen. The user opens
*Favorites*, goes back, opens *Genres* and then taps the favourite that is
still on the screen of the car — the map holds the stations of the genre, the
favourite is not in it, `getStationById()` returns `null`, and **nothing
happens**. There is no error, no message, nothing plays.

### 1.3 The car waited up to two seconds for the icons

```java
// RadioDroidBrowser.java, before this phase
countDownLatch.await(IMAGE_LOAD_TIMEOUT_MS, TimeUnit.MILLISECONDS);  // 2000 ms
```

Every list waited for the icons of its stations before the result was sent.
Opening a folder in the car showed a spinner for up to two seconds — even
when the icons were already in the cache of the phone.

### 1.4 Fifty bitmaps were sent through the binder

`BrowserItemFactory.toBrowserItem()` put the bitmap of every station into the
extras of the item:

```java
extras.putParcelable(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork);
```

A list of fifty stations with icons of 128×128 is more than the megabyte
that a binder transaction can hold. The car therefore failed on the long
lists (a genre with fifty stations, the top list) with a
`TransactionTooLargeException`.

### 1.5 The favourites were read on the thread of the car

`onLoadChildren()` called `radioDroidApp.getFavouriteManager().getList()`
directly. The whole list of the user was read on the thread that the car
talks to.

### 1.6 The pages of a genre could not be reached

The identifier of a genre carried a page number, but no node led to the next
page. The user could never see more than the first fifty stations of a
genre.

### 1.7 The genre list was a download of megabytes

`json/tags` returns every genre of the radio browser. The car showed nothing
until the whole download was there.

### 1.8 The search only knew the radio browser

`onSearch()` asked the radio browser only. A station of the user that the
radio browser does not know (an import) was never in the result.

### 1.9 The voice search only knew the stations of the user

`onPlayFromSearch()` looked at the favourites, the history and the fallback
stations — and it always took the closest name, even a name that had nothing
in common with what was said. A station that the user never saved could not
be played by name at all.

The station could also be `null`:

```java
DataRadioStation station = ...getBestNameMatch(query);
if (station == null)
   station = ...getBestNameMatch(query);
if (station == null)
    station = ...getBestNameMatch(query);
GetRealLinkAndPlayTask playTask = new GetRealLinkAndPlayTask(context, station, playerService);
playTask.execute();          // <-- station can be null here
```

`GetRealLinkAndPlayTask.doInBackground()` calls `station.isImported()` — a
`NullPointerException` on the thread of the car.

### 1.10 The roots of the tree had the wrong icons

Favorites, History and Genres all had the star icon, and History and
Recently played had the same name.

### 1.11 The player service could not be started

`RadioDroidBrowserService.onCreate()` called `startService()` without a
guard. When the app is in the background, Android refuses to start a service
(`IllegalStateException`), so the tree of the car was never built.

---

## 2. What was done

### 2.1 One identifier per kind of node

`service/AutoBrowseIds.java` holds the scheme of the identifiers. Every kind
of node has its own prefix, a page of a list is a node of its own, and the
free text that the user chooses (the name of a genre, the id of a folder) is
encoded, so a separator inside of it can never be mistaken for one.

The identifiers that the older versions of the app used are still understood,
so a list that the car built before the update still plays.

### 2.2 The stations of every list stay known

`service/AutoStationRegistry.java` keeps the stations of every list that the
car has seen (least recently used out after 512 stations).
`service/AutoStationResolver.java` looks for a station in the registry, then
in the local database and at last in the radio browser — so a tap in the car
works even when the browser service was restarted in between.

The rule that decides whether a name is a station is in
`station/StationNameMatcher.java`, which the phone and the car use together.

### 2.3 The result is sent as soon as it is there

Every list is built on a background thread and the result is sent as soon as
the list is there. The items carry the **address** of the icon and not the
icon itself: the car loads the address by itself, the list appears at once
and the transaction stays small.

### 2.4 A long list can be walked through

A list that is full ends with a node that leads to the next page. The user
sees more than the first fifty stations of a genre.

### 2.5 The genre list comes in two steps

The genres of the stations of the user are known without a network request,
so they are shown right away. The genres of the radio browser are added
afterwards, and the car is told that the list changed
(`notifyChildrenChanged`).

### 2.6 The search knows the stations of the user as well

The stations of the user come first (the full text index of the local
database and the favourites), the radio browser fills the rest. A station
that is in both lists is only shown once.

### 2.7 The voice search finds the station that was meant

The order is now:

1. the station of the user whose name is the name that was spoken,
2. the radio browser — so that a station that was never saved can be played
   by name as well, and so that "BBC Radio 1" does not play the favourite
   "BBC Radio 2",
3. the station of the user whose name is close to what was spoken,
4. the station of the user whose name is the closest — the behaviour of the
   older versions, as the last resort when there is no network.

No station is `null` any more.

### 2.8 The roots of the tree

Every root has its own icon and its own name, and the subtitle of a station
is cut at 60 characters — the car shows one line.

### 2.9 The player service

The `IllegalStateException` of `startService()` is caught; the binding
creates the player in any case, so the car can browse and play.

---

## 3. The evidence

| # | What | Where | How it was checked |
|---|------|-------|--------------------|
| 1 | Every kind of node has its own identifier | `service/AutoBrowseIds.java` | `AutoBrowseIdsTest` — 13 tests |
| 2 | The stations of every list stay known | `service/AutoStationRegistry.java` | `AutoStationRegistryTest` — 7 tests |
| 3 | The name of a station is found by one rule | `station/StationNameMatcher.java` | `StationNameMatcherTest` — 9 tests |
| 4 | The voice search residues are removed | `service/MediaSessionCallback.java` | `MediaSessionCallbackTest` — 2 tests |
| 5 | The whole test suite | `app/src/test/` | **562 tests in 65 classes, 0 failures** (`free` flavour) |
| 6 | Lint | `:app:lintFreeDebug` | see § 5 |
| 7 | Both APKs | `:app:assembleFreeDebug`, `:app:assemblePlayDebug` | see § 5 |

The build log is in [`build-logs/android-auto-build.log`](../../build-logs/android-auto-build.log).

---

## 4. What was deliberately left alone

* **The media session was not migrated to Media3.** The blocker of phase 2.5
  is unchanged — the data model is Media3, the session class is still the
  one of the support library. This phase works with the session that is
  there.
* **The old identifiers were not removed.** The car can hold a list that an
  older version of the app built, so the identifiers of the older versions
  are still understood.
* **The settings of the user were not touched.** No key of
  `res/xml/preferences.xml` was renamed, removed or re-keyed.
* **The database was not changed.** No migration was needed, the version
  stays 3.

---

## 5. What is **not** verified

* **No device and no emulator was available in this environment.** Nothing
  was installed on a car head unit or on a phone. The behaviour of the car
  itself — the speed of the tree, the icons, the voice search in a real car —
  is **not** verified on a device.
* The size of a binder transaction was not measured on a device. The
  conclusion that the bitmaps were too big follows from the size of the
  icons (50 × 128 × 128 × 4 bytes = 3.2 MB raw, far above the limit of a
  transaction) and from the removal of the bitmaps from the items.
* The download of the radio browser was not measured. The times in the
  description of the defects come from the size of the answers, not from a
  measurement.

What **is** checked: the scheme of the identifiers, the rule of the names,
the behaviour of the registry and the whole test suite of the project.
