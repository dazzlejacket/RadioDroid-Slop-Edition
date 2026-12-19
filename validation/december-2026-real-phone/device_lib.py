"""Shared helpers for the real-phone QA checks of RadioDroid.

The QA package `net.programmierecke.radiodroid2.qa` has its own applicationId
and data directory. Nothing here reads, writes, stops or installs the user's
`net.programmierecke.radiodroid2` package.
"""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ADB = os.environ.get("ADB", r"C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe")
SERIAL = os.environ.get("ANDROID_SERIAL", "ZD222N4S4K")
PACKAGE = "net.programmierecke.radiodroid2.qa"
COMPONENT = PACKAGE + "/net.programmierecke.radiodroid2.ActivityMain"
OUT = Path(__file__).parent


def adb(*args, payload=None, timeout=60, check=True):
    result = subprocess.run([ADB, "-s", SERIAL, *args], input=payload,
                            capture_output=True, timeout=timeout)
    if check and result.returncode != 0:
        raise RuntimeError("adb %r failed (%s): %s" % (
            args, result.returncode, result.stderr.decode(errors="replace")[:1000]))
    return result.stdout


def shell(*args, **kwargs):
    return adb("shell", *args, **kwargs)


def stop():
    shell("am", "force-stop", PACKAGE)


def start():
    shell("am", "start", "-n", COMPONENT)


def restart():
    stop()
    start()
    time.sleep(2.5)


def tap(x, y, delay=0.7):
    shell("input", "tap", str(int(x)), str(int(y)))
    time.sleep(delay)


def back():
    shell("input", "keyevent", "4")
    time.sleep(0.6)


def nodes():
    remote = "/sdcard/radiodroid-qa-ui.xml"
    for _ in range(5):
        try:
            out = shell("uiautomator", "dump", remote, timeout=40)
        except Exception:
            time.sleep(1.5)
            continue
        if b"dumped to" in out:
            raw = adb("exec-out", "cat", remote)
            return list(ET.fromstring(raw).iter("node"))
        time.sleep(1.5)
    raise RuntimeError("uiautomator did not dump the hierarchy")


def node_matches(node, text):
    values = [node.get("text", ""), node.get("content-desc", ""),
              node.get("resource-id", "").split(":id/")[-1]]
    target = text.casefold()
    return any(target == value.casefold() for value in values if value)


def find(text, contains=False):
    for node in nodes():
        values = [node.get("text", ""), node.get("content-desc", ""),
                  node.get("resource-id", "").split(":id/")[-1]]
        for value in values:
            if not value:
                continue
            if (text.casefold() in value.casefold()) if contains else (text.casefold() == value.casefold()):
                return node
    return None


def tap_text(text, contains=False, delay=0.8):
    node = find(text, contains=contains)
    if node is None:
        visible = [(n.get("text"), n.get("content-desc"), n.get("resource-id"))
                   for n in nodes() if n.get("text") or n.get("content-desc")]
        raise RuntimeError("No visible element %r; visible=%r" % (text, visible[:40]))
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    tap((x1 + x2) // 2, (y1 + y2) // 2, delay)
    return node


def shot(name):
    data = adb("exec-out", "screencap", "-p", timeout=45)
    path = OUT / (name + ".png")
    path.write_bytes(data)
    return path


def logcat(clear=False):
    if clear:
        adb("logcat", "-c")
        return b""
    return adb("logcat", "-d", "-v", "brief", timeout=45)


def app_log_lines(filter_text=None):
    lines = logcat().decode(errors="replace").splitlines()
    result = []
    for line in lines:
        if "radiodroid2" not in line and "RadioDroid" not in line:
            continue
        if filter_text and filter_text not in line:
            continue
        result.append(line)
    return result


def wait_text(text, timeout=20, contains=False):
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            node = find(text, contains=contains)
            if node is not None:
                return node
        except Exception:
            pass
        time.sleep(1.0)
    raise RuntimeError("Text %r did not appear within %ss" % (text, timeout))


def prefs_path():
    return "shared_prefs/%s_preferences.xml" % PACKAGE


def read_prefs():
    return adb("exec-out", "run-as", PACKAGE, "cat", prefs_path())


def write_prefs(data: bytes):
    stop()
    adb("shell", "run-as %s sh -c 'cat > %s'" % (PACKAGE, prefs_path()), payload=data)
    start()
    time.sleep(2.5)


def set_pref(name, value, kind="string"):
    root = ET.fromstring(read_prefs())
    for child in list(root):
        if child.get("name") == name:
            root.remove(child)
    if value is None:
        write_prefs(ET.tostring(root, encoding="utf-8"))
        return
    if kind == "boolean":
        ET.SubElement(root, "boolean", name=name,
                      value="true" if value else "false")
    elif kind == "int":
        ET.SubElement(root, "int", name=name, value=str(value))
    else:
        ET.SubElement(root, "string", name=name).text = str(value)
    write_prefs(b'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n' +
                ET.tostring(root, encoding="utf-8"))


def seed_favourites(stations):
    import json
    root = ET.fromstring(read_prefs())
    for child in list(root):
        if child.get("name") in ("favourites", "history"):
            root.remove(child)
    ET.SubElement(root, "string", name="favourites").text = json.dumps(stations)
    write_prefs(b'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n' +
                ET.tostring(root, encoding="utf-8"))


def station(name, url, uuid, homepage="", country="United States", state="",
            countrycode="US", tags="", codec="MP3", bitrate=128, imported=False,
            working=True, favicon="", legacy_deleted=False):
    return {
        "stationuuid": uuid, "name": name, "url": url, "homepage": homepage,
        "country": country, "state": state, "countrycode": countrycode,
        "tags": tags, "language": "english", "codec": codec,
        "bitrate": str(bitrate), "lastcheckok": "1" if working else "0",
        "favicon": favicon, "votes": 0, "clickcount": 0, "clicktrend": 0,
        "hls": "0", "DeletedOnServer": "1" if legacy_deleted else "0",
        "group": "", "imported": "1" if imported else "",
        "xmplaylistchannelid": "", "xmplaylistchannelnumber": "",
        "xtreamstreamid": "",
    }
