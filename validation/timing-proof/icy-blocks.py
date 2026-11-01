"""Look at the structure of the ICY metadata blocks of a stream.

A station that does not put a song title into the stream can still send
metadata blocks. When the block changes while the title stays empty, the
change is a signal from the audio itself: it sits at the exact place in the
byte stream where the song changed. The script writes down every block, so
that the changes can be compared with the changes of the platform.
"""
import json, pathlib, socket, ssl, sys, time, urllib.parse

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
    if ' 30' in status[:12] and headers.get('location') and headers['location'].count('/') > 2:
        raw.close()
        return connect(urllib.parse.urljoin(url, headers['location']), timeout)
    return raw, rest, headers


def main():
    url = sys.argv[1]
    seconds = int(sys.argv[2]) if len(sys.argv) > 2 else 240
    out = sys.argv[3] if len(sys.argv) > 3 else 'icy-blocks.json'
    sock, rest, headers = connect(url)
    metaint = int(headers.get('icy-metaint', '0') or 0)
    print('metaint', metaint, 'server', headers.get('server', ''), 'name', headers.get('icy-name', ''))
    if metaint <= 0:
        print('the stream sends no metadata blocks at all')
        return
    started = time.time()
    pending = bytearray(rest)
    blocks = []
    audio_bytes = 0
    previous = None
    try:
        while time.time() - started < seconds:
            chunk = sock.recv(65536)
            if not chunk:
                break
            pending += chunk
            while len(pending) >= metaint:
                audio_bytes += metaint
                pending = pending[metaint:]
                if not pending:
                    break
                length = pending[0]
                if len(pending) < length + 1:
                    break
                payload = pending[1:length + 1].decode('utf-8', 'replace')
                pending = pending[length + 1:]
                blocks.append({'at': round(time.time() - started, 3),
                               'at_epoch': round(time.time(), 3),
                               'length': length, 'payload': payload[:400],
                               'changed': payload != previous})
                previous = payload
    except Exception as exc:
        print('stopped:', type(exc).__name__, exc)
    finally:
        try:
            sock.close()
        except Exception:
            pass
    (ROOT / out).write_text(json.dumps({'url': url, 'metaint': metaint, 'blocks': blocks},
                                       ensure_ascii=False, indent=2), encoding='utf-8')
    distinct = []
    for block in blocks:
        if not distinct or distinct[-1]['payload'] != block['payload']:
            distinct.append(block)
    print('blocks', len(blocks), 'distinct runs', len(distinct))
    for block in distinct[:40]:
        print('  at %8.3f len=%-4d %s' % (block['at'], block['length'], block['payload'][:120]))


if __name__ == '__main__':
    main()
