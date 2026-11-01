"""The two questions that the phase had to answer.

1. Melodia: does the stream of the station name its songs, and does the feed
   of the service say when a song started? Without a name in the stream the
   timing of the feed cannot be lined up with the audio.
2. Infomaniak: can the station be found from the address of its stream,
   without guessing the numbers of the stations?
"""
import json, pathlib, socket, ssl, sys, time, urllib.parse, urllib.request

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 timing proof validation'


def fetch(url, timeout=10):
    row = {'url': url, 'at': time.time()}
    try:
        request = urllib.request.Request(url, headers={'User-Agent': UA})
        with urllib.request.urlopen(request, timeout=timeout) as response:
            row['status'] = response.status
            row['type'] = response.headers.get_content_type()
            row['icy_metaint'] = response.headers.get('icy-metaint', '')
            row['icy_name'] = response.headers.get('icy-name', '')
            row['server'] = response.headers.get('server', '')
            data = response.read(300000)
            row['body'] = data.decode('utf-8', 'replace')
    except Exception as exc:
        row['error'] = '%s: %s' % (type(exc).__name__, exc)
    return row


def icy_titles(url, seconds=150):
    """Reads the stream and writes down every name it carries."""
    parts = urllib.parse.urlsplit(url)
    host = parts.hostname
    port = parts.port or (443 if parts.scheme == 'https' else 80)
    path = parts.path or '/'
    if parts.query:
        path += '?' + parts.query
    raw = socket.create_connection((host, port), timeout=12)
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
    head, _, body = buffer.partition(b'\r\n\r\n')
    headers = {}
    for line in head.decode('latin-1').split('\r\n')[1:]:
        if ':' in line:
            name, _, value = line.partition(':')
            headers[name.strip().lower()] = value.strip()
    titles = []
    started = time.time()
    mark = b"StreamTitle='"
    tail = b''
    try:
        while time.time() - started < seconds:
            chunk = raw.recv(65536)
            if not chunk:
                break
            window = tail + chunk
            index = 0
            while True:
                at = window.find(mark, index)
                if at < 0:
                    break
                end = window.find(b"'", at + len(mark))
                if end < 0:
                    break
                titles.append({'at': round(time.time() - started, 3),
                               'epoch': round(time.time(), 3),
                               'title': window[at + len(mark):end].decode('utf-8', 'replace')})
                index = end + 1
            tail = window[-64:]
    except Exception as exc:
        titles.append({'error': '%s: %s' % (type(exc).__name__, exc)})
    finally:
        try:
            raw.close()
        except Exception:
            pass
    return {'headers': headers, 'titles': titles}


def main():
    out = {}

    print('=== 1. the feed of Melodia ===')
    feed = fetch('https://api.instant.audio/data/playlist/11/melodia')
    out['melodia_feed'] = feed
    body = feed.get('body', '')
    try:
        data = json.loads(body)
        out['melodia_feed_parsed'] = data
        print('status', feed.get('status'), 'type', feed.get('type'))
        print(json.dumps(data, ensure_ascii=False)[:1800])
    except Exception as exc:
        print('not json:', exc, body[:600])

    print()
    print('=== 2. the HLS manifest of Melodia ===')
    master = fetch('https://r90.letio.com/io/?gs=7000&type=master.m3u8')
    out['melodia_master'] = master
    print(master.get('body', '')[:900])
    child = None
    for line in master.get('body', '').splitlines():
        if line.strip() and not line.startswith('#'):
            child = urllib.parse.urljoin('https://r90.letio.com/io/?gs=7000&type=master.m3u8', line.strip())
            break
    if child:
        media = fetch(child)
        out['melodia_media'] = media
        print('--- child manifest', child)
        print(media.get('body', '')[:900])
        print('has programme date time:',
              'EXT-X-PROGRAM-DATE-TIME' in media.get('body', ''))

    print()
    print('=== 3. the Shoutcast proxy of Melodia ===')
    proxy = fetch('https://c60.letio.com/ShoutcastProxy.ashx?ids=7000', timeout=15)
    print('status', proxy.get('status'), 'type', proxy.get('type'),
          'icy-metaint', proxy.get('icy_metaint'), 'server', proxy.get('server'))
    out['melodia_proxy_headers'] = {k: v for k, v in proxy.items() if k != 'body'}
    names = icy_titles('https://c60.letio.com/ShoutcastProxy.ashx?ids=7000', seconds=150)
    out['melodia_proxy_titles'] = names
    print('icy name:', names['headers'].get('icy-name'),
          'metaint:', names['headers'].get('icy-metaint'))
    for row in names['titles'][:30]:
        print('   ', row)

    print()
    print('=== 4. Infomaniak ===')
    probes = [
        'https://metadata.infomaniak.com/api/radio/1/metadata',
        'https://metadata.infomaniak.com/',
        'https://metadata.infomaniak.com/api/',
        'https://metadata.infomaniak.com/api/radio/',
        'https://metadata.infomaniak.com/api/stations',
        'https://radio.infomaniak.com/api/stations',
        'https://api.infomaniak.com/radio/1/metadata',
    ]
    out['infomaniak'] = []
    for url in probes:
        row = fetch(url, timeout=10)
        out['infomaniak'].append(row)
        print('--', url, row.get('status'), row.get('type'), row.get('error', ''))
        text = row.get('body', '') or ''
        print('   ', text[:600].replace('\n', ' '))

    (ROOT / 'melodia-infomaniak.json').write_text(json.dumps(out, ensure_ascii=False, indent=2),
                                                   encoding='utf-8')


if __name__ == '__main__':
    main()
