"""Drives the Archives screens of RadioDroid on the real phone.

Protocol: the QA package `net.programmierecke.radiodroid2.qa` only — the
user's `net.programmierecke.radiodroid2` package is never installed over,
started, stopped or read. The hub, the WFMU archive with its start times,
the Internet Archive browse, a real playback with an exact seek and a
resume, the search, the KEXP hour, the renamed Recognition Mode and a
KALX capture with the audio recognition are exercised; every screenshot is
written next to this script.
"""
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent.parent / "december-2026-real-phone"))
import device_lib as d  # noqa: E402

# The UI hierarchy of a *playing* screen is read slowly: the position of
# the player changes every second and uiautomator waits for a quiet moment
# before it dumps. The driver of the workspace retries five times within
# seconds; a broadcast screen can need longer, so the dump is wrapped with
# patient retries here, where the quirk is known.
_original_nodes = d.nodes


def _patient_nodes():
    last = None
    for _ in range(8):
        try:
            return _original_nodes()
        except RuntimeError as failure:
            last = failure
            time.sleep(2.5)
    raise last


d.nodes = _patient_nodes

OUT = Path(__file__).parent


def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def texts(limit=40):
    return [n.get("text") for n in d.nodes() if n.get("text")][:limit]


def nodes_with_id(suffix):
    return [n for n in d.nodes() if n.get("resource-id", "").endswith(suffix)]


def shot(name):
    d.shot(str(OUT / name))
    print("shot:", name)


def seconds(text):
    text = str(text).split(" / ")[0].strip()
    parts = [int(p) for p in text.split(":")]
    while len(parts) < 3:
        parts.insert(0, 0)
    return parts[0] * 3600 + parts[1] * 60 + parts[2]


def position():
    rows = nodes_with_id("textViewArchivePosition")
    return rows[0].get("text") if rows else "?"


def wake():
    """Wakes the phone and leaves the lock screen, if it is up."""
    d.shell("input", "keyevent", "KEYCODE_WAKEUP")
    time.sleep(0.4)
    # Only the focused window decides: the words "keyguard" appear in a
    # full dumpsys window even when the phone is unlocked, and a swipe on
    # an unlocked screen opens the launcher's app drawer.
    out = d.shell("dumpsys", "window").decode(errors="replace")
    focus = ""
    for line in out.splitlines():
        if "mCurrentFocus" in line:
            focus = line
            break
    if "keyguard" in focus.lower():
        # The phone of the workspace has no PIN; a swipe leaves the lock.
        d.shell("input", "swipe", "540", "1900", "540", "700", "200")
        time.sleep(0.8)


def drawer():
    """Opens the navigation drawer and waits until its items are visible."""
    for attempt in range(3):
        wake()
        button = None
        for node in d.nodes():
            desc = (node.get("content-desc") or "").casefold()
            if "navigation drawer" in desc or desc == "open navigation":
                button = node
                break
        if button is not None:
            d.tap(*center(button), 1.2)
        else:
            d.tap(70, 197, 1.2)
        try:
            d.wait_text("Settings", timeout=6, contains=True)
            # The drawer item of the archives is found by its id: the
            # toolbar of the hub is titled "Archives" as well, and a tap on
            # the title does nothing.
            if nodes_with_id("nav_item_archives"):
                return
        except Exception:
            pass
        d.back()
        time.sleep(0.8)
    raise RuntimeError("the navigation drawer did not open")


def open_archives():
    drawer()
    items = nodes_with_id("nav_item_archives")
    if not items:
        raise RuntimeError("no archives item in the drawer")
    d.tap(*center(items[0]), 1.5)
    d.wait_text("Browse the stations", timeout=15, contains=True)


def open_settings():
    """Opens the settings through the bottom navigation (always visible)."""
    wake()
    items = nodes_with_id("nav_item_settings")
    if not items:
        drawer()
        items = nodes_with_id("nav_item_settings")
    # The bottom navigation sits lowest on the screen; the drawer item is
    # higher up when the drawer happens to be open.
    item = max(items, key=lambda n: center(n)[1])
    d.tap(*center(item), 1.5)
    # The settings must be the screen that stands now; the categories of
    # the first page are the proof.
    d.wait_text("Metadata", timeout=15, contains=True)


print("== 1. start and open the Archives from the drawer")
# The screen must stay on while the script drives the phone; the walk takes
# longer than the default timeout of the display.
d.shell("input", "keyevent", "KEYCODE_WAKEUP")
d.shell("settings", "put", "system", "screen_off_timeout", "1800000")
d.shell("svc", "power", "stayon", "true")
d.restart()
d.wait_text("Stations")
d.tap_text("Stations", delay=1.0)
open_archives()
shot("archives-hub")
print("hub:", texts())

print("== 2. WFMU: the directory of the shows, with its own search")
entries = [n for n in nodes_with_id("textViewEntryTitle") if n.get("text") == "WFMU"]
if not entries:
    raise SystemExit("no WFMU entry on the hub")
