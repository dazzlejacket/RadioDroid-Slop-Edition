import sys, time, re, hashlib
sys.path.insert(0, r'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\validation\december-2026-real-phone')
import device_lib as d

# Stop the QA app; leave the original package untouched.
d.stop()
time.sleep(1)

def run_shell(command):
    return d.adb('shell', command).decode(errors='replace')

def delete_media(collection, where):
    cmd = 'content delete --uri %s --where "%s"' % (collection, where)
    try:
        out = run_shell(cmd)
        print('delete', collection, out.strip())
    except Exception as e:
        print('delete failed', collection, e)

for collection in ['content://media/external/audio/media', 'content://media/external/file']:
    delete_media(collection, "_display_name LIKE 'QA Recording___2026-12-19_%'")
    delete_media(collection, "_display_name LIKE 'radiodroid_qa_cue_test%'")

# Delete our QA recording / cue files from shared storage; never touch other files.
for folder in ['/sdcard/Music/Recordings', '/sdcard/Documents/Recordings']:
    try:
        names = [n for n in run_shell('ls ' + folder).split() if n.startswith('QA Recording___2026-12-19_') or n.startswith('qa_test') or n.startswith('radiodroid_qa_cue_test')]
    except Exception:
        names = []
    for name in names:
        print('rm', folder + '/' + name, run_shell('rm -f "' + folder + '/' + name + '"').strip())
    try:
        remaining = run_shell('ls -A ' + folder).strip()
        print('remaining', folder, repr(remaining))
        if not remaining and folder == '/sdcard/Documents/Recordings':
            print('rmdir', folder, run_shell('rmdir ' + folder).strip())
    except Exception as e:
        print('list failed', folder, e)

# Go to the home screen; the app stays stopped.
d.adb('shell', 'input', 'keyevent', '3')
time.sleep(1)
print('qa pid:', run_shell('pidof net.programmierecke.radiodroid2.qa').strip())
print('reverse:', d.adb('reverse', '--list').decode(errors='replace').strip())
print('wm size:', run_shell('wm size').strip())
print('wm density:', run_shell('wm density').strip())

# Verify the user's original package was not modified.
for rel in ['shared_prefs/net.programmierecke.radiodroid2_preferences.xml',
            'shared_prefs/metadata_source_bindings.xml',
            'databases/radio_droid_database']:
    b = d.adb('exec-out', 'run-as', 'net.programmierecke.radiodroid2', 'cat', rel)
    print('original', rel, len(b), hashlib.sha256(b).hexdigest())
