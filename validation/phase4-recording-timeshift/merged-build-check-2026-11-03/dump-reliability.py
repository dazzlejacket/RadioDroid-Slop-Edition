#!/usr/bin/env python3
"""How often does the reading of the screen fail on this phone?

The check of the phase reads the screen of the phone with
`uiautomator dump`. The reading failed four times in the run of the merged
build of the 3rd of November, and every one of the four failures was a
reading that came back empty. This script measures the reading on its own:
it takes the same dump many times in a row, while a recording runs, and it
writes down how many of the readings came back with the screen and how many
came back empty.

    python dump-reliability.py <folder> [count]

The folder is where the measurements are written. The count is how many
readings are taken (the default is 20).
"""

import io
import json
import os
import re
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(HERE)))
sys.path.insert(0, os.path.join(ROOT, "scripts"))

from ui import dump  # noqa: E402

ADB = r"C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe"
PKG = "net.programmierecke.radiodroid2"


def adb(*args, **kwargs):
    return subprocess.run([ADB] + list(args), capture_output=True, **kwargs)


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else "."
    count = int(sys.argv[2]) if len(sys.argv) > 2 else 20
    os.makedirs(folder, exist_ok=True)

    rows = []
    for i in range(count):
        started = time.time()
        raw = adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        stderr = raw.stderr.decode(errors="replace").strip()
        items = dump()
        elapsed = time.time() - started
        ids = [item["id"] for item in items]
        rows.append({
            "n": i + 1,
            "seconds": round(elapsed, 2),
            "items": len(items),
            "has_button_record": any(x.endswith("buttonRecord") for x in ids),
            "has_recording_time": any(x.endswith("textViewRecordingTime") for x in ids),
            "has_recording_size": any(x.endswith("textViewRecordingSize") for x in ids),
            "dump_stderr": stderr[:200],
        })
        print("%2d  %5.2fs  items %3d  record %-5s time %-5s size %-5s  %s" % (
            rows[-1]["n"], rows[-1]["seconds"], rows[-1]["items"],
            rows[-1]["has_button_record"], rows[-1]["has_recording_time"],
            rows[-1]["has_recording_size"], stderr[:120]))
        time.sleep(0.5)

    empty = sum(1 for r in rows if r["items"] == 0)
    with io.open(os.path.join(folder, "dump-reliability.json"), "w",
                 encoding="utf-8", newline="") as f:
        f.write(json.dumps(rows, indent=2, ensure_ascii=False))

    print("")
    print("the readings      : %d" % len(rows))
    print("the empty readings: %d" % empty)
    print("the mean time     : %.2f s" % (sum(r["seconds"] for r in rows) / len(rows)))
    failures = [r for r in rows if r["dump_stderr"]]
    print("the readings with a complaint of uiautomator: %d" % len(failures))
    for r in failures[:5]:
        print("   %d: %s" % (r["n"], r["dump_stderr"][:160]))


if __name__ == "__main__":
    main()
