"""Search for the stations that the automatic discovery has to serve best.

A station qualifies when the stream itself names no song, while the platform
of the same host names one and says when the song started. Those are the
stations where the app has to prove the timing of an outside source, because
the audio carries nothing.
"""
import concurrent.futures, json, pathlib, re, socket, ssl, sys, time, urllib.parse, urllib.request

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 timing proof validation'
BROWSER = 'https://de1.api.radio-browser.info/json/stations/search'
TAGS = ['groove', 'electronic', 'jazz', 'rock', 'lounge', 'chillout', 'soul', 'funk', 'ambient', 'dance']


def browser_stations(tag, limit=100):
    url = '%s?limit=%d&hidebroken=true&order=clickcount&reverse=true&tag=%s' % (BROWSER, limit, tag)
    request = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(request, timeout=20) as response:
        return json.loads(response.read().decode('utf-8'))


def read_head(url, seconds=14.0, timeout=12):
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
            if len(buffer) > 600000:
                break
        head, _, body = buffer.partition(b'\r\n\r\n')
        headers = {}
        for line in head.decode('latin-1').split('\r\n')[1:]:
            if ':' in line:
                name, _, value = line.partition(':')
                headers[name.strip().lower()] = value.strip()
        titles = [t.decode('utf-8', 'replace') for t in re.findall(rb"StreamTitle='([^']*)'", body)]
        return {'metaint': headers.get('icy-metaint', ''),
                'server': headers.get('server', ''),
                'content_type': headers.get('content-type', ''),
                'titles': titles, 'bytes': len(buffer)}
    except Exception as exc:
        return {'error': '%s: %s' % (type(exc).__name__, exc)}
    finally:
        try:
            raw.close()
        except Exception:
            pass


def platform(url):
    parts = urllib.parse.urlsplit(url)
    origin = '%s://%s' % (parts.scheme, parts.netloc)
    out = {'kind': None, 'title': '', 'exact_time': 0, 'exact_field': ''}
    # Icecast status
    try:
        request = urllib.request.Request(origin + '/status-json.xsl', headers={'User-Agent': UA})
        with urllib.request.urlopen(request, timeout=8) as response:
            body = response.read(300000).decode('utf-8', 'replace')
        if body.lstrip().startswith('{'):
            data = json.loads(body)
            sources = data.get('icestats', {}).get('source', [])
            if isinstance(sources, dict):
                sources = [sources]
            for source in sources:
                mount = (source.get('listenurl') or '').rstrip('/')
                if mount.endswith(parts.path.rstrip('/')) or not parts.path:
                    out['kind'] = 'icecast'
                    out['title'] = source.get('title', '')
                    out['exact_field'] = 'metadata_updated'
                    out['raw_updated'] = source.get('metadata_updated', '')
                    return out
    except Exception:
        pass
    # AzuraCast now playing
    try:
        segments = [s for s in parts.path.split('/') if s]
        shortcode = None
        if len(segments) >= 2 and segments[0] in ('listen', 'hls'):
            shortcode = segments[1]
        url_now = origin + '/api/nowplaying/' + (shortcode or '')
        request = urllib.request.Request(url_now, headers={'User-Agent': UA})
        with urllib.request.urlopen(request, timeout=8) as response:
            data = json.loads(response.read().decode('utf-8', 'replace'))
        rows = data if isinstance(data, list) else [data]
        for row in rows:
            station = row.get('station', {})
            urls = [station.get('listen_url')] + [m.get('url') for m in station.get('mounts', [])]
            if url in urls or shortcode == station.get('shortcode'):
                out['kind'] = 'azuracast'
                playing = row.get('now_playing', {})
                song = playing.get('song', {})
                out['title'] = song.get('title', '')
                out['artist'] = song.get('artist', '')
                out['exact_field'] = 'played_at'
                out['exact_time'] = int(playing.get('played_at') or 0)
                return out
    except Exception:
        pass
    return out


def examine(entry):
    url = entry.get('url_resolved') or entry.get('url')
    row = {'name': entry.get('name', ''), 'country': entry.get('country', ''), 'url': url}
    row['stream'] = read_head(url)
    row['platform'] = platform(url)
    return row


def main():
    entries = []
    seen = set()
    for tag in TAGS:
        try:
            for entry in browser_stations(tag, 100):
                url = entry.get('url_resolved') or entry.get('url')
                if url and url not in seen:
                    seen.add(url)
                    entries.append(entry)
        except Exception as exc:
            print('tag', tag, 'failed', exc)
    print('candidates', len(entries))
    rows = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        for row in pool.map(examine, entries):
            rows.append(row)
    (ROOT / 'ideal-scan.json').write_text(json.dumps(rows, ensure_ascii=False, indent=2), encoding='utf-8')
    print('--- tagless streams with a platform song ---')
    for row in rows:
        stream = row['stream']
        plat = row['platform']
        titles = [t for t in stream.get('titles', []) if t.strip()]
        if titles or not plat.get('title'):
            continue
        print('%-34s %-24s kind=%-9s exact=%-16s' % (row['name'][:34], row['country'][:24],
                                                      plat.get('kind'), plat.get('exact_field')))
        print('     url=%s' % row['url'])
        print('     stream metaint=%s server=%s' % (stream.get('metaint', '-') or 'NONE',
                                                   stream.get('server', '-')))
        print('     platform title=%r' % plat.get('title', '')[:100])
        print('     platform raw=%r' % plat.get('raw_updated', ''))


if __name__ == '__main__':
    main()
