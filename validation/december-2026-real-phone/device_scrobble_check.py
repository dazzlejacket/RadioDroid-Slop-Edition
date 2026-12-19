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

put("lastfm_enabled", True, "boolean")
put("lastfm_username", "qa_user")
put("lastfm_session_key", "qa_session_key")
put("lastfm_api_secret", "qa_secret")
put("last_fm_api_key", "qa_api_key")
put("lastfm_minimum_listening_seconds", 5, "int")
put("lastfm_api_base_debug", "http://127.0.0.1:8099/2.0/")
put("listenbrainz_enabled", True, "boolean")
put("listenbrainz_token", "qa_token")
put("listenbrainz_username", "qa_user")
put("listenbrainz_minimum_listening_seconds", 5, "int")
put("listenbrainz_api_base_debug", "http://127.0.0.1:8099/1/")
put("theme_name", "light")
# Remove custom metadata config from the other station just in case.
for child in list(root):
    if child.get("name") == "station_metadata_config_qa-custom":
        root.remove(child)
d.write_prefs(b'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n' + d.ET.tostring(root, encoding="utf-8"))
time.sleep(0.5)

log_path = Path(r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone\qa_server_requests.jsonl')
before = len(log_path.read_text(encoding='utf-8').splitlines()) if log_path.exists() else 0
d.adb('logcat', '-c')
d.tap_text('Favorites')
time.sleep(2)
print(d.shot('scrobble-favorites'))
d.tap_text('QA Recording')
time.sleep(65)
print(d.shot('scrobble-playing'))
text = log_path.read_text(encoding='utf-8').splitlines() if log_path.exists() else []
new = [json.loads(line) for line in text[before:]]
print('NEW REQUESTS', len(new))
for entry in new:
    summary = {k: v for k, v in entry.items() if k != 'body'}
    if 'body' in entry:
        try:
            payload = json.loads(entry['body'])
            summary['payload_type'] = payload.get('listen_type')
            summary['payload'] = payload.get('payload')
        except Exception:
            summary['body'] = entry['body'][:300]
    if 'params' in entry:
        summary['params'] = {k: v for k, v in entry['params'].items() if k not in ('api_sig', 'sk')}
    print(summary)
lines = d.adb('logcat', '-d', '-v', 'brief').decode(errors='replace').splitlines()
keep = [l for l in lines if any(k in l for k in ['DIAG what=metadata', 'scrobble', 'Scrobble', 'ListenBrainz', 'Last.fm', 'MEDIASESSION'])]
print('\n'.join(keep[-80:]))
