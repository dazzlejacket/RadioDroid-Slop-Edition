"""Drive the Android Auto browse tree on the QA package with the Desktop Head Unit.

Starts Android Auto's head-unit server from the phone's settings overflow,
walks Favorites -> Folders -> Imported Stations -> Favorites and opens CHIRP
Radio, then stops the head-unit server again. Developer mode is left as found
and the reverse tunnel 8099 -> 8099 is not touched.
"""
import pathlib
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

sys.dont_write_bytecode = True
phase = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(phase.parent / "december-2026-real-phone"))
import device_lib as d

DHU = pathlib.Path.home() / "AppData/Local/Android/Sdk/extras/google/auto/desktop-head-unit.exe"
CONFIG = pathlib.Path.home() / "AppData/Local/Temp/radiodroid-acceptance-dhu.ini"
LOG = phase / "dhu-final-browse.log"


def aa_server(action):
    d.shell("am", "start", "-a", "com.google.android.projection.gearhead.SETTINGS")
    time.sleep(2)
    d.shell("input", "tap", "1030", "200")
    time.sleep(1)
    d.shell("uiautomator", "dump", "/sdcard/aa-ui.xml")
    raw = d.adb("exec-out", "cat", "/sdcard/aa-ui.xml")
    bounds = {node.get("text"): node.get("bounds")
              for node in ET.fromstring(raw).iter("node") if node.get("text")}
    if action in bounds:
        x1, y1, x2, y2 = map(int, bounds[action].replace("][", ",")
                             .replace("[", "").replace("]", "").split(","))
        d.shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
        time.sleep(2)
    return action in bounds


def main():
    assert d.SERIAL == "ZD222N4S4K" and d.PACKAGE.endswith(".qa")
    d.stop()
    d.start()
    time.sleep(4)
    started = aa_server("Start head unit server")
    d.shell("input", "keyevent", "4")
    time.sleep(1)
    port = d.adb("forward", "tcp:0", "tcp:5277").decode().strip()
    assert port and port.isdecimal()
    with LOG.open("wb") as log:
        process = subprocess.Popen(
            [str(DHU), "--config", str(CONFIG), "--headless", f"--adb={port}"],
            cwd=phase, stdin=subprocess.PIPE, stdout=log, stderr=subprocess.STDOUT)

        def send(command, delay=0.0):
            process.stdin.write((command + "\n").encode())
            process.stdin.flush()
            if delay:
                time.sleep(delay)

        try:
            send("sleep 7")
            send("tap 1875 502", 12)      # RadioDroid QA in the media rail
            send("tap 678 65", 5)         # Back from the player to the browse tree
            send("screenshot dhu-final-browse-favorites.png", 1)
            send("tap 722 277", 4)        # Folders
            send("screenshot dhu-final-browse-folders.png", 1)
            send("tap 722 395", 4)        # Imported Stations
            send("screenshot dhu-final-browse-imported.png", 1)
            send("tap 722 190", 3)        # Favorites
            send("tap 722 150", 2)
            send("tap 1060 590", 9)       # CHIRP Radio
            send("screenshot dhu-final-browse-playing.png", 1)
            send("quit", 1)
        finally:
            try:
                process.stdin.close()
            except Exception:
                pass
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                process.terminate()
                process.wait(timeout=5)
    d.adb("forward", "--remove", f"tcp:{port}", check=False)
    aa_server("Stop head unit server")
    d.shell("input", "keyevent", "4")
    d.shell("input", "keyevent", "4")
    d.shell("input", "keyevent", "HOME")
    d.stop()
    print("head unit server started:", started, flush=True)
    print("reverse:", d.adb("reverse", "--list", check=False).decode().strip(), flush=True)
    print("forward:", repr(d.adb("forward", "--list", check=False).decode().strip()), flush=True)
    print("qa pid:", repr(d.adb("shell", "pidof", d.PACKAGE, check=False).decode().strip()), flush=True)


if __name__ == "__main__":
    main()
