"""Finds a SHOUTcast station whose own statistics page names the song.

The app looks for the statistics of a SHOUTcast server at /statistics?json=1 on
the host of the stream. This script asks that address for every station of the
lists of the earlier sweep and writes down which servers answer with a name.

    python find-shoutcast.py
"""
import json
import pathlib
import socket
import ssl
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 timing proof validation'


def get(url, timeout=8, limit=20000):
    request = urllib.request.Request(url, headers={'User-Agent': UA})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return response.status, dict(response.headers), response.read(limit)
    except Exception as exc:
        return 'ERR', {'error': '%s: %s' % (type(exc).__name__, exc)}, b''


def origin_of(url):
    parts = urllib.parse.urlsplit(url)
    scheme = parts.scheme or 'https'
    netloc = parts.netloc
    return '%s://%s' % (scheme, netloc), parts.path


def main():
    stations = []
    for name in ['tagless-groove.json', 'tagless-electronic.json']:
        path = ROOT / name
        if not path.exists():
            continue
        rows = json.loads(path.read_text(encoding='utf-8'))
        for row in rows:
            if isinstance(row, dict) and row.get('url'):
                stations.append(row)

    seen = set()
    hits = []
    for row in stations:
        url = row['url']
        origin, path = origin_of(url)
        if origin in seen:
            continue
        seen.add(origin)
        stats_url = origin + '/statistics?json=1'
        status, headers, body = get(stats_url)
        if status != 200:
            continue
        text = body.decode('utf-8', 'replace')
        if not text.lstrip().startswith('{'):
            continue
        try:
            data = json.loads(text)
        except Exception:
            continue
        title = ''
        for key in ('currenttitle', 'song', 'title', 'current_song'):
            if isinstance(data, dict) and data.get(key):
                title = str(data[key])
                break
        server = headers.get('server', '')
        print('%-46s %-34s title=%r' % (origin, server[:34], title[:60]))
        hits.append({'origin': origin, 'server': server, 'title': title,
                     'listenurl': data.get('currentlistenurl', '') if isinstance(data, dict) else '',
                     'station': row.get('name', ''), 'url': url})
        with (ROOT / 'shoutcast-hits.json').open('w', encoding='utf-8') as handle:
            json.dump(hits, handle, ensure_ascii=False, indent=2)
    print('hits', len(hits))


if __name__ == '__main__':
    main()
