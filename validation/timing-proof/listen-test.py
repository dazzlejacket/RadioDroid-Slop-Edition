"""A listening test of one station: the stream and the platform that names its songs.

The script reads the audio of a station and asks the platform of the station at
the same time. Every event carries the wall clock time at which it happened, so
that the change of the title in the stream and the change of the title in the
platform can be put next to each other.

The result answers one question: how far apart are the two names of the same
song? When the distance is the same for every song, the platform of the station
can be lined up with the audio of the station, and the player can use the name
of the platform even when the stream itself says nothing. When the distance
changes from song to song, it cannot.

    python listen-test.py <stream> <platform kind> <platform url> <seconds> <prefix>
"""
import datetime
import json
import pathlib
import socket
import ssl
import sys
import threading
import time
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 timing proof validation'


def connect(url, timeout=12):
    parts = urllib.parse.urlsplit(url)
    host = parts.hostname
    port = parts.port or (443 if parts.scheme == 'https' else 80)
    path = parts.path or '/'
    if parts.query:
        path += '?' + parts.query
    raw = socket.create_connection((host, port), timeout=timeout)
    if parts.scheme == 'https':
        raw = ssl.create_default_context().wrap_socket(raw, server_hostname=host)
    raw.sendall(('GET %s HTTP/1.0\r\nHost: %s\r\nUser-Agent: %s\r\nIcy-MetaData: 1\r\n'
                  'Connection: close\r\n\r\n' % (path, parts.netloc, UA)).encode())
    buffer = b''
    while b'\r\n\r\n' not in buffer:
        chunk = raw.recv(4096)
        if not chunk:
            break
        buffer += chunk
    head, _, rest = buffer.partition(b'\r\n\r\n')
    headers = {}
    status = ''
    for index, line in enumerate(head.decode('latin-1').split('\r\n')):
        if index == 0:
            status = line
            continue
        if ':' in line:
            name, _, value = line.partition(':')
            headers[name.strip().lower()] = value.strip()
    if ' 30' in status[:12] and headers.get('location'):
        raw.close()
        return connect(urllib.parse.urljoin(url, headers['location']), timeout)
    return raw, rest, headers


def clean(text):
    """The same cleaning of the names that the app does."""
    import html
    text = html.unescape(text or '')
    text = text.replace('&#039;', "'").replace('&quot;', '"')
    text = text.strip().strip('"').strip("'").strip()
    return ' '.join(text.split()).lower()


def platform_worker(kind, url, stop, rows):
    while not stop.is_set():
        row = {'epoch': round(time.time(), 3)}
        try:
            request = urllib.request.Request(url, headers={'User-Agent': UA})
            with urllib.request.urlopen(request, timeout=8) as response:
                data = json.loads(response.read().decode('utf-8', 'replace'))
            if kind == 'icecast':
                sources = data.get('icestats', {}).get('source', [])
                if isinstance(sources, dict):
                    sources = [sources]
                row['entries'] = [{'title': s.get('title') or '',
                                   'listenurl': s.get('listenurl') or '',
                                   'updated': s.get('metadata_updated') or '',
                                   'started': s.get('stream_start') or ''}
                                  for s in sources]
            elif kind == 'azuracast':
                entry = data.get('now_playing') or {}
                song = entry.get('song') or {}
                row['entries'] = [{'title': song.get('text') or '',
                                   'artist': song.get('artist') or '',
                                   'exact_start': entry.get('played_at') or 0,
                                   'duration': entry.get('duration') or 0}]
                row['history'] = [{'title': (h.get('song') or {}).get('text') or '',
                                   'exact_start': h.get('played_at') or 0,
                                   'duration': h.get('duration') or 0}
                                  for h in (data.get('song_history') or [])]
            elif kind == 'somafm':
                row['entries'] = [{'title': '%s - %s' % (s.get('artist', ''), s.get('title', '')),
                                   'exact_start': int(s.get('date') or 0)}
                                  for s in (data.get('songs') or [])]
            elif kind == 'shoutcast':
                # The name of a SHOUTcast server sits in the stream that the
                # server advertises; it carries no time at all.
                advertised = data.get('streams') or []
                if isinstance(advertised, dict):
                    advertised = [advertised]
                row['entries'] = [{'title': item.get('songtitle') or '',
                                   'listenurl': item.get('streampath') or '',
                                   'exact_start': 0}
                                  for item in advertised]
            else:
                row['entries'] = []
        except Exception as exc:
            row['error'] = '%s: %s' % (type(exc).__name__, exc)
        rows.append(row)
        stop.wait(3.0)


