"""Exercise the exact final candidate on the real phone, under the QA package ID."""
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time

sys.dont_write_bytecode = True
phase = Path(__file__).resolve().parent
repo = phase.parent.parent
sys.path.insert(0, str(phase.parent / "december-2026-real-phone"))
import device_lib as d

def capture(name):
    (phase / (name + ".png")).write_bytes(d.adb("exec-out", "screencap", "-p"))

def sdk(tool, *args):
    return subprocess.check_output([str(tool), *args], stderr=subprocess.DEVNULL,
                                   text=True, errors="replace")

assert d.SERIAL == "ZD222N4S4K" and d.PACKAGE.endswith(".qa")
candidate = next((repo / "app/build/outputs/apk/qa/debug").glob("*4a7fd513.apk"))
tools = max(path.parent for path in Path(r"C:\Users\grego\.pipecast-tools\android-sdk\build-tools").glob("*/apksigner.bat"))
badging = sdk(tools / "aapt.exe", "dump", "badging", str(candidate))
assert "package: name='net.programmierecke.radiodroid2.qa' versionCode='109'" in badging
remote = d.shell("pm", "path", d.PACKAGE).decode().splitlines()[0].removeprefix("package:")
with tempfile.TemporaryDirectory(prefix="radiodroid-qa-signer-") as temp:
    old = Path(temp) / "installed-qa.apk"
    d.adb("pull", remote, str(old))
    digests = []
    # Invoke the build-tools JAR directly so Windows does not need shell quoting.
    java = r"C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1\bin\java.exe"
    for path in (old, candidate):
        signature = sdk(java, "-jar", str(tools / "lib/apksigner.jar"),
                        "verify", "--print-certs", str(path))
        digests.append(re.search(r"certificate SHA-256 digest: ([a-f0-9]+)", signature)[1])
    assert digests[0] == digests[1], "QA signer changed"
print("QA package and signer verified")
print(d.adb("install", "-r", str(candidate)).decode().strip())
try:
    d.start()
    time.sleep(3)
    d.tap_text("Favorites")
    capture("phone-final-favorites")
    d.tap_text("CHIRP Radio")
    time.sleep(9)
    d.tap_text("playerRadioImage")
    time.sleep(3)
    capture("phone-final-player")
    session = d.shell("dumpsys", "media_session").decode(errors="replace")
    print("\n".join(line.strip() for line in session.splitlines() if "PLAYING" in line or "description=" in line)[:1700])
finally:
    d.stop()
