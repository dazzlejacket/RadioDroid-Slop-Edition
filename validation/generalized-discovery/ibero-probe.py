"""Measure the three Ibero 90.9 metadata sources against one clock.

The question is not "does a page name a song" but "does the name belong to the
stream that is playing". So the probe watches four things at the same time:

  1. the station's own feed   (ibero909.fm, admin-ajax action=get_radio_playlist)
  2. a third-party history    (myradioenvivo.mx/ibero-90-9/listas)
  3. the broadcasting platform(noasrv.caster.fm:10182, Icecast status)
  4. the audio of the mounts  (/live and /autodj, captured at the same time)

Everything is written with the epoch of the moment of the observation, so the
sources can be put next to each other afterwards.

    python ibero-probe.py [seconds]
"""
import datetime
import html
import json
import pathlib
import re
import socket
import ssl
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 generalized discovery validation'

IBERO_AJAX = 'https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist'
MYRADIO_PAGE = 'https://myradioenvivo.mx/ibero-90-9/listas'
ICECAST = 'http://noasrv.caster.fm:10182/status-json.xsl'
ICECAST_2 = 'http://shaincast.caster.fm:20866/status-json.xsl'
LIVE_MOUNT = 'http://noasrv.caster.fm:10182/live'
AUTODJ_MOUNT = 'http://noasrv.caster.fm:10182/autodj'


def fetch(url, timeout=15):
    request = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return response.read()


def parse_ibero(raw):
    """The station's own feed: newest first, with the time of the song."""
    data = json.loads(raw.decode('utf-8', 'replace'))
    rows = data.get('data') or []
    out = []
    for entry in rows:
        out.append({'song': (entry.get('cancion') or '').strip(),
                    'artist': (entry.get('artista') or '').strip(),
                    'fecha': entry.get('fecha') or ''})
    return out


def parse_myradio(raw):
    """The third-party page: schema.org BroadcastEvent blocks with a startDate."""
    text = raw.decode('utf-8', 'replace')
    out = []
    # Each played row carries an itemprop="startDate" and the names of the song
    # and of the artist.
    for block in re.findall(r'(?s)<div[^>]*itemscope[^>]*>.*?</div>\s*</div>', text)[:40]:
        start = re.search(r'itemprop="startDate"[^>]*content="([^"]+)"', block)
        if not start:
            start = re.search(r'content="([^"]+)"[^>]*itemprop="startDate"', block)
        if not start:
            continue
        names = re.findall(r'itemprop="name"[^>]*>(.*?)</span>', block, re.S)
        names = [html.unescape(re.sub(r'<[^>]+>', '', n)).strip() for n in names]
        live = 'LIVE' in block.upper()
        out.append({'start': start.group(1), 'names': [n for n in names if n], 'live': live})
    # The cache stamp of the page says how fresh the page itself is.
    cache = re.search(r'data-cache="(\d+)"', text)
    stamp = re.search(r'data-d="([^"]+)"', text)
    return {'rows': out,
            'page_cache': cache.group(1) if cache else '',
            'page_stamp': stamp.group(1) if stamp else ''}


def parse_icecast(raw):
    data = json.loads(raw.decode('utf-8', 'replace'))
    sources = (data.get('icestats') or {}).get('source') or []
    if isinstance(sources, dict):
        sources = [sources]
    return [{'mount': s.get('listenurl') or s.get('mountname') or '',
             'title': s.get('title') or '',
             'updated': s.get('metadata_updated') or '',
             'listeners': s.get('listeners'),
             'started': s.get('stream_start') or ''} for s in sources]


def poll(name, url, parser, rows, stop, every):
    while not stop.is_set():
        row = {'source': name, 'epoch': round(time.time(), 3)}
        try:
            raw = fetch(url)
            row['body'] = parser(raw)
        except Exception as exc:
            row['error'] = '%s: %s' % (type(exc).__name__, exc)
        rows.append(row)
        stop.wait(every)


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
    return raw, rest, headers, status


def capture(url, seconds, out_prefix, stop):
    """Read a mount: the audio, the in-band title and the moment of every change."""
    sock, rest, headers, status = connect(url)
    data = bytearray(rest)
    titles = []
    mark = b"StreamTitle='"
    tail = b''
    metaint = int(headers.get('icy-metaint') or 0)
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
    name = '%s-%s.mp3' % (out_prefix, datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ'))
    (ROOT / name).write_bytes(bytes(data))
    return {'url': url, 'status': status, 'headers': headers, 'metaint': metaint,
            'captured_s': round(time.time() - started, 2), 'bytes': len(data),
            'titles': titles, 'audio_file': name}


def main():
    seconds = int(sys.argv[1]) if len(sys.argv) > 1 else 900
    ibero_rows, myradio_rows, icecast_rows, icecast2_rows = [], [], [], []
    stop = threading.Event()

    workers = [
        threading.Thread(target=poll, args=('ibero-own', IBERO_AJAX, parse_ibero, ibero_rows, stop, 5), daemon=True),
        threading.Thread(target=poll, args=('myradioenvivo', MYRADIO_PAGE, parse_myradio, myradio_rows, stop, 20), daemon=True),
        threading.Thread(target=poll, args=('icecast', ICECAST, parse_icecast, icecast_rows, stop, 5), daemon=True),
        threading.Thread(target=poll, args=('icecast-2', ICECAST_2, parse_icecast, icecast2_rows, stop, 15), daemon=True),
    ]
    for worker in workers:
        worker.start()

    audio = {}
    audio['live'] = capture(LIVE_MOUNT, seconds, 'ibero-live', stop)
    audio['autodj'] = capture(AUTODJ_MOUNT, seconds, 'ibero-autodj', stop)
    stop.set()
    for worker in workers:
        worker.join(timeout=5)

    result = {
        'started_epoch': round(time.time() - seconds, 3),
        'started_iso': datetime.datetime.now(datetime.timezone.utc).isoformat(),
        'seconds': seconds,
        'ibero_own': ibero_rows,
        'myradioenvivo': myradio_rows,
        'icecast': icecast_rows,
        'icecast_second_host': icecast2_rows,
        'audio': audio,
    }
    (ROOT / 'ibero-probe.json').write_text(json.dumps(result, ensure_ascii=False, indent=2),
                                           encoding='utf-8')
    print('ibero_own polls', len(ibero_rows))
    print('myradioenvivo polls', len(myradio_rows))
    print('icecast polls', len(icecast_rows))
    print('live titles', len([t for t in audio['live']['titles'] if t.get('title')]))
    print('autodj titles', len([t for t in audio['autodj']['titles'] if t.get('title')]))
    print('live bytes', audio['live']['bytes'], 'autodj bytes', audio['autodj']['bytes'])
    print('live metaint', audio['live']['metaint'], 'autodj metaint', audio['autodj']['metaint'])


if __name__ == '__main__':
    main()