def main():
    stream = sys.argv[1]
    kind = sys.argv[2]
    platform = sys.argv[3]
    seconds = int(sys.argv[4]) if len(sys.argv) > 4 else 600
    prefix = sys.argv[5] if len(sys.argv) > 5 else 'listen'

    platform_rows = []
    stop = threading.Event()
    worker = threading.Thread(target=platform_worker, args=(kind, platform, stop, platform_rows), daemon=True)
    worker.start()

    sock, rest, headers = connect(stream)
    print('stream: metaint=%s server=%s name=%s' % (
        headers.get('icy-metaint', '-'), headers.get('server', '-'),
        headers.get('icy-name', '-').encode('ascii', 'replace').decode('ascii')))
    data = bytearray(rest)
    titles = []
    mark = b"StreamTitle='"
    tail = b''
    started = time.time()
    try:
        while time.time() - started < seconds:
            chunk = sock.recv(65536)
            if not chunk:
                break
            data += chunk
            window = tail + chunk
            index = 0
            while True:
                at = window.find(mark, index)
                if at < 0:
                    break
                end = window.find(b"'", at + len(mark))
                if end < 0:
                    break
                title = window[at + len(mark):end].decode('utf-8', 'replace')
                titles.append({'at': round(time.time() - started, 3),
                               'epoch': round(time.time(), 3), 'title': title})
                index = end + 1
            tail = window[-64:]
    except Exception as exc:
        print('stream stopped:', type(exc).__name__, exc)
    finally:
        try:
            sock.close()
        except Exception:
            pass
        stop.set()
        worker.join(timeout=5)

    stamp = datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    audio = '%s-%s.mp3' % (prefix, stamp)
    (ROOT / audio).write_bytes(bytes(data))

    # The changes of the name in the platform, with the time of the change.
    changes = []
    previous = None
    for row in platform_rows:
        for entry in row.get('entries', []):
            title = clean(entry.get('title'))
            if not title or title == previous:
                continue
            previous = title
            changes.append({'epoch': row['epoch'], 'title': entry.get('title'),
                            'clean': title, 'exact_start': entry.get('exact_start', 0),
                            'listenurl': entry.get('listenurl', '')})
            break

    # The distance between the change in the stream and the change in the platform.
    inband = [t for t in titles if t['title'].strip()]
    pairs = []
    for title in inband:
        key = clean(title['title'])
        best = None
        for change in changes:
            if change['clean'] == key:
                best = change
                break
        if best is not None:
            pairs.append({'stream_epoch': title['epoch'], 'platform_epoch': best['epoch'],
                          'difference_s': round(title['epoch'] - best['epoch'], 3),
                          'title': title['title']})

    result = {'stream': stream, 'platform_kind': kind, 'platform': platform,
              'started_epoch': round(started, 3),
              'started_iso': datetime.datetime.fromtimestamp(started, datetime.timezone.utc).isoformat(),
              'captured_seconds': round(time.time() - started, 2),
              'bytes': len(data), 'headers': headers,
              'inband_titles': titles, 'platform_changes': changes, 'matched_pairs': pairs,
              'platform_polls': platform_rows, 'audio_file': audio}
    (ROOT / (prefix + '-listen.json')).write_text(json.dumps(result, ensure_ascii=False, indent=2),
                                                   encoding='utf-8')
    print('audio', audio, len(data), 'bytes')
    print('--- the names in the stream ---')
    for row in inband:
        print('  at %8.3f %s' % (row['at'], row['title'][:90]))
    print('--- the names of the platform ---')
    for row in changes:
        print('  epoch %s %s' % (row['epoch'], str(row['title'])[:90]))
    print('--- the distance between the two ---')
    for row in pairs:
        print('  %+9.3f s  %s' % (row['difference_s'], row['title'][:70]))
    if pairs:
        values = [row['difference_s'] for row in pairs]
        print('  min %+.3f max %+.3f spread %.3f s over %d songs'
              % (min(values), max(values), max(values) - min(values), len(values)))


if __name__ == '__main__':
    main()
