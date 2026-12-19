import sys, time, json, re
from pathlib import Path
sys.path.insert(0, r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')
import device_lib as d

OUT = Path(r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')

def tap_id(rid, delay=1.0):
    for n in d.nodes():
        r = n.get('resource-id', '')
        if r.endswith(':id/' + rid):
            x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
            d.tap((x1 + x2) / 2, (y1 + y2) / 2, delay)
            return n
    raise RuntimeError('no id ' + rid + '; visible=' + str([(n.get('text'), n.get('resource-id')) for n in d.nodes() if n.get('text') or n.get('resource-id')][:60]))

def tap_text(text, delay=1.0, contains=False):
    n = d.find(text, contains=contains)
    if n is None:
        raise RuntimeError('no text ' + repr(text) + '; visible=' + str([(n.get('text'), n.get('resource-id')) for n in d.nodes() if n.get('text')][:60]))
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
    d.tap((x1 + x2) / 2, (y1 + y2) / 2, delay)
    return n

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
put("theme_name", "light")
put("lastfm_enabled", False, "boolean")
put("listenbrainz_enabled", False, "boolean")
put("settings_srm_enabled", False, "boolean")
d.write_prefs(b'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n' + d.ET.tostring(root, encoding="utf-8"))
time.sleep(0.5)
d.adb('logcat', '-c')
d.tap(70, 197, 1.2)
tap_text('Scheduled recordings', delay=2)
print('schedule nodes', [(n.get('text'), n.get('content-desc'), n.get('resource-id')) for n in d.nodes() if n.get('text') or n.get('content-desc') or n.get('resource-id')][:20])
print(d.shot('rec-01-schedule'))
tap_id('buttonAddSchedule', delay=1.5)
print('dialog nodes', [(n.get('text'), n.get('resource-id')) for n in d.nodes() if n.get('text') or n.get('resource-id')][:30])
print(d.shot('rec-02-dialog'))
tap_id('spinnerStation', delay=1.2)
print('spinner nodes', [(n.get('text'), n.get('resource-id')) for n in d.nodes() if n.get('text')][:40])
tap_text('QA Recording', delay=1.2)
tap_id('editTextDuration', delay=0.6)
d.adb('shell', 'input', 'keyevent', '123')
for _ in range(4):
    d.adb('shell', 'input', 'keyevent', '67')
d.adb('shell', 'input', 'text', '1')
time.sleep(0.5)
d.back()
time.sleep(0.8)
print(d.shot('rec-03-filled'))
# Scroll the dialog until Record now is visible.
found = d.find('Record now')
for _ in range(4):
    if found is not None:
        break
    d.adb('shell', 'input', 'swipe', '540', '1700', '540', '700', '500')
    time.sleep(0.8)
    found = d.find('Record now')
print('record-now found:', found is not None, 'dialog texts', [(n.get('text'), n.get('resource-id')) for n in d.nodes() if n.get('text')][:30])
if found is None:
    raise SystemExit('Record now not visible')
x1, y1, x2, y2 = map(int, re.findall(r'\d+', found.get('bounds')))
d.tap((x1 + x2) / 2, (y1 + y2) / 2, 3.0)
started = time.time()
print(d.shot('rec-04-started'))
print('service:', [l for l in d.adb('shell', 'dumpsys', 'activity', 'services').decode(errors='replace').splitlines() if 'ScheduledRecordingService' in l][:5])
# Lock the screen and record with the screen off.
d.adb('shell', 'input', 'keyevent', '26')
time.sleep(2)
print('power:', [l for l in d.adb('shell', 'dumpsys', 'power').decode(errors='replace').splitlines() if 'mWakefulness=' in l][:1])
time.sleep(38)
d.adb('shell', 'input', 'keyevent', '26')
time.sleep(1.5)
d.adb('shell', 'input', 'keyevent', '82')
time.sleep(2)
print(d.shot('rec-05-woke'))
remaining = 78 - (time.time() - started)
if remaining > 0:
    time.sleep(remaining)
print(d.shot('rec-06-done'))
logs = d.adb('logcat', '-d', '-v', 'time').decode(errors='replace').splitlines()
keep = [l for l in logs if 'ScheduledRecording' in l or 'RecordingTimeline' in l or 'RecordingStorage' in l or 'new song' in l or 'list of the songs' in l]
(OUT / 'recording_device_log.txt').write_text('\n'.join(keep) + '\n', encoding='utf-8')
print('\n'.join(keep[-80:]))
print('--- files ---')
try:
    print(d.adb('shell', 'ls', '-la', '/sdcard/Music/Recordings').decode(errors='replace'))
except Exception as e:
    print('ls failed', e)
try:
    print(d.adb('shell', 'sh', '-c', 'for f in /sdcard/Music/Recordings/*.cue; do echo ===$f; cat "$f"; done').decode(errors='replace'))
except Exception as e:
    print('cue read failed', e)
try:
    print(d.adb('shell', 'content', 'query', '--uri', 'content://media/external/audio/media', '--projection', '_display_name:relative_path:duration:title', '--where', "_display_name LIKE 'QA%'").decode(errors='replace'))
except Exception as e:
    print('media query failed', e)
