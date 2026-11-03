import io, sys
path = sys.argv[1]
with io.open(path, 'r', encoding='utf-8', newline='') as f:
    text = f.read()
lines = text.split('\n')
start = next(i for i, l in enumerate(lines) if l.startswith('<<<<<<<'))
sep   = next(i for i, l in enumerate(lines) if l.startswith('=======') and i > start)
end   = next(i for i, l in enumerate(lines) if l.startswith('>>>>>>>') and i > sep)
mine  = lines[start + 1:sep]
theirs= lines[sep + 1:end]
merged = lines[:start] + mine + [''] + theirs + lines[end + 1:]
out = '\n'.join(merged)
with io.open(path, 'w', encoding='utf-8', newline='') as f:
    f.write(out)
print('removed %d marker lines, kept %d (mine) + %d (theirs) lines' % (3, len(mine), len(theirs)))
print('any marker left: %s' % any(l.startswith(('<<<<<<<', '=======', '>>>>>>>')) for l in merged))