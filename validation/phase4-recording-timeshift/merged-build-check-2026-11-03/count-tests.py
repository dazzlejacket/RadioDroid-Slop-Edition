import glob, io, os, sys, xml.etree.ElementTree as ET
root = sys.argv[1]
files = glob.glob(os.path.join(root, 'app', 'build', 'test-results', 'testFreeDebugUnitTest', '*.xml'))
tests = failures = errors = skipped = suites = 0
bad = []
for f in files:
    try:
        t = ET.parse(f).getroot()
    except Exception as e:
        bad.append((os.path.basename(f), str(e))); continue
    suites += 1
    tests += int(t.get('tests', 0)); failures += int(t.get('failures', 0))
    errors += int(t.get('errors', 0)); skipped += int(t.get('skipped', 0))
print('files %d suites %d tests %d failures %d errors %d skipped %d' % (len(files), suites, tests, failures, errors, skipped))
for n, e in bad: print('UNREADABLE', n, e)