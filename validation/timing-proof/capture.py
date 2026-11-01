"""Capture a radio stream and report what the stream itself carries.

Reads the raw stream for a fixed window and saves the bytes exactly as they
arrived, so that the audio can be decoded afterwards. Every occurrence of an
ICY StreamTitle is recorded together with the wall clock time at which it was
seen, which is the moment the station itself announced a new song.
"""
import json, pathlib, socket, ssl, sys, time, urllib.parse, datetime

ROOT = pathlib.Path(__file__).parent
MARK = b"StreamTitle='"


def open_stream(url, timeout=12, hops=0):
    parts = urllib.parse.urlsplit(url)
    host = parts.hostname
    port = parts.port or (443 if parts.scheme == 'https' else 80)
    path = parts.path or '/'
    if parts.query:
        path += '?' + parts.query
    raw = socket.create_connection((host, port), timeout=timeout)
    if parts.scheme == 'https':
        ctx = ssl.create_default_context()
        raw = ctx.wrap_socket(raw, server_hostname=host)
    request = ('GET %s HTTP/1.0\r\nHost: %s\r\nUser-Agent: RadioDroid2 timing proof validation\r\n'
               'Icy-MetaData: 1\r\nConnection: close\r\n\r\n' % (path, parts.netloc))
    raw.sendall(request.encode())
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
    # A station may answer with a redirect to the real mount.
    if status.startswith('HTTP/1') and ' 30' in status[:12] and hops < 3:
        location = headers.get('location', '')
        raw.close()
        if not location:
            return raw, rest, headers
        return open_stream(urllib.parse.urljoin(url, location), timeout, hops + 1)
    return raw, rest, headers


def capture(url, seconds=90, out_prefix='capture'):
    started = time.time()
    sock, rest, headers = open_stream(url)
    data = bytearray(rest)
    seen = []
    scan_from = 0
    tail = b''
    try:
        while time.time() - started < seconds:
            chunk = sock.recv(65536)
            if not chunk:
                break
            data += chunk
            window = tail + chunk
            index = 0
            while True:
                at = window.find(MARK, index)
                if at < 0:
                    break
                end = window.find(b"'", at + len(MARK))
                if end < 0:
                    break
                title = window[at + len(MARK):end].decode('utf-8', 'replace')
                seen.append({'at': round(time.time() - started, 3),
                             'at_epoch': round(time.time(), 3),
                             'title': title})
                index = end + 1
            tail = window[-64:]
    except Exception as exc:
        seen.append({'error': '%s: %s' % (type(exc).__name__, exc)})
    finally:
        try:
            sock.close()
        except Exception:
            pass
    stamp = datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    name = '%s-%s.mp3' % (out_prefix, stamp)
    (ROOT / name).write_bytes(bytes(data))
    result = {'url': url, 'captured_seconds': round(time.time() - started, 2),
              'bytes': len(data),
              'icy_metaint': headers.get('icy-metaint', ''),
              'icy_name': headers.get('icy-name', ''),
              'icy_description': headers.get('icy-description', ''),
              'server': headers.get('server', ''),
              'content_type': headers.get('content-type', ''),
              'titles': seen, 'audio_file': name}
    return result


def main():
    seconds = int(sys.argv[1]) if len(sys.argv) > 1 else 90
    prefix = sys.argv[2] if len(sys.argv) > 2 else 'capture'
    urls = sys.argv[3:]
    rows = []
    for url in urls:
        row = capture(url, seconds, prefix)
        rows.append(row)
        print(json.dumps({k: v for k, v in row.items() if k != 'titles'}, ensure_ascii=False))
        for t in row['titles']:
            print('   ', t)
    (ROOT / (prefix + '-result.json')).write_text(
        json.dumps(rows, ensure_ascii=False, indent=2), encoding='utf-8')


if __name__ == '__main__':
    main()
