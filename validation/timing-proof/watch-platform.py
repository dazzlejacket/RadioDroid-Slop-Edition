"""Watch the platform of a station and write down every change of the song.

The poll interval is the resolution of the measurement: a change is known to
have happened between two polls. The result is the timeline of the platform
against the wall clock, which can be compared with the song boundaries that
are found in the audio itself.
"""
import json, pathlib, sys, time, urllib.request, datetime

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 timing proof validation'


def read(url):
    request = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(request, timeout=8) as response:
        return json.loads(response.read().decode('utf-8', 'replace'))


def main():
    url = sys.argv[1]
    seconds = int(sys.argv[2]) if len(sys.argv) > 2 else 400
    interval = float(sys.argv[3]) if len(sys.argv) > 3 else 4.0
    out = sys.argv[4] if len(sys.argv) > 4 else 'watch.json'
    rows = []
    started = time.time()
    previous = None
    while time.time() - started < seconds:
        epoch = time.time()
        row = {'epoch': round(epoch, 3), 'iso': datetime.datetime.now(datetime.timezone.utc).isoformat()}
        try:
            data = read(url)
            sources = data.get('icestats', {}).get('source', [])
            if isinstance(sources, dict):
                sources = [sources]
            titles = [s.get('title', '') for s in sources if s.get('title')]
            row['titles'] = titles
            row['metadata_updated'] = [s.get('metadata_updated', '') for s in sources]
            row['title'] = titles[0] if titles else ''
            row['changed'] = previous is not None and row['title'] != previous
            previous = row['title']
        except Exception as exc:
            row['error'] = '%s: %s' % (type(exc).__name__, exc)
        rows.append(row)
        time.sleep(max(0.5, interval))
    (ROOT / out).write_text(json.dumps(rows, ensure_ascii=False, indent=2), encoding='utf-8')
    print('polls', len(rows))
    previous = None
    for row in rows:
        if row.get('title') != previous:
            print(' ', row['iso'], row.get('title', '')[:80], 'changed=', row.get('changed'))
            previous = row.get('title')


if __name__ == '__main__':
    main()
