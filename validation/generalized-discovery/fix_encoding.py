import re
p = r'''C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\GenericSongParser.java'''
with open(p, 'rb') as f:
    data = f.read()
fixed = re.sub(b'\xc3\x83\xc2(.)', lambda m: b'\xc3' + m.group(1), data)
with open(p, 'wb') as f:
    f.write(fixed)
print('changed bytes:', len(data) - len(fixed))
text = fixed.decode('utf-8')
print('remaining mojibake:', text.count('\u00c3'))
for line in text.splitlines():
    if any(ord(c) > 127 for c in line):
        print(line)