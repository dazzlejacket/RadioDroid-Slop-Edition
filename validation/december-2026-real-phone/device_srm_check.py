import sys, time, json
from pathlib import Path
sys.path.insert(0, r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')
import device_lib as d

root = d.ET.fromstring(d.read_prefs())

def put(name, value, kind="string"):
    for child in list(root):
        if child.get("name") == name:
            root.remove(child)
    if kind == "boolean":
        d.ET.SubElement(root, "boolean", name=name, value="true" if value else "false")
    elif kind == "int":
        d.ET.SubElement(root, "int", name=name, value=str(value))
    else:
        d.ET.SubElement(root, "string", name=name).text = str(value)

put("station_metadata_config_qa-rp", json.dumps(["SRM_ONLY", "JSON", "", "", "", "", "", "", 60, 90]))
put("settings_srm_enabled", True, "boolean")
put("lastfm_enabled", False, "boolean")
put("listenbrainz_enabled", False, "boolean")
put("theme_name", "light")
d.write_prefs(b'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n' + d.ET.tostring(root, encoding="utf-8"))
time.sleep(0.5)
d.adb('logcat', '-c')
d.tap_text('Favorites')
time.sleep(2)
d.tap_text('Radio Paradise')
time.sleep(12)
print(d.shot('srm-playing'))
out = Path(r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone\srm_device_log.txt')
lines = []
start = time.time()
confirmed = False
while time.time() - start < 100:
    time.sleep(8)
    logs = d.adb('logcat', '-d', '-v', 'brief').decode(errors='replace').splitlines()
    srm = [l for l in logs if 'DIAG what=srm' in l or 'SRM' in l or 'srm' in l]
    fresh = [l for l in srm if l not in lines]
    for l in fresh:
        print('%4ds %s' % (time.time() - start, l))
        lines.append(l)
        if 'DIAG what=srm confirmed' in l:
            confirmed = True
    if confirmed:
        break
out.write_text('\n'.join(lines) + '\n', encoding='utf-8')
print('confirmed=', confirmed)
print(d.shot('srm-result'))
print(d.adb('shell', 'dumpsys', 'media_session').decode(errors='replace')[-1800:])
