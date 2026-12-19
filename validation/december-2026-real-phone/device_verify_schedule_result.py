import sys, time, re
from pathlib import Path
sys.path.insert(0, r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')
import device_lib as d

OUT = Path(r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')
cue = d.adb('shell', 'cat /sdcard/Documents/Recordings/*18-00.mp3.cue.txt').decode(errors='replace')
print(cue)
(OUT / 'recording_cue_sheet_final.txt').write_text(cue, encoding='utf-8')
# Also write only the successful schedule run lines to the evidence log.
logs = d.adb('logcat', '-d', '-v', 'time').decode(errors='replace').splitlines()
keep = [l for l in logs if ('18:00:' in l or '18:01:' in l) and any(k in l for k in ['ScheduleAlarm', 'ScheduledRecording', 'ActivityManager'])]
(OUT / 'schedule_device_log.txt').write_text('\n'.join(keep) + '\n', encoding='utf-8')
# Refresh the schedule screen.
d.restart(); time.sleep(2.5)
d.tap(70, 197, 1.2)
n = d.find('Scheduled recordings')
x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
d.tap((x1 + x2) // 2, (y1 + y2) // 2, 1.8)
print('schedule after restart:', [(x.get('text'), x.get('bounds')) for x in d.nodes() if x.get('text')][:20])
print(d.shot('sched-05-after-restart'))
# Open the player recordings tab and the newest timeline.
d.tap(540, 2110, 1.5)
time.sleep(1.5)
n = d.find('Recordings')
if n is not None:
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
    d.tap((x1 + x2) // 2, (y1 + y2) // 2, 1.5)
print('recordings tab:', [(x.get('text'), x.get('bounds')) for x in d.nodes() if x.get('text')][:20])
row = d.find('18-00', contains=True)
print('row 18-00:', row.get('text') if row is not None else None)
if row is not None:
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', row.get('bounds')))
    d.tap((x1 + x2) // 2, (y1 + y2) // 2, 2.0)
    print(d.shot('rec-07-timeline-final'))
    print('timeline:', [(x.get('text'), x.get('content-desc')) for x in d.nodes() if x.get('text') or x.get('content-desc')][:40])
