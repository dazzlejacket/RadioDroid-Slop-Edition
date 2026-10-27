# Phase 13 — The mini player of RadioDroid

## The report that came in

> The bottom navigation bar of the app is drawn over the mini player, so that
> only the upper part of it can be seen. In addition, the screenshot shows a
> large blank white area immediately above the bottom navigation bar.

Phase 12 had answered this with "the logo of the station is white, so it
cannot be seen on the white background of the mini player". **That answer was
wrong**, and this phase found the real cause.

---

## 1. What the screen really looked like

The device of the workspace (`moto g power 5G`, Android 15, 1080×2400,
density 400) reproduced the report on the first try. The screenshot
`screenshots/00-current-state.png` shows the station list with the bottom
navigation bar in blue at the bottom. Above it there is a white band, and in
that band a sliver of a logo and the top of the words "Classic Vinyl HD".

The geometry was read from the view hierarchy (`uiautomator dump`):

| View | Bounds (px) | Height |
|---|---|---|
| `main_content` | `[0,0][1080,2400]` | 2400 |
| `containerView` (the list) | `[0,377][1080,2200]` | 1823 |
| `bottom_sheet` | `[0,2060][1080,2200]` | 140 (56 dp) |
| `fragment_player_small` | `[0,2060][1080,2200]` | 140 (56 dp) |
| `playerRadioImage` | `[10,2177][100,2200]` | **23 of 90 px** |
| `bottom_navigation` | `[0,2200][1080,2400]` | 200 |

So the mini player and the bottom navigation do **not** overlap: the sheet
ends at 2200 and the navigation begins at 2200. The mini player is in the
right place.

What is wrong is the **content** of the mini player. Its logo should be
90×90 px in the middle of the 140 px row, but only the last 23 px of it were
drawn, at the bottom of the row. The station name was cut through the middle
of the letters. And the 117 px above it were empty.

A pixel analysis of the screenshot (rows 2000–2210) shows the border of the
mini player at y=2177–2179, and the blue bottom navigation from y=2200:

```
2060 .. 2176   white (the list and the empty part of the row)
2177 .. 2179   the border of the mini player, across the whole width
2180 .. 2199   the top of the logo and the top of the name
2200 ..        the bottom navigation
```

The 117 px of white above the row is the visible part of the problem.

---

## 2. The cause

The mini player is the header of the bottom sheet
(`layout_player_bottom_sheet.xml`). It is used in two places:

* as the **collapsed row** at the bottom of the screen, 56 dp tall, and
* as the **header of the full player** at the top of the screen, where the
  status bar covers it.

For the second case the view needs a padding of the height of the status bar.
That padding was computed from the position of the view on the screen:

```java
// FragmentPlayerFull.applySystemBarInsets(view)
final int visibleTop = Math.max(viewTop, 0);
paddingTop = Math.max(0, systemBars.top - visibleTop);
```

The mini player lives **inside the bottom sheet**, and the sheet is moved by
`BottomSheetBehavior`. The position of the view says therefore nothing about
the state of the player. At the moment the insets were dispatched, the sheet
had not been placed yet, the view reported a position of 0, and the padding
became the height of the status bar: 117 px on this device.

The padding was never corrected afterwards, because the view is never laid
out again with different bounds: the sheet moves, but the bounds of the view
**inside** the sheet stay the same, so the `OnLayoutChangeListener` never
fires.

The result: the collapsed row had 117 px of padding inside a 140 px row. The
content was pushed 117 px down, out of the row, and only the last 23 px of it
were drawn. The 117 px of white above it were the padding of the row.

**Phase 12 was looking at the wrong thing.** The logo of the station is drawn
in full — it was only the bottom of it that was visible, and the white of the
logo was the white of the padding, not the background of the row.

---

## 3. The fix

The decision is taken from the **role** of the mini player and not from its
position on the screen. The role is known: `FragmentPlayerSmall.Role.HEADER`
when the sheet is open, `Role.PLAYER` when it is closed.

New class `utils/PlayerSheetInsets.java` (plain Java, no Android):

```java
public static Padding forMiniPlayer(boolean sheetExpanded, int systemBarTop, int systemBarBottom) {
    int top = sheetExpanded ? Math.max(systemBarTop, 0) : 0;
    int bottom = 0;
    return new Padding(top, bottom);
}
```

`FragmentPlayerSmall` uses it and applies the padding again whenever the role
changes, so that the row is padded when the sheet is open and unpadded when
it is closed.

The full player keeps its own handling of the insets; it is a different view
with a different job.

---

## 4. The check on the device

`scripts/phase13-ui-check.py` walks through the screens of the app in the
light theme and in the dark theme and reads the geometry of the mini player
from the view hierarchy on every screen. It fails when

* the row does not end where the bottom navigation begins,
* the logo of the station is not completely inside the row, or
* the row is not on the screen at all.

The result is in `RESULTS.md` and in `screenshots/`.

### 4.1 The geometry before and after

| | Before | After |
|---|---|---|
| `playerRadioImage` | `[10,2177][100,2200]` (23 px of 90 px) | `[10,2085][100,2175]` (90 px of 90 px) |
| The row | 140 px, content pushed down by 117 px | 140 px, content centred |
| The white gap | 117 px | none |

The logo is now centred in the 56 dp row, the row stands directly on the
bottom navigation bar, and the name of the station is written in full.
