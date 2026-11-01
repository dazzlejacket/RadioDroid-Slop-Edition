"""Find stations whose public stream carries no song tags while their platform
still names a song.

For every candidate the script reads the stream headers and a short piece of
the stream, and it asks the platform API of the same host what the mount is
playing. A station qualifies when the stream itself announces nothing and the
platform still has a title. Those are the stations where the app has to prove
the timing without a native tag.
"""
import concurrent.futures, json, pathlib, re, socket, ssl, sys, time, urllib.parse, urllib.request

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 timing proof validation'
BROWSER = 'https://de1.api.radio-browser.info/json/stations/search'


def browser_stations(limit=120, tag='groove'):
    url = '%s?limit=%d&hidebroken=true&order=clickcount&reverse=true&tag=%s' % (BROWSER, limit, tag)
    request = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(request, timeout=20) as response:
        return json.loads(response.read().decode('utf-8'))


def read_head(url, seconds=6.0, timeout=10):
    parts = urllib.parse.urlsplit(url)
    host = parts.hostname
    if not host:
        return {'error': 'no host'}
    port = parts.port or (443 if parts.scheme == 'https' else 80)
    path = parts.path or '/'
    if parts.query:
        path += '?' + parts.query
    try:
        raw = socket.create_connection((host, port), timeout=timeout)
    except Exception as exc:
        return {'error': '%s: %s' % (type(exc).__name__, exc)}
    try:
        if parts.scheme == 'https':
            raw = ssl.create_default_context().wrap_socket(raw, server_hostname=host)
        raw.sendall(('GET %s HTTP/1.0\r\nHost: %s\r\nUser-Agent: %s\r\nIcy-MetaData: 1\r\n'
                     'Connection: close\r\n\r\n' % (path, parts.netloc, UA)).encode())
        raw.settimeout(seconds)
        buffer = b''
        deadline = time.time() + seconds
        while time.time() < deadline:
            try:
                chunk = raw.recv(16384)
            except socket.timeout:
                break
            if not chunk:
                break
            buffer += chunk
            if len(buffer) > 400000:
                break
        head, _, body = buffer.partition(b'\r\n\r\n')
        headers = {}
        for line in head.decode('latin-1').split('\r\n')[1:]:
            if ':' in line:
                name, _, value = line.partition(':')
                headers[name.strip().lower()] = value.strip()
        titles = re.findall(rb"StreamTitle='([^']*)'", body)
        return {'metaint': headers.get('icy-metaint', ''),
                'icy_name': headers.get('icy-name', ''),
                'server': headers.get('server', ''),
                'content_type': headers.get('content-type', ''),
                'titles': [t.decode('utf-8', 'replace') for t in titles],
                'bytes': len(buffer)}
    except Exception as exc:
        return {'error': '%s: %s' % (type(exc).__name__, exc)}
    finally:
        try:
            raw.close()
        except Exception:
            pass


def platform_titles(url):
    """Ask the platform of the host what the exact mount plays."""
    parts = urllib.parse.urlsplit(url)
    origin = '%s://%s' % (parts.scheme, parts.netloc)
    out = {'host': parts.netloc, 'path': parts.path, 'platform': None, 'title': '', 'stamp': 0}
    try:
        request = urllib.request.Request(origin + '/status-json.xsl', headers={'User-Agent': UA})
        with urllib.request.urlopen(request, timeout=8) as response:
            body = response.read(200000).decode('utf-8', 'replace')
        if body.lstrip().startswith('{'):
            data = json.loads(body)
            sources = data.get('icestats', {}).get('source', [])
            if isinstance(sources, dict):
                sources = [sources]
            for source in sources:
                if source.get('listenurl', '').rstrip('/').endswith(parts.path.rstrip('/')):
                    out['platform'] = 'icecast'
                    out['title'] = source.get('title', '')
                    out['stamp'] = source.get('metadata_updated', '')
                    out['mount'] = source.get('listenurl', '')
                    return out
    except Exception:
        pass
    return out


def examine(entry):
    url = entry.get('url_resolved') or entry.get('url')
    row = {'name': entry.get('name', ''), 'country': entry.get('country', ''),
           'tags': entry.get('tags', ''), 'url': url,
           'codec': entry.get('codec', ''), 'bitrate': entry.get('bitrate', 0)}
    row['stream'] = read_head(url)
    row['platform'] = platform_titles(url)
    return row


def main():
    tag = sys.argv[1] if len(sys.argv) > 1 else 'groove'
    limit = int(sys.argv[2]) if len(sys.argv) > 2 else 120
    entries = browser_stations(limit, tag)
    rows = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        for row in pool.map(examine, entries):
            rows.append(row)
    (ROOT / ('tagless-%s.json' % tag)).write_text(json.dumps(rows, ensure_ascii=False, indent=2),
                                                 encoding='utf-8')
    print('scanned', len(rows))
    for row in rows:
        stream = row['stream']
        platform = row['platform']
        titles = [t for t in stream.get('titles', []) if t.strip()]
        print('%-38s %-22s meta=%-6s titles=%-28s platform=%-9s ptitle=%s' % (
            row['name'][:38], row['country'][:22], stream.get('metaint', '-') or '-',
            (titles[0][:28] if titles else '(none)'),
            platform.get('platform') or '-', (platform.get('title') or '')[:40]))


if __name__ == '__main__':
    main()
