import sys, time, re, datetime
from pathlib import Path
sys.path.insert(0, r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')
import device_lib as d

OUT = Path(r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')

def center(n):
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
    return (x1 + x2) // 2, (y1 + y2) // 2

def tap_id(rid, delay=1.0):
    for n in d.nodes():
        if n.get('resource-id', '').endswith(':id/' + rid):
            d.tap(*center(n), delay)
            return n
    raise RuntimeError('no id ' + rid + ' visible=' + str([(n.get('text'), n.get('resource-id')) for n in d.nodes() if n.get('text') or n.get('resource-id')][:50]))

def tap_text(text, delay=1.0, contains=False):
    n = d.find(text, contains=contains)
    if n is None:
        raise RuntimeError('no text ' + repr(text) + ' visible=' + str([(n.get('text'), n.get('resource-id')) for n in d.nodes() if n.get('text')][:50]))
    d.tap(*center(n), delay)
    return n

def set_number(rid, value):
    tap_id(rid, 0.5)
    d.adb('shell', 'input', 'keyevent', '123')
    for _ in range(4):
        d.adb('shell', 'input', 'keyevent', '67')
    d.adb('shell', 'input', 'text', value)
    time.sleep(0.3)

def top_activity():
    out = d.adb('shell', 'dumpsys', 'activity', 'activities').decode(errors='replace')
    for line in out.splitlines():
        if 'topResumedActivity' in line:
            return line.strip()
    return ''

def on_schedule_list():
    return any(n.get('resource-id', '').endswith(':id/buttonAddSchedule') for n in d.nodes())

# Clean up whatever dialog/picker is currently open.
for _ in range(4):
    if on_schedule_list():
        break
    d.back(); time.sleep(0.8)
if not on_schedule_list():
    d.start(); time.sleep(2.5)
    d.tap(70, 197, 1.2)
    tap_text('Scheduled recordings', 1.8)
    if not on_schedule_list():
        raise SystemExit('not on scheduled recordings screen')

now = datetime.datetime.now()
target = now + datetime.timedelta(minutes=2)
hour, minute = target.hour, target.minute
target_label = '%02d:%02d' % (hour, minute)
print('device local now', now.strftime('%H:%M:%S'), 'target', target_label)

tap_id('buttonAddSchedule', 1.5)
tap_id('spinnerStation', 1.0)
tap_text('QA Recording', 1.0)
set_number('editTextDuration', '1')
d.back()
time.sleep(0.6)
# Repeat: only once.
tap_id('spinnerRepeat', 1.0)
tap_text('Only once', 1.0)
# Time.
tap_id('buttonTime', 1.3)
toggle = d.find('Switch to text input mode for the time input.')
if toggle is not None:
    d.tap(*center(toggle), 1.0)
tap_id('input_hour', 0.4)
d.adb('shell', 'input', 'keyevent', '123')
for _ in range(3):
    d.adb('shell', 'input', 'keyevent', '67')
d.adb('shell', 'input', 'text', '%02d' % hour)
tap_id('input_minute', 0.4)
d.adb('shell', 'input', 'keyevent', '123')
for _ in range(3):
    d.adb('shell', 'input', 'keyevent', '67')
d.adb('shell', 'input', 'text', '%02d' % minute)
time.sleep(0.3)
d.back()
time.sleep(0.6)
tap_id('button1', 1.2)  # OK of the time picker
print('after time picker top:', top_activity())
print('time button now:', [(n.get('text'), n.get('bounds')) for n in d.nodes() if n.get('text') and ':' in (n.get('text') or '')][:5])
print(d.shot('sched-01-filled'))
# Save.
tap_id('button1', 1.5)  # SAVE of the schedule dialog
time.sleep(1.0)
print('after save top:', top_activity())
print('schedule texts:', [(n.get('text'), n.get('bounds')) for n in d.nodes() if n.get('text')][:20])
print(d.shot('sched-02-saved'))
alarms = d.adb('shell', 'dumpsys', 'alarm').decode(errors='replace')
for line in alarms.splitlines():
    if 'radiodroid2.qa' in line.lower() or 'ScheduleAlarmReceiver' in line:
        print('ALARM:', line.strip()[:300])

# Wait for the alarm to fire and the one-minute recording to complete.
fire_at = target.timestamp() if False else time.time()
# Compute seconds until target minute begins: derive from current device time.
fired = False
deadline = time.time() + 150
record_log_start = time.time()
while time.time() < deadline:
    logs = d.adb('logcat', '-d', '-v', 'brief').decode(errors='replace')
    if 'The schedule ' in logs and 'begins, the alarm came' in logs:
        fired = True
        break
    if 'ScheduleAlarm' in logs and ('begins' in logs or 'recording' in logs.lower()):
        fired = True
        break
    time.sleep(5)
print('fired=', fired, 'waited_s=', round(time.time() - record_log_start))
logs = d.adb('logcat', '-d', '-v', 'time').decode(errors='replace').splitlines()
keep = [l for l in logs if any(k in l for k in ['ScheduleAlarm', 'ScheduledRecording', 'list of the songs', 'new song'])]
(OUT / 'schedule_device_log.txt').write_text('\n'.join(keep) + '\n', encoding='utf-8')
print('\n'.join(keep[-30:]))
print(d.shot('sched-03-firing'))
# Wait for the one minute recording to finish and write the cue sheet.
if fired:
    time.sleep(70)
print(d.shot('sched-04-done'))
logs = d.adb('logcat', '-d', '-v', 'time').decode(errors='replace').splitlines()
keep = [l for l in logs if any(k in l for k in ['ScheduleAlarm', 'ScheduledRecording', 'list of the songs', 'new song'])]
(OUT / 'schedule_device_log.txt').write_text('\n'.join(keep) + '\n', encoding='utf-8')
print('\n'.join(keep[-20:]))
print('--- files ---')
print(d.adb('shell', 'ls', '-la', '/sdcard/Music/Recordings').decode(errors='replace'))
print(d.adb('shell', 'ls', '-la', '/sdcard/Documents/Recordings').decode(errors='replace'))
try:
    cue = d.adb('shell', 'cat /sdcard/Documents/Recordings/*17-*.cue.txt')
    text = cue.decode(errors='replace')
    print(text[-1500:])
    (OUT / 'recording_cue_sheet_final.txt').write_text(text, encoding='utf-8')
except Exception as e:
    print('cue read error', e)
print('schedule list texts:', [(n.get('text'), n.get('bounds')) for n in d.nodes() if n.get('text')][:20])
