"""Launch, inspect, and capture the RadioDroid Free build on the disposable emulator."""
import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ADB = Path.home() / "AppData/Local/Android/Sdk/platform-tools/adb.exe"
SERIAL = "emulator-5580"
PACKAGE = "net.programmierecke.radiodroid2"
OUT = Path(__file__).parent


def adb(*args, payload=None):
    return subprocess.run([str(ADB), "-s", SERIAL, *args], input=payload,
                          capture_output=True, check=True, timeout=45).stdout


def guard():
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1"
    adb("shell", "run-as", PACKAGE, "ls", "files/the_database_of_the_checks")


def nodes():
    remote = "/sdcard/radiodroid-artwork-walk.xml"
    for _ in range(4):
        try:
            output = adb("shell", "uiautomator", "dump", remote)
        except subprocess.CalledProcessError:
            time.sleep(2)
            continue
        if b"dumped to:" in output:
            return list(ET.fromstring(adb("exec-out", "cat", remote)).iter("node"))
        time.sleep(2)
    raise RuntimeError("Android did not return a UI hierarchy")


def tap(value):
    for node in nodes():
        candidates = [node.get(name, "") for name in ("resource-id", "text", "content-desc")]
        if any(value.lower() == candidate.lower().split(":id/")[-1] for candidate in candidates):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            return
    raise RuntimeError(f"No visible element {value!r}")


def capture(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    for node in nodes():
        if node.get("text") or node.get("content-desc"):
            print(node.get("resource-id"), node.get("text"), node.get("content-desc"))


def configure_chirp():
    path = "shared_prefs/radiodroid_settings_of_the_checks.xml"
    adb("shell", "am", "force-stop", PACKAGE)
    xml = ET.fromstring(adb("exec-out", "run-as", PACKAGE, "cat", path))
    preference = "station_metadata_config_artwork-smoke-0"
    for row in xml.findall("string"):
        if row.get("name") == preference:
            xml.remove(row)
    ET.SubElement(xml, "string", name=preference).text = json.dumps([
        "CUSTOM", "JSON", "https://chirpng-prod-cms.chirpradio.org/api/tracks-played?sort=-playedAt&limit=1&page=1",
        "docs.0.artistName", "docs.0.trackName", "docs.0.albumName", "docs.0.albumArtUrl", "docs.0.playedAt",
    ])
    adb("shell", f"run-as {PACKAGE} sh -c 'cat >{path}'", payload=ET.tostring(xml))
    adb("shell", "am", "start", "-n", PACKAGE + "/.ActivityMain")


def seed():
    stations = [
        ("CHIRP Radio", "https://chirpradio1.streamguys1.com/live", "https://www.chirpradio.org/", "Chicago"),
        ("KEXP 90.3", "https://kexp.streamguys1.com/kexp160.aac", "https://www.kexp.org/", "Seattle"),
        ("KCRW 89.9", "https://streams.kcrw.com/kcrw_mp3", "https://www.kcrw.com/", "Santa Monica"),
    ]
    rows = []
    for index, (name, url, home, locality) in enumerate(stations):
        rows.append(dict(name=name, url=url, homepage=home, stationuuid=f"artwork-smoke-{index}",
                         country="United States", state=locality, countrycode="US",
                         codec="AAC" if "kexp" in url else "MP3", tags="public radio",
                         imported="1", lastcheckok="1"))
    xml = ET.Element("map")
    ET.SubElement(xml, "string", name="favourites").text = json.dumps(rows)
    adb("shell", "am", "force-stop", PACKAGE)
    adb("shell", f"run-as {PACKAGE} sh -c 'cat >shared_prefs/radiodroid_stations_of_the_checks.xml'",
        payload=ET.tostring(xml))
    adb("shell", "am", "start", "-n", PACKAGE + "/.ActivityMain")


if __name__ == "__main__":
    guard()
    command, *args = sys.argv[1:]
    if command == "seed":
        seed()
    elif command == "configure-live-chirp":
        configure_chirp()
    elif command == "tap":
        tap(args[0])
    elif command == "capture":
        capture(args[0])
    elif command == "shot":
        (OUT / (args[0] + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))
    elif command == "session":
        for line in adb("shell", "dumpsys", "media_session").decode(errors="replace").splitlines():
            if "metadata:" in line or "description=" in line or "package=" + PACKAGE in line:
                print(line.strip())
    else:
        raise ValueError(command)
