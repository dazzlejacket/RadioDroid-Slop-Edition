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
    raise RuntimeError('no id ' + rid)

def tap_text(text, delay=1.0, contains=False):
    n = d.find(text, contains=contains)
    if n is None:
        raise RuntimeError('no text ' + repr(text) + '; visible=' + str([(n.get('text'), n.get('resource-id'), n.get('bounds')) for n in d.nodes() if n.get('text')][:50]))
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
tap_id('buttonAddSchedule', delay=1.5)
tap_id('spinnerStation', delay=1.2)
tap_text('QA Recording', delay=1.2)
tap_id('editTextDuration', delay=0.6)
d.adb('shell', 'input', 'keyevent', '123')
for _ in range(4):
    d.adb('shell', 'input', 'keyevent', '67')
d.adb('shell', 'input', 'text', '1')
time.sleep(0.5)
d.back()
time.sleep(0.8)
found = d.find('Record now')
if found is None:
    d.adb('shell', 'input', 'swipe', '540', '1700', '540', '700', '500')
    time.sleep(0.8)
    found = d.find('Record now')
x1, y1, x2, y2 = map(int, re.findall(r'\d+', found.get('bounds')))
d.tap((x1 + x2) / 2, (y1 + y2) / 2, 2.5)
started = time.time()
d.back()
time.sleep(1)
print(d.shot('rec2-01-started'))
time.sleep(42)
print(d.shot('rec2-02-running'))
time.sleep(25)
print(d.shot('rec2-03-done'))
logs = d.adb('logcat', '-d', '-v', 'time').decode(errors='replace').splitlines()
keep = [l for l in logs if any(k in l for k in ['ScheduledRecording', 'RecordingTimeline', 'RecordingStorage', 'new song', 'list of the songs', 'Timeline'])]
(OUT / 'recording_device_log.txt').write_text('\n'.join(keep) + '\n', encoding='utf-8')
print('\n'.join(keep[-50:]))
print('--- files ---')
print(d.adb('shell', 'ls', '-la', '/sdcard/Music/Recordings').decode(errors='replace'))
print(d.adb('shell', 'ls', '-la', '/sdcard/Documents/Recordings').decode(errors='replace'))
# Read the newest cue file from Documents/Recordings.
listing = d.adb('shell', 'ls', '/sdcard/Documents/Recordings').decode(errors='replace').split()
cues = sorted([f for f in listing if f.endswith('.cue')])
print('CUES', cues)
if cues:
    cue = d.adb('shell', 'cat', '/sdcard/Documents/Recordings/' + cues[-1])
    print(cue.decode(errors='replace'))
    (OUT / 'recording_cue_sheet.txt').write_bytes(cue)
listing2 = d.adb('shell', 'ls', '/sdcard/Music/Recordings').decode(errors='replace').split()
recordings = sorted([f for f in listing2 if f.endswith('.mp3')])
# Open the player's recordings page and the recording timeline.
try:
    d.tap(540, 2110, 1.5)
    time.sleep(1.5)
    print('full player texts:', [(n.get('text'), n.get('bounds')) for n in d.nodes() if n.get('text')][:30])
    tap_text('Recordings', delay=1.5)
    print(d.shot('rec2-04-recordings-tab'))
    print('recordings texts:', [(n.get('text'), n.get('bounds')) for n in d.nodes() if n.get('text')][:40])
    newest_base = recordings[-1][:-4] if recordings else None
    n = d.find('QA Recording', contains=True) if newest_base else None
    print('recording row found:', n is not None)
    if n is not None:
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        d.tap((x1 + x2) / 2, (y1 + y2) / 2, 2.0)
        print(d.shot('rec2-05-timeline'))
        print('timeline texts:', [(n.get('text'), n.get('content-desc')) for n in d.nodes() if n.get('text') or n.get('content-desc')][:40])
except Exception as e:
    print('timeline UI error:', repr(e))
