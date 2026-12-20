"""Capture the revised UI and exercise real feeds in the emulator's isolated QA app."""
import json
import os
from pathlib import Path
import re
import sys
import time

os.environ["ANDROID_SERIAL"] = "emulator-5586"
sys.dont_write_bytecode = True
phase = Path(__file__).resolve().parent
repo = phase.parent.parent
sys.path.insert(0, str(phase.parent / "december-2026-real-phone"))
import device_lib as d

def set_values(values):
    root = d.ET.fromstring(d.read_prefs())
    for key, value in values.items():
        for node in list(root):
            if node.get("name") == key:
                root.remove(node)
        if isinstance(value, bool):
            d.ET.SubElement(root, "boolean", name=key, value=str(value).lower())
        else:
            d.ET.SubElement(root, "string", name=key).text = value
    d.write_prefs(d.ET.tostring(root, encoding="utf-8"))

def capture(name):
    (phase / (name + ".png")).write_bytes(d.adb("exec-out", "screencap", "-p"))

def capture_list():
    # Ensure the QA app is on Favorites before shooting either theme.
    d.tap_text("Favorites")

def play(name):
    d.tap_text(name)
    time.sleep(8)

def apk_logs():
    pid = d.shell("pidof", d.PACKAGE).decode().strip()
    raw = d.adb("logcat", "-d", "--pid=" + pid, "-v", "threadtime",
                "PLAY:I", "AndroidRuntime:E", "*:S").decode(errors="replace")
    return [line for line in raw.splitlines() if "METADATA_DISCOVERY" in line or "MEDIASESSION" in line
            or "FATAL EXCEPTION" in line or "what=metadata" in line]

assert d.shell("getprop", "ro.kernel.qemu").strip() == b"1"
catalogue = json.loads((repo / "app/src/main/assets/metadata_sources.json").read_text(encoding="utf-8"))
sources = {row["id"]: row for row in catalogue["sources"]}
stations = [d.station("CHIRP Radio", sources["chirp"]["streams"][0], "acceptance-chirp",
                      homepage="https://chirpradio.org", state="Chicago", tags="indie, public radio",
                      favicon="https://chirpradio.org/favicon.png")]
selections = [("Inhailer Radio", "inhailer"), ("WHSN 89.3", "whsn"),
              ("SomaFM Groove Salad", "soma.groovesalad"), ("FLOOD FM", "floodfm"),
              ("The SoCal Sound", "socalsound"), ("WICB 91.7", "wicb"),
              ("SomaFM Indie Pop Rocks!", "soma.indiepop"), ("The Colorado Sound", "coloradosound")]
for name, connector in selections:
    source = sources["scrobbleradio-" + connector]
    stations.append(d.station(name, source["streams"][0], "acceptance-" + connector))
if "--artwork" in sys.argv:
    custom = ["CUSTOM", "JSON", sources["scrobbleradio-inhailer"]["endpoint"], "data.track_artist",
              "data.track_title", "data.track_album", "data.artwork_urls.large",
              "data.start_time", 30, 300]
    d.start()
    time.sleep(2)
    set_values({"theme_name": "dark", "station_metadata_config_acceptance-inhailer": json.dumps(custom)})
    capture_list()
    play("Inhailer Radio")
    deadline = time.monotonic() + 45
    while time.monotonic() < deadline:
        if any("proof=none raw_artist=" in line for line in apk_logs()):
            time.sleep(5)  # Let Glide finish painting the resolved cover.
            break
        time.sleep(4)
    capture("emulator-album-mini-dark")
    node = d.wait_text("playerRadioImage", timeout=10)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    d.tap((x1 + x2) / 2, (y1 + y2) / 2, 3)
    capture("emulator-album-now-playing-dark")
    print("Inhailer custom source and artwork", *apk_logs()[-25:], sep="\n", flush=True)
    d.stop()
    raise SystemExit(0)

d.stop()
d.shell("run-as", d.PACKAGE, "rm", "-f", "files/the_database_of_the_checks")
d.shell("pm", "grant", d.PACKAGE, "android.permission.POST_NOTIFICATIONS")
d.start()
time.sleep(3)
set_values({"favourites": json.dumps(stations), "theme_name": "light",
            "settings_dynamic_colors": False, "load_icons": True,
            "icons_only_favorites_style": False, "lastfm_enabled": False,
            "listenbrainz_enabled": False, "metadata_discovery_mode": "automatic"})
capture_list()
capture("emulator-favorites-light")
play("CHIRP Radio")
capture("emulator-mini-light")
# The tablet fallback is exercised elsewhere. Here switch the app theme while
# preserving the fixture, then reopen Now Playing at the same handset size.
set_values({"theme_name": "dark"})
capture_list()
play("CHIRP Radio")
time.sleep(15)
mini = d.find("playerRadioImage")
if mini is not None:
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", mini.get("bounds")))
    d.tap((x1 + x2) / 2, (y1 + y2) / 2, 3)
capture("emulator-now-playing-dark")
print("CHIRP", *apk_logs()[-14:], sep="\n", flush=True)
d.back()
capture_list()
for name, _ in selections[:5]:
    before = set(apk_logs())
    try:
        play(name)
        time.sleep(6)
    except RuntimeError as error:
        print(name, error, flush=True)
        continue
    for line in apk_logs():
        if line not in before:
            print(name, line, flush=True)
d.stop()
