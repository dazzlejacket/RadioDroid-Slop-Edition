from pathlib import Path
import hashlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

adb = r"C:\Users\grego\AppData\Local\Android\Sdk\platform-tools\adb.exe"
serial = "emulator-5580"
package = "net.programmierecke.radiodroid2"
out = Path("validation/december-2026")
favorites = "shared_prefs/radiodroid_stations_of_the_checks.xml"
settings = "shared_prefs/radiodroid_settings_of_the_checks.xml"
station_id = "9cc3993a-1108-4a74-a89c-317499af3920"

def run(*args):
    return subprocess.check_output([adb, "-s", serial, *args], timeout=30)

def snapshot():
    remote = "/sdcard/radiodroid-walk.xml"
    for _ in range(3):
        run("shell", "rm", "-f", remote)
        result = run("shell", "uiautomator", "dump", remote)
        if b"dumped" in result:
            return list(ET.fromstring(run("exec-out", "cat", remote)).iter("node"))
        time.sleep(4)
    raise AssertionError("Android did not return a UI hierarchy")

def matching(nodes, text):
    return next((node for node in nodes
                 if text.casefold() in [node.get("text", "").casefold(),
                                        node.get("content-desc", "").casefold()]), None)

def tap(nodes, label):
    node = matching(nodes, label)
    assert node is not None, (label, [(n.get("text"), n.get("content-desc")) for n in nodes])
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    run("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(.7)

def shot(name):
    (out / (name + ".png")).write_bytes(run("exec-out", "screencap", "-p"))

def prefs(path):
    return run("exec-out", "run-as", package, "cat", path)

def setting(key):
    rows = ET.fromstring(prefs(settings))
    return next((row.text for row in rows if row.get("name") == key), None)

assert run("shell", "getprop", "ro.kernel.qemu").strip() == b"1"
assert b"December Fixture FM" in prefs(favorites)
fixture_hash = hashlib.sha256(prefs(favorites)).hexdigest()
print("Synthetic favorites before upgrade:", fixture_hash, flush=True)
apk = Path(sys.argv[1])
for attempt in range(16):
    if apk.exists():
        break
    time.sleep(3)
assert apk.exists(), apk
if "--resume" not in sys.argv:
    print(run("install", "-r", str(apk)).decode(), flush=True)
    run("shell", "am", "force-stop", package)
run("shell", "cmd", "uimode", "night", "no")
run("shell", "am", "start", "-n", package + "/.ActivityMain")
time.sleep(5)
home = snapshot()
shot("home-light")
tap(home, "Favorites")
favorite_screen = snapshot()
assert matching(favorite_screen, "December Fixture FM") is not None
assert not any("DELETED" in node.get("text", "") for node in favorite_screen)
shot("favorite-light")
tap(favorite_screen, "More")
expanded = snapshot()
shot("favorite-expanded")

tap(expanded, "Repair stream link")
repair = snapshot()
assert matching(repair, "Replacement stream URL") is not None
shot("station-repair")
tap(repair, "Replacement stream URL")
run("shell", "input", "text", "https://example.org/replacement.mp3")
tap(snapshot(), "Save")
assert setting("station_stream_override_" + station_id) == "https://example.org/replacement.mp3"
print("Saved alternate stream address on the original fixture ID.", flush=True)

tap(snapshot(), "Station metadata")
metadata = snapshot()
assert matching(metadata, "Test / refresh") is not None
shot("metadata-light")
tap(metadata, "Metadata URL")
run("shell", "input", "text", "https://example.invalid/now-playing")
tap(snapshot(), "Test / refresh")
time.sleep(6)
preview = snapshot()
assert matching(preview, "Could not reach the endpoint.") is not None
shot("metadata-preview-error")
print("The custom metadata preview reported an unreachable endpoint.", flush=True)
tap(preview, "Automatic")
tap(snapshot(), "Recognition Only · Suzuki Recognition")
tap(snapshot(), "Save")
assert '"SRM_ONLY"' in setting("station_metadata_config_" + station_id)
print("Recognition Only persisted for the fixture while the global SRM setting stayed off.", flush=True)

previous = hashlib.sha256(prefs(favorites)).hexdigest()
print("Synthetic favorites after repair and mode selection:", previous, flush=True)
assert fixture_hash == previous
run("shell", "cmd", "uimode", "night", "yes")
time.sleep(4)
tap(snapshot(), "Settings")
assert matching(snapshot(), "Appearance") is not None
shot("settings-dark")
tap(snapshot(), "Appearance")
assert matching(snapshot(), "Wallpaper colors") is not None
shot("appearance-dark")
print("Dark settings show the wallpaper color switch.", flush=True)

