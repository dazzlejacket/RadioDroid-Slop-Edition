"""Watch the Ibero sources and both mounts of the stream at the same time.

The question of this measurement is whether the names of the outside sources
belong to the mount that the app listens to. So the two mounts are read at
the same time, and the sources are asked at the same time, and every answer
carries the moment at which it was given.

The audio of the two mounts is written to a file, so that the two can be put
next to each other afterwards and told apart.

    python ibero-parallel.py [seconds]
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
UA = 'RadioDroid2 generalized discovery validation'
IBERO_AJAX = 'https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist'
MYRADIO_PAGE = 'https://myradioenvivo.mx/ibero-90-9/listas'
ICECAST = 'http://noasrv.caster.fm:10182/status-json.xsl'
LIVE_MOUNT = 'http://noasrv.caster.fm:10182/live'
AUTODJ_MOUNT = 'http://noasrv.caster.fm:10182/autodj'


def fetch(url, timeout=15):
    request = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return response.read().decode('utf-8', 'replace')


def parse_ibero(text):
    data = json.loads(text)
    rows = []
    for entry in (data.get('data') or [])[:25]:
        rows.append({'song': (entry.get('cancion') or '').strip(),
                     'artist': (entry.get('artista') or '').strip(),
                     'raw': entry.get('fecha') or ''})
    return rows


def parse_myradio(text):
    import re
    rows = []
    parts = text.split('itemprop="track"')
    for part in parts[1:40]:
        start = re.search(r'itemprop="startDate"[^>]*content="([^"]+)"', part)
        if not start:
            continue
        names = re.findall(r'itemprop="name"[^>]*>(.*?)</span>', part, re.S)
        artists = re.findall(r'itemprop="byArtist"[^>]*>(.*?)</span>', part, re.S)
        clean = lambda value: ' '.join(re.sub(r'<[^>]+>', '', value).split()).strip()
        rows.append({'raw': start.group(1),
                     'song': clean(names[0]) if names else '',
                     'artist': clean(artists[0]) if artists else '',
                     'live': 'live-link' in part[:400]})
    return rows


def parse_icecast(text):
    data = json.loads(text)
    sources = (data.get('icestats') or {}).get('source') or []
    if isinstance(sources, dict):
        sources = [sources]
    return [{'mount': s.get('listenurl') or '', 'title': s.get('title') or '',
             'updated': s.get('metadata_updated') or '', 'listeners': s.get('listeners')}
            for s in sources]


def poll(name, url, parser, rows, stop, every):
    while not stop.is_set():
        row = {'source': name, 'epoch': round(time.time(), 3)}
        try:
            row['body'] = parser(fetch(url))
        except Exception as exc:
            row['error'] = '%s: %s' % (type(exc).__name__, exc)
        rows.append(row)
        stop.wait(every)


def connect(url, timeout=12):
    parts = urllib.parse.urlsplit(url)
    host = parts.hostname
    port = parts.port or (443 if parts.scheme == 'https' else 80)
    path = parts.path or '/'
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
    for index, line in enumerate(head.decode('latin-1').split('\r\n')):
        if index == 0 or ':' not in line:
            continue
        name, _, value = line.partition(':')
        headers[name.strip().lower()] = value.strip()
    return raw, rest, headers


def capture(url, seconds, prefix, stop, result):
    try:
        sock, rest, headers = connect(url)
    except Exception as exc:
        result['error'] = '%s: %s' % (type(exc).__name__, exc)
        return
    data = bytearray(rest)
    titles = []
    mark = b"StreamTitle='"
    tail = b''
    started = time.time()
    try:
        while time.time() - started < seconds and not stop.is_set():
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
                titles.append({'epoch': round(time.time(), 3),
                               'at_s': round(time.time() - started, 3),
                               'title': window[at + len(mark):end].decode('utf-8', 'replace')})
                index = end + 1
            tail = window[-64:]
    except Exception as exc:
        titles.append({'error': '%s: %s' % (type(exc).__name__, exc)})
    finally:
        try:
            sock.close()
        except Exception:
            pass
    stamp = datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    name = '%s-%s.mp3' % (prefix, stamp)
    (ROOT / name).write_bytes(bytes(data))
    result.update({'url': url, 'headers': headers, 'captured_s': round(time.time() - started, 2),
                   'bytes': len(data), 'titles': titles, 'audio_file': name,
                   'started_epoch': round(started, 3)})


def main():
    seconds = int(sys.argv[1]) if len(sys.argv) > 1 else 540
    ibero_rows, myradio_rows, icecast_rows = [], [], []
    stop = threading.Event()
    workers = [
        threading.Thread(target=poll, args=('ibero-own', IBERO_AJAX, parse_ibero, ibero_rows, stop, 5), daemon=True),
        threading.Thread(target=poll, args=('myradioenvivo', MYRADIO_PAGE, parse_myradio, myradio_rows, stop, 20), daemon=True),
        threading.Thread(target=poll, args=('icecast', ICECAST, parse_icecast, icecast_rows, stop, 5), daemon=True),
    ]
    for worker in workers:
        worker.start()

    live_result, autodj_result = {}, {}
    captures = [
        threading.Thread(target=capture, args=(LIVE_MOUNT, seconds, 'ibero-live', stop, live_result), daemon=True),
        threading.Thread(target=capture, args=(AUTODJ_MOUNT, seconds, 'ibero-autodj', stop, autodj_result), daemon=True),
    ]
    for thread in captures:
        thread.start()
    for thread in captures:
        thread.join(timeout=seconds + 60)
    stop.set()
    for worker in workers:
        worker.join(timeout=5)

    result = {'seconds': seconds,
              'started_iso': datetime.datetime.now(datetime.timezone.utc).isoformat(),
              'ibero_own': ibero_rows, 'myradioenvivo': myradio_rows, 'icecast': icecast_rows,
              'live': live_result, 'autodj': autodj_result}
    (ROOT / 'ibero-parallel.json').write_text(json.dumps(result, ensure_ascii=False, indent=2),
                                              encoding='utf-8')
    print('ibero polls', len(ibero_rows), 'myradio polls', len(myradio_rows),
          'icecast polls', len(icecast_rows))
    print('live bytes', live_result.get('bytes'), 'titles', len(live_result.get('titles', [])))
    print('autodj bytes', autodj_result.get('bytes'), 'titles', len(autodj_result.get('titles', [])))


if __name__ == '__main__':
    main()
