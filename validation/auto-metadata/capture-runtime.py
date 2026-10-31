import subprocess, pathlib, re
ADB=r"C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe"
out=pathlib.Path(__file__).parent / "build-logs"
def redact(text):
    return re.sub(r"https?://[^\s]+", "[URL redacted]", text)
pid=subprocess.check_output([ADB,"shell","pidof","net.programmierecke.radiodroid2"],text=True).strip().split()[0]
raw=subprocess.check_output([ADB,"logcat","-d","--pid",pid,"-v","threadtime","-s","PLAY:I","MetadataContract:I","AndroidRuntime:E","ExoPlayerWrapper:I","ExoPlayerImplInternal:E"],text=True,encoding="utf-8",errors="replace")
(out/"device-runtime.txt").write_text(redact(raw),encoding="utf-8")
raw=subprocess.check_output([ADB,"shell","dumpsys","media_session"],text=True,encoding="utf-8",errors="replace")
lines=[]
inside=False
for line in raw.splitlines():
    if line.startswith("    ") and not line.startswith("      "):
        inside="net.programmierecke.radiodroid2 " in line
    if inside and any(x in line for x in ("package=", "metadata: size=", "state=PlaybackState")):
        lines.append(line)
(out/"media-session.txt").write_text(redact("\n".join(lines)),encoding="utf-8")
print("Saved redacted runtime log and MediaSession summary")
