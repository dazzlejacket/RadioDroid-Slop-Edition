"""Probe the installed Android Auto Desktop Head Unit without changing phone settings."""
from pathlib import Path
import subprocess
import sys

sys.dont_write_bytecode = True
phase = Path(__file__).resolve().parent
sys.path.insert(0, str(phase.parent / "december-2026-real-phone"))
import device_lib as d

DHU = Path.home() / "AppData/Local/Android/Sdk/extras/google/auto/desktop-head-unit.exe"

def run_dhu(transport):
    print(transport, flush=True)
    try:
        result = subprocess.run(
            [str(DHU), "--headless", transport], cwd=DHU.parent,
            input=b"sleep 8\nquit\n", stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            timeout=20,
        )
        return result.stdout.decode(errors="replace"), result.returncode
    except subprocess.TimeoutExpired as error:
        return (error.stdout or b"").decode(errors="replace"), 124

assert d.SERIAL == "ZD222N4S4K"
assert d.shell("getprop", "ro.kernel.qemu").strip() != b"1"
assert not d.shell("pidof", d.PACKAGE, check=False).strip(), "Release the QA playback before testing projection"

# Request a new host port with no effect on the existing 8099 reverse mapping.
port = d.adb("forward", "tcp:0", "tcp:5277").decode().strip()
try:
    if port and port.isdecimal():
        output, status = run_dhu(f"--adb={port}")
        print(output, flush=True)
        print("ADB transport exit", status, flush=True)
finally:
    if port and port.isdecimal():
        d.adb("forward", "--remove", f"tcp:{port}", check=False)

# Accessory mode is attempted only when explicitly enabled for this phone turn.
# The stock Windows driver may expose ADB without exposing Android Open Accessory.
if "--usb" in sys.argv:
    output, status = run_dhu("--usb")
    print(output, flush=True)
    print("USB transport exit", status, flush=True)
print("Tunnel:", d.adb("reverse", "--list", check=False).decode().strip())
