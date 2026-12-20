"""Verify and remove only this acceptance run's synthetic media from the shared phone."""
import hashlib
import json
from pathlib import Path
import shlex
import subprocess
import sys
import tempfile

sys.dont_write_bytecode = True
phase = Path(__file__).resolve().parent
sys.path.insert(0, str(phase.parent / "december-2026-real-phone"))
import device_lib as d

STAMP = "2026-12-19_18-21-50"
STEM = f"Washed Out - Eyes Be Closed ({STAMP})"
RECORDING = f"/sdcard/Music/Recordings/{STEM}.mp3"
ORIGINAL = "net.programmierecke.radiodroid2"

def phone_path_exists(path):
    return d.shell("test -f " + shlex.quote(path) + " && echo yes", check=False).strip() == b"yes"

assert d.SERIAL == "ZD222N4S4K"
assert d.shell("getprop", "ro.kernel.qemu").strip() != b"1"
assert phone_path_exists(RECORDING), "The manual recording has not been finalized"
local = Path(tempfile.gettempdir()) / "radiodroid-radio-paradise-acceptance.mp3"
d.adb("pull", RECORDING, str(local), timeout=75)
info = subprocess.check_output([
    "ffprobe", "-v", "error", "-select_streams", "a:0",
    "-show_entries", "stream=codec_name,sample_rate,channels:format=duration,size,bit_rate",
    "-of", "json", str(local)
], timeout=60)
print("ffprobe", info.decode().strip())
assert float(json.loads(info)["format"]["duration"]) >= 1490, "Recording is shorter than the screen-off window"
subprocess.run(["ffmpeg", "-v", "error", "-xerror", "-i", str(local),
                "-map", "0:a:0", "-f", "null", "-"], check=True, timeout=90)
print("FFmpeg decoded all frames without errors")
candidates = [
    f"/sdcard/Documents/Recordings/{STEM}.cue.txt",
    f"/sdcard/Documents/Recordings/{STEM}.cue",
    f"/sdcard/Music/Recordings/{STEM}.cue.txt",
    f"/sdcard/Music/Recordings/{STEM}.cue",
]
found = [path for path in candidates if phone_path_exists(path)]
for path in found:
    cue = d.adb("exec-out", "cat " + shlex.quote(path))
    (phase / "radio-paradise.cue.txt").write_bytes(cue)
    print("Cue tracks:", sum(line.strip().startswith(b"TRACK ") for line in cue.splitlines()))

# Only the exact filenames created during the announced QA turn.
for path in [RECORDING, *found]:
    d.shell("rm -- " + shlex.quote(path))
    assert not phone_path_exists(path), path
print("Acceptance media removed from shared storage")
for path in [f"shared_prefs/{ORIGINAL}_preferences.xml",
             "shared_prefs/metadata_source_bindings.xml",
             "databases/radio_droid_database"]:
    data = d.adb("exec-out", "run-as", ORIGINAL, "cat", path)
    print(path, hashlib.sha256(data).hexdigest())