d.tap(*center(entries[0]), 1.0)
d.wait_text("The shows of WFMU", timeout=25, contains=True)
print("wfmu shows:", texts())
shot("archives-wfmu-shows")

print("== 2b. the search of the section filters the shows by name")
field = nodes_with_id("editShowsFilter")
if field:
    d.tap(*center(field[0]), 1.0)
    d.shell("input", "text", "Scott")
    time.sleep(1.0)
    shown = [n.get("text") for n in nodes_with_id("textViewEntryTitle")]
    print("filter 'Scott' shows:", shown)
    shot("archives-wfmu-show-filtered")
    # clear the filter again
    d.shell("input", "keyevent", "67")
    for _ in range(8):
        d.shell("input", "keyevent", "67")
    time.sleep(0.8)

print("== 3. open the first show with archives")
rows = nodes_with_id("cardArchiveEntry")
if not rows:
    raise SystemExit("no show rows")
d.tap(*center(rows[0]), 2.5)
d.wait_text("The archives of Wake", timeout=15, contains=True)
print("episodes:", texts())
shot("archives-wfmu-episodes")

print("== 4. play the first episode")
eps = nodes_with_id("cardArchiveEpisode")
if not eps:
    raise SystemExit("no episode rows to play")
d.tap(*center(eps[0]), 5.0)
try:
    d.wait_text("The playlist of the broadcast", timeout=25, contains=True)
except Exception as e:
    print("wait for the show screen:", e)
print("show screen:", texts())
shot("archives-episode-screen")

print("== 5. wait for playback and read the position")
time.sleep(6)
print("after 6s:", position())
shot("archives-playing-1")

print("== 5b. the playlist is clickable: tap a song with a start time")
chips = nodes_with_id("textViewTrackOffset")
print("songs with a start time:", [n.get("text") for n in chips][:8])
if len(chips) >= 2:
    want = chips[1].get("text")
    t0 = time.time()
    d.shell("logcat", "-c")
    d.tap(*center(chips[1]), 3.0)
    t1 = time.time()
    got = position()
    t2 = time.time()
    elapsed = t2 - t0
    # The UI hierarchy of a playing screen is read slowly; the seek is
    # judged against the wall clock between the tap and the reading.
    landed = seconds(got) - elapsed
    # The reading of a playing screen takes seconds; the seek is judged
    # with that slack, and the log of the target is printed next to it.
    seek_ok = abs(seconds(want) - landed) <= 10
    print("SEEK: song %s -> position %s (read %.1fs after the tap, landed ~%ds)"
          % (want, got, elapsed, landed))
    print("seek landed on the song:", seek_ok)
    shot("archives-seeked-to-song")
    out = d.shell("logcat", "-d", "-v", "brief").decode(errors="replace")
    for line in out.splitlines():
        if "archive_seek" in line:
            print("LOG:", line.strip()[:150])
else:
    print("this broadcast carries no song times; nothing to seek to")

print("== 6. pause, leave, come back: the place must be remembered")
pause = d.find("Pause", contains=True)
if pause is not None:
    d.tap(*center(pause), 1.0)
shot("archives-paused")
d.back()
time.sleep(1.5)
open_archives()
shot("archives-hub-after-play")
print("hub after play:", texts())

print("== 7. open the broadcast again: it must resume")
saved = nodes_with_id("cardArchiveSaved")
if saved:
    d.tap(*center(saved[0]), 5.0)
    try:
        d.wait_text("The playlist of the broadcast", timeout=25, contains=True)
    except Exception as e:
        print("wait for the resumed screen:", e)
    time.sleep(3)
    resumed_at = position()
    print("resumed at:", resumed_at)
    shot("archives-resumed")
    d.back()
    time.sleep(1.0)
else:
    print("no saved row visible; skipped resume")

print("== 8. the Internet Archive browse (KALX)")
open_archives()
kalx = [n for n in nodes_with_id("textViewEntryTitle") if n.get("text") == "KALX 90.7"]
if kalx:
    d.tap(*center(kalx[0]), 1.0)
    try:
        d.wait_text("All years", timeout=30, contains=True)
    except Exception as e:
        print("wait for the KALX browse:", e)
    print("kalx browse:", texts())
    shot("archive-kalx-browse")
    rows = nodes_with_id("cardArchiveEpisode")
    if rows:
        d.tap(*center(rows[0]), 8.0)
        try:
            d.wait_text("The playlist of the broadcast", timeout=25, contains=True)
        except Exception as e:
            print("wait for the KALX hour:", e)
        print("kalx hour:", texts())
        shot("archive-kalx-hour")
        d.back()
        time.sleep(1.0)

print("== 9. the search over the historical broadcasts")
open_archives()
field = d.find("Search historical broadcasts", contains=True)
if field is not None:
    d.tap(*center(field), 1.0)
    d.shell("input", "text", "aircheck")
    time.sleep(0.5)
    d.tap_text("Search the Internet Archive", delay=6.0)
    print("search results:", texts())
    shot("archive-search-aircheck")
    d.back()
    time.sleep(1.0)

