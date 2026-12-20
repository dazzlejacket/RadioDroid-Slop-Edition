"""Re-check the final QA build's Material 3 phone screens and capture fresh shots.

Installs only the isolated QA flavor over the existing QA install, never the
production package. Restores the QA theme preference and leaves the QA app
stopped. Verifies the production package hashes before and after.
"""
import hashlib
import pathlib
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

sys.dont_write_bytecode = True
phase = pathlib.Path(__file__).resolve().parent
repo = phase.parent.parent
sys.path.insert(0, str(phase.parent / "december-2026-real-phone"))
import device_lib as d

PROD_FILES = [
    "shared_prefs/net.programmierecke.radiodroid2_preferences.xml",
    "shared_prefs/metadata_source_bindings.xml",
    "databases/radio_droid_database",
]


def prod_hashes():
    return {
        path: hashlib.sha256(
            d.adb("exec-out", "run-as", "net.programmierecke.radiodroid2", "cat", path)
        ).hexdigest()
        for path in PROD_FILES
    }


def sdk(tool, *args):
    return subprocess.check_output([str(tool), *args], stderr=subprocess.DEVNULL,
                                   text=True, errors="replace")


def capture(name):
    (phase / (name + ".png")).write_bytes(d.adb("exec-out", "screencap", "-p"))


def read_theme():
    root = ET.fromstring(d.read_prefs())
    for child in root:
        if child.get("name") == "theme_name":
            return child.text
    return "light"


def main():
    assert d.SERIAL == "ZD222N4S4K" and d.PACKAGE.endswith(".qa")
    before = prod_hashes()
    original_theme = read_theme()
    print("theme before:", original_theme, flush=True)
    apks = sorted((repo / "app/build/outputs/apk/qa/debug").glob("RadioDroid-qa-debug-DEV-0.86.913-*.apk"),
                  key=lambda p: p.stat().st_mtime, reverse=True)
    assert apks, "final QA APK not found"
    candidate = apks[0]
    tools = max(path.parent for path in
                pathlib.Path(r"C:\Users\grego\.pipecast-tools\android-sdk\build-tools").glob("*/apksigner.bat"))
    badging = sdk(tools / "aapt.exe", "dump", "badging", str(candidate))
    assert "package: name='net.programmierecke.radiodroid2.qa' versionCode='109'" in badging
    remote = d.shell("pm", "path", d.PACKAGE).decode().splitlines()[0].removeprefix("package:")
    with tempfile.TemporaryDirectory(prefix="radiodroid-qa-ui-") as temp:
        old = pathlib.Path(temp) / "installed-qa.apk"
        d.adb("pull", remote, str(old))
        java = r"C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1\bin\java.exe"
        digests = []
        for path in (old, candidate):
            signature = sdk(java, "-jar", str(tools / "lib/apksigner.jar"),
                            "verify", "--print-certs", str(path))
            digests.append(re.search(r"certificate SHA-256 digest: ([a-f0-9]+)", signature)[1])
        assert digests[0] == digests[1], "QA signer changed"
    print("candidate:", candidate.name, flush=True)
    print(d.adb("install", "-r", str(candidate)).decode().strip(), flush=True)
    prod_after_install = d.shell("dumpsys", "package", "net.programmierecke.radiodroid2").decode(errors="replace")
    assert "versionCode=108" in prod_after_install
    try:
        d.set_pref("theme_name", "light")
        d.start()
        time.sleep(3)
        d.tap_text("Favorites")
        capture("phone-final2-favorites-light")
        d.tap_text("CHIRP Radio")
        time.sleep(10)
        capture("phone-final2-mini-light")
        node = d.find("playerRadioImage")
        if node is not None:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            d.tap((x1 + x2) / 2, (y1 + y2) / 2, 3)
            capture("phone-final2-player-light")
        d.stop()

        d.set_pref("theme_name", "dark")
        d.start()
        time.sleep(3)
        d.tap_text("Favorites")
        capture("phone-final2-favorites-dark")
        d.tap_text("CHIRP Radio")
        time.sleep(10)
        capture("phone-final2-mini-dark")
        node = d.find("playerRadioImage")
        if node is not None:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            d.tap((x1 + x2) / 2, (y1 + y2) / 2, 3)
            capture("phone-final2-player-dark")
    finally:
        d.set_pref("theme_name", original_theme)
        d.stop()
        after = prod_hashes()
        print("prod unchanged:", before == after, flush=True)
        print("tunnel:", d.adb("reverse", "--list", check=False).decode().strip(), flush=True)
        print("qa pid:", d.shell("pidof", d.PACKAGE, check=False).decode().strip(), flush=True)
        assert before == after


if __name__ == "__main__":
    main()
