"""One run, one clock: the audio of a station and the platform that names its songs.

The script reads the stream and asks the platform at the same time. Every event
carries the wall clock time it happened, so that the changes of the platform,
the titles that the stream itself carries and the quiet places of the audio can
be put next to each other. The audio is saved for the energy analysis.
"""
import json, pathlib, socket, ssl, sys, threading, time, urllib.parse, urllib.request, datetime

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


def platform_worker(url, stop, rows):
    while not stop.is_set():
        epoch = time.time()
        row = {'epoch': round(epoch, 3),
               'iso': datetime.datetime.now(datetime.timezone.utc).isoformat()}
        try:
            request = urllib.request.Request(url, headers={'User-Agent': UA})
            with urllib.request.urlopen(request, timeout=8) as response:
                data = json.loads(response.read().decode('utf-8', 'replace'))
            sources = data.get('icestats', {}).get('source', [])
            if isinstance(sources, dict):
                sources = [sources]
            row['sources'] = [{'listenurl': s.get('listenurl', ''), 'title': s.get('title', ''),
                               'metadata_updated': s.get('metadata_updated', ''),
                               'stream_start': s.get('stream_start', '')} for s in sources]
            row['title'] = next((s.get('title', '') for s in sources if s.get('title')), '')
        except Exception as exc:
            row['error'] = '%s: %s' % (type(exc).__name__, exc)
        rows.append(row)
        stop.wait(3.0)


def main():
    stream = sys.argv[1]
    platform = sys.argv[2]
    seconds = int(sys.argv[3]) if len(sys.argv) > 3 else 600
    prefix = sys.argv[4] if len(sys.argv) > 4 else 'exp'

    platform_rows = []
    stop = threading.Event()
    worker = threading.Thread(target=platform_worker, args=(platform, stop, platform_rows), daemon=True)
    worker.start()

    sock, rest, headers = connect(stream)
    print('stream headers: metaint=%s server=%s name=%s' % (
        headers.get('icy-metaint', '-'), headers.get('server', '-'), headers.get('icy-name', '-')))
    data = bytearray(rest)
    titles = []
    seen = []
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
    result = {'stream': stream, 'platform': platform,
              'started_epoch': round(started, 3),
              'started_iso': datetime.datetime.fromtimestamp(started, datetime.timezone.utc).isoformat(),
              'captured_seconds': round(time.time() - started, 2),
              'bytes': len(data), 'headers': headers,
              'inband_titles': titles, 'platform_polls': platform_rows,
              'audio_file': audio}
    (ROOT / (prefix + '-experiment.json')).write_text(json.dumps(result, ensure_ascii=False, indent=2),
                                                      encoding='utf-8')
    print('audio', audio, len(data), 'bytes')
    print('--- in-band titles ---')
    for row in titles:
        if row['title'].strip():
            print('  at %8.3f epoch %s %s' % (row['at'], row['epoch'], row['title'][:90]))
    print('--- platform changes ---')
    previous = None
    for row in platform_rows:
        title = row.get('title', '')
        if title != previous:
            print('  epoch %s %s' % (row['epoch'], title[:90]))
            previous = title


if __name__ == '__main__':
    main()
