import sys, time, json
sys.path.insert(0, r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')
import device_lib as d

root = d.ET.fromstring(d.read_prefs())
for c in root:
    if c.get('name') == 'favourites':
        arr = json.loads(c.text)
        for s in arr:
            if s.get('stationuuid') == 'qa-legacy':
                s['DeletedOnServer'] = '1'
        c.text = json.dumps(arr)
        print('set legacy DeletedOnServer=1; count', len(arr))
payload = b'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n' + d.ET.tostring(root, encoding='utf-8')
d.write_prefs(payload)
time.sleep(1)
d.tap(270, 2330)
time.sleep(2)
print(d.shot('legacy-before-refresh'))
d.adb('logcat', '-c')
d.adb('shell', 'input', 'swipe', '540', '700', '540', '1650', '600')
time.sleep(12)
print(d.shot('legacy-after-refresh'))
logs = d.adb('logcat', '-d', '-v', 'brief').decode(errors='replace').splitlines()
print('\n'.join(l for l in logs if any(k in l for k in ['SavedStation', 'Download', 'refresh', 'Refresh', 'Found items', 'error_list', 'legacy', 'RadioBrowser']))[-3000:])
root = d.ET.fromstring(d.read_prefs())
for c in root:
    if c.get('name') == 'favourites':
        arr = json.loads(c.text)
        print('legacy pref now:', [s for s in arr if s.get('stationuuid') == 'qa-legacy'])
