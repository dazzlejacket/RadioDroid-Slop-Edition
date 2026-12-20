"""Finish the real-phone Android Auto (Desktop Head Unit) browse + playback check.

Uses the isolated QA package only. Keeps the existing adb reverse 8099 -> 8099
untouched; projection uses a temporary host forward to tcp:5277 and removes it.
Runs headless DHU for a 5 minute playback window and writes a log alongside the
screenshots.
"""
import hashlib
import pathlib
import subprocess
import sys
import time

sys.dont_write_bytecode = True
phase = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(phase.parent / "december-2026-real-phone"))
import device_lib as d

DHU = pathlib.Path.home() / "AppData/Local/Android/Sdk/extras/google/auto/desktop-head-unit.exe"
CONFIG = pathlib.Path.home() / "AppData/Local/Temp/radiodroid-acceptance-dhu.ini"
LOG = phase / "dhu-final.log"
OBS = phase / "dhu-final-observations.txt"

PROD_FILES = [
    "shared_prefs/net.programmierecke.radiodroid2_preferences.xml",
    "shared_prefs/metadata_source_bindings.xml",
    "databases/radio_droid_database",
]


def prod_hashes():
    result = {}
    for path in PROD_FILES:
        data = d.adb("exec-out", "run-as", "net.programmierecke.radiodroid2", "cat", path)
        result[path] = hashlib.sha256(data).hexdigest()
    return result


def media_state():
    raw = d.shell("dumpsys", "media_session").decode(errors="replace")
    lines = [line.strip() for line in raw.splitlines()
             if "description=" in line or "state=PlaybackState" in line]
    return lines


def write_obs(text):
    print(text, flush=True)
    with OBS.open("a", encoding="utf-8") as handle:
        handle.write(text + "\n")


def main():
    assert d.SERIAL == "ZD222N4S4K"
    assert d.PACKAGE.endswith(".qa")
    assert d.shell("getprop", "ro.kernel.qemu").strip() != b"1"
    d.stop()
    time.sleep(1)
    before = prod_hashes()
    write_obs("prod hashes before: " + repr(before))
    write_obs("tunnel before: " + d.adb("reverse", "--list", check=False).decode().strip())

    LOG.write_text("", encoding="utf-8")
    OBS.unlink(missing_ok=True)
    port = d.adb("forward", "tcp:0", "tcp:5277").decode().strip()
    assert port and port.isdecimal(), port
    stderr = LOG.open("ab")
    process = subprocess.Popen(
        [str(DHU), "--config", str(CONFIG), "--headless", f"--adb={port}"],
        cwd=phase, stdin=subprocess.PIPE, stdout=stderr, stderr=subprocess.STDOUT,
    )

    def send(command, delay=0.0):
        process.stdin.write((command + "\n").encode())
        process.stdin.flush()
        if delay:
            time.sleep(delay)

    def screenshot(name, delay=1.0):
        send(f"screenshot {name}", delay)

    try:
        send("sleep 5")
        screenshot("dhu-final-01-launcher.png", 1)
        send("tap 1875 1034", 2)          # Android Auto app grid button
        screenshot("dhu-final-02-grid.png", 1)
        send("tap 770 525", 9)            # RadioDroid QA icon
        screenshot("dhu-final-03-favorites.png", 1)
        write_obs("after open QA: " + repr(media_state()))
        send("tap 720 260", 4)            # Folders in the QA browse rail
        screenshot("dhu-final-04-folders.png", 1)
        send("tap 720 390", 4)            # Imported Stations
        screenshot("dhu-final-05-imported.png", 1)
        send("tap 720 130", 3)            # Favorites
        send("tap 1060 590", 9)           # CHIRP Radio row
        screenshot("dhu-final-06-playing.png", 1)
        write_obs("after play CHIRP: " + repr(media_state()))

        for minute in range(1, 6):
            time.sleep(60)
            if minute in (1, 3, 5):
                screenshot(f"dhu-final-07-playing-{minute}min.png", 1)
            write_obs(f"minute {minute}: " + repr(media_state()))
            app_id = d.adb("shell", "pidof", d.PACKAGE, check=False).decode().strip()
            write_obs(f"minute {minute}: qa pid={app_id!r}")

        send("keycode media_pause", 3)
        write_obs("after head-unit pause: " + repr(media_state()))
        send("keycode media_play", 3)
        write_obs("after head-unit play: " + repr(media_state()))
        screenshot("dhu-final-08-after-pause-play.png", 1)
        send("quit", 1)
    except Exception as error:
        write_obs("ERROR: " + repr(error))
        raise
    finally:
        try:
            process.stdin.close()
        except Exception:
            pass
        try:
            process.wait(timeout=10)
        except subprocess.TimeoutExpired:
            process.terminate()
            try:
                process.wait(timeout=5)
            except subprocess.TimeoutExpired:
                process.kill()
        stderr.close()
        d.adb("forward", "--remove", f"tcp:{port}", check=False)

    d.stop()
    time.sleep(1)
    after = prod_hashes()
    write_obs("prod hashes after: " + repr(after))
    write_obs("prod unchanged: " + repr(before == after))
    write_obs("tunnel after: " + d.adb("reverse", "--list", check=False).decode().strip())
    write_obs("qa pid after: " + repr(
        d.adb("shell", "pidof", d.PACKAGE, check=False).decode().strip()))


if __name__ == "__main__":
    main()