print("== 9b. KEXP: a show of the streaming archive with its playlist")
open_archives()
kexp = [n for n in nodes_with_id("textViewEntryTitle")
        if n.get("text", "").startswith("KEXP")]
if kexp:
    d.tap(*center(kexp[0]), 1.0)
    try:
        d.wait_text("Shows", timeout=25, contains=True)
    except Exception as e:
        print("wait for the KEXP list:", e)
    print("kexp list:", texts())
    shot("archive-kexp-shows")
    rows = nodes_with_id("cardArchiveEpisode")
    # The first row of the newest day can sit in a gap between the chunks
    # of the archive; the hour of The Afternoon Show lies fully inside one
    # chunk and is the one the seek is judged on.
    pick = None
    titleNodes = [n for n in d.nodes()
                  if n.get("resource-id", "").endswith("textViewEpisodeTitle")
                  and n.get("text") == "The Afternoon Show"]
    if titleNodes:
        tx, ty = center(titleNodes[0])
        for row in rows:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", row.get("bounds")))
            if x1 <= tx <= x2 and y1 <= ty <= y2:
                pick = row
                break
    if pick is None:
        pick = rows[0]
    d.tap(*center(pick), 8.0)
    try:
        d.wait_text("The playlist of the broadcast", timeout=25, contains=True)
    except Exception as e:
        print("wait for the KEXP hour:", e)
    print("kexp hour:", texts())
    shot("archive-kexp-hour")
    chips = nodes_with_id("textViewTrackOffset")
    print("kexp songs with a time:", [c.get("text") for c in chips][:8])
    if len(chips) >= 2:
        want = chips[1].get("text")
        t0 = time.time()
        d.tap(*center(chips[1]), 3.0)
        got = position()
        elapsed = time.time() - t0
        landed = seconds(got) - elapsed
        print("KEXP SEEK: song %s -> position %s (landed ~%ds)"
              % (want, got, landed))
        shot("archive-kexp-seeked")
    d.back()
    time.sleep(1.0)

print("== 9c1. turn Recognition Mode on, so the app can name the songs")
open_settings()
print("settings:", texts(60))
# The switch of the recognition stands in the category Metadata, below the
# Last.fm and ListenBrainz rows; the list is scrolled until it is seen.
cat = d.find("Metadata", contains=True)
if cat is not None:
    d.tap(*center(cat), 1.5)
switch = None
for attempt in range(6):
    switch = d.find("Recognition Mode", contains=True)
    if switch is not None:
        break
    d.shell("input", "swipe", "540", "1700", "540", "700", "300")
    time.sleep(1.0)
if switch is not None:
    checked = switch.get("checked", "")
    if checked != "true":
        d.tap(*center(switch), 1.5)
        time.sleep(1.0)
    state = [n.get("checked") for n in d.nodes()
             if "Recognition Mode" in (n.get("text") or "")]
    print("recognition switch now:", state[:2])
    shot("settings-recognition-mode")
else:
    print("Recognition Mode switch not found in the settings")
    shot("settings-without-recognition")
d.back()
time.sleep(0.8)
d.back()
time.sleep(0.8)

print("== 9c. KALX: a captured hour of the Internet Archive")
open_archives()
kalx = [n for n in nodes_with_id("textViewEntryTitle") if n.get("text") == "KALX 90.7"]
if kalx:
    d.tap(*center(kalx[0]), 1.0)
    try:
        d.wait_text("All years", timeout=30, contains=True)
    except Exception as e:
        print("wait for the KALX browse:", e)
    rows = nodes_with_id("cardArchiveEpisode")
    if rows:
        d.tap(*center(rows[0]), 10.0)
        try:
            d.wait_text("The playlist of the broadcast", timeout=25, contains=True)
        except Exception as e:
            print("wait for the KALX hour:", e)
        # The captured hour documents no songs: the recognition of the app
        # is the source of the song that plays. Wait for one.
        recognized = None
        for _ in range(12):
            time.sleep(8)
            found = d.find("Recognized", contains=True)
            if found is not None:
                recognized = found.get("text")
                break
            logs = [l for l in d.app_log_lines("ArchiveShow") if "archive_srm" in l]
            print("... waiting, srm log:", logs[-1:] if logs else "none yet")
        print("RECOGNIZED:", recognized)
        shot("archive-kalx-recognized")
        d.back()
        time.sleep(1.0)

print("== 10. the rename: Recognition Mode in the settings")
open_settings()
time.sleep(1.5)
print("settings:", texts(60))
shot("settings-recognition-title")

print("== cleanup: the screen goes back to its own timeout")
d.shell("settings", "put", "system", "screen_off_timeout", "60000")
d.shell("svc", "power", "stayon", "false")

print("DONE")
