#!/usr/bin/env python3
"""The check of the buffer of the time shift after a change of the station.

The buffer of the time shift belongs to one station, and so does every
recording. The reader of the stream of the old station lives in a thread of
its own and it was still there when the station changed: the bytes of the old
station went into the buffer of the new one, and the clip that was saved held
two stations. The file was called after the first one and carried the second
one.

This check plays a station that carries a transport stream, then a station
that carries mpeg audio - **without restarting the app**, because a restart
throws the buffer away - and then saves the whole buffer as a clip. The clip
must carry one station only: it must begin with a frame of mpeg audio and it
must hold whole frames from the first byte to the last one.

    python mixing-check.py <folder>

The folder holds the report, the pictures and the clip.
"""

import importlib.util
import os
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(HERE)))
sys.path.insert(0, os.path.join(ROOT, "scripts"))

spec = importlib.util.spec_from_file_location(
    "phase4check", os.path.join(ROOT, "scripts", "phase4-check.py"))
check = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check)

PKG = "net.programmierecke.radiodroid2"

# The station that carries a transport stream and the station that carries
# mpeg audio. The order matters: the station that plays now must be the one
# that carries the mpeg audio, so that a clip with the bytes of the transport
# stream in front of it is a clip of two stations.
FIRST_STATION = "Xtream Radio 1"
SECOND_STATION = "Phase 4 Icy"


def play_without_restart(name):
    """Plays the station without restarting the app.

    A restart throws the buffer of the time shift away, and the check would
    measure nothing. The station is looked for in the history of the app
    first, because the search of the app needs the drawer and the keyboard of
    the phone, and the keyboard lies over the buttons of the player.
    """
    for attempt in range(3):
        if check.find_station_in_history(name):
            return True
        check.log("    the station %s was not found in the history, the search is used" % name)
        if check.search_station(name):
            return True
        check.log("    the station %s was not found, the check tries again" % name)
        time.sleep(5.0)
    return False


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else "."
    os.makedirs(folder, exist_ok=True)

    check.log("=== the buffer of the time shift after a change of the station ===")

    check.adb("shell", "settings", "put", "global", "stay_on_while_plugged_in", "1")
    check.adb("shell", "settings", "put", "system", "screen_off_timeout", "1800000")
    check.adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    check.adb("shell", "settings", "put", "system", "user_rotation", "0")

    # The app is started once. A restart would throw the buffer of the time
    # shift away, and the check would measure nothing.
    check.adb("shell", "am", "force-stop", PKG)
    time.sleep(1.0)
    check.adb("shell", "am", "start", "-n", PKG + "/.ActivityMain")
    time.sleep(8.0)
    check.adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    time.sleep(2.0)

    check.log("    the station with the transport stream is played: " + FIRST_STATION)
    if not play_without_restart(FIRST_STATION):
        check.check("the first station plays", False, "the station was not found")
        return 1
    check.check("the first station plays", True)
    check.log("    the stream plays for 40 seconds")
    time.sleep(40.0)

    check.log("    the station with the mpeg audio is played: " + SECOND_STATION)
    check.log("    the app is not restarted, so the reader of the old station is still there")
    if not play_without_restart(SECOND_STATION):
        check.check("the second station plays", False, "the station was not found")
        return 1
    check.check("the second station plays", True)
    check.log("    the stream plays for 40 seconds")
    time.sleep(40.0)

    if not check.open_full_player():
        check.check("the full player opens", False)
        return 1
    if not check.tap_text("Recordings", pause=3.0):
        check.check("the tab of the recordings is there", False)
        return 1
    time.sleep(2.0)

    buffered = check.text_of("textViewTimeshiftBuffered")
    check.log("    the buffer says: " + str(buffered))
    check.check("the buffer of the time shift holds the stream",
                bool(buffered and buffered.strip()))
    check.shot(folder, "01_recordings_page")

    before_names = set(check.recordings_on_device())

    if not check.tap_id("buttonSaveClip", 2.0):
        check.check("the action to save a part of the stream is there", False)
        return 1
    check.check("the action to save a part of the stream is there", True)
    check.shot(folder, "02_save_menu")

    choices = [item["text"] for item in check.dump()
               if item["text"].startswith("Save everything in the buffer")]
    check.log("    the menu offers: " + ", ".join(choices))
    check.check("the menu offers the whole buffer", len(choices) > 0)
    if not choices:
        return 1

    if not check.tap_text(choices[0], pause=2.0):
        check.check("the buffer can be saved", False)
        return 1

    time.sleep(10.0)
    check.shot(folder, "03_clip_saved")

    names = check.recordings_on_device()
    check.log("    the device holds %d recordings now" % len(names))
    fresh = [name for name in names if name not in before_names]
    check.log("    the new files are: " + ", ".join(fresh))
    check.check("the part of the stream was saved", len(fresh) > 0)

    if fresh:
        name = fresh[-1]
        path = check.pull(name, folder)
        check.check("the part of the stream could be pulled off the device", path is not None)
        if path:
            info = check.inspect_mp3(path)
            check.show_inspection(name, info)
            check.check("the clip carries one station only - it begins with a frame of audio",
                        info["starts_with_frame"])
            check.check("the clip carries one station only - it holds whole frames",
                        info["broken_at"] >= info["bytes"] - 4,
                        "the audio breaks at %d of %d bytes" % (info["broken_at"], info["bytes"]))
            check.check("the clip holds more than thirty seconds",
                        info["millis"] > 30000, "%d ms" % info["millis"])

    report = os.path.join(folder, "mixing-report.txt")
    with open(report, "w", encoding="utf-8") as handle:
        handle.write("\n".join(check.REPORT) + "\n")
    print("    report: " + report)

    return 1 if check.FAILURES else 0


if __name__ == "__main__":
    sys.exit(main())
