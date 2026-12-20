import json, re, sys, tempfile, time
from pathlib import Path
sys.path.insert(0, str(Path.cwd() / "radiodroid-modern/validation/december-2026-real-phone"))
import device_lib as d
out = Path.cwd() / "radiodroid-modern/validation/final-acceptance"
def brief(*args):
    return d.shell(*args).decode(errors="replace")
def capture(name):
    (out / (name + ".png")).write_bytes(d.adb("exec-out", "screencap", "-p"))
def marks(*args, terms):
    print("\n".join(line for line in brief(*args).splitlines() if any(term in line for term in terms)), flush=True)
def tap_id(name):
    d.tap_text(name)
# Start from the full player with Radio Paradise already playing in SRM_ONLY.
path = "/sdcard/Music/Recordings"
before = set(brief("ls", "-1", path).splitlines())
stamp = brief("date", "+%m-%d_%H:%M:%S.000").strip().replace("_", " ")
d.back()  # Close the open overflow.
d.tap(115, 2075, 2)
capture("record-setup")
record_active = True
capture("srm-start")
marks("dumpsys","battery",terms=("powered:", "Charge counter", "level:", "temperature:"))
d.shell("input", "keyevent", "223")
t0 = time.monotonic()
for minute in (0, 5, 10, 15, 20, 25):
    while time.monotonic() < t0 + minute * 60:
        time.sleep(10)
    print("Screen-off checkpoint", minute, flush=True)
    marks("dumpsys","power",terms=("mWakefulness=", "RadioDroid:"))
    marks("dumpsys","battery",terms=("USB powered:", "Charge counter", "level:", "temperature:"))
    logs = d.adb("logcat", "-d", "-T", stamp, "-v", "threadtime", "PLAY:I", "RecordingStorage:I", "RecordingTimeline:I", "AndroidRuntime:E", "*:S").decode(errors="replace")
    (out / "srm-recording-log.txt").write_text(logs, encoding="utf-8")
    print("\n".join(line for line in logs.splitlines() if "srm confirmed" in line or "MEDIASESSION title=" in line)[-2400:], flush=True)
d.shell("input", "keyevent", "224")
d.shell("input", "keyevent", "82")
time.sleep(2)
if record_active:
    d.tap(115, 2075, 2)
    time.sleep(2)
capture("srm-end")
for name in sorted(set(brief("ls", "-1", path).splitlines()) - before):
    print("New recording", name, flush=True)
    if name.startswith("Radio Paradise") and name.lower().endswith((".aac", ".mp3")):
        dest = str(Path(tempfile.gettempdir()) / ("radiodroid-acceptance" + Path(name).suffix))
        print(d.adb("pull", path + "/" + name, dest).decode(errors="replace"), dest, flush=True)
d.stop()
