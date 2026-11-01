"""Bounded public probes of external now-playing APIs that can carry a song start time.

Every request is a read-only GET against a public endpoint with a short timeout.
No audio is stored. The output is the raw answer, so that the claims in the
report can be checked against it.
"""
import concurrent.futures, urllib.request, urllib.parse, json, pathlib, datetime, sys

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 timing proof validation'

STATIONS = [
    # (label, stream url, azuracast host, azuracast shortcode)
    ('viqui', 'https://www.viquiradio.cat/listen/viquiradio/viquiradio.mp3', 'https://www.viquiradio.cat', 'viquiradio'),
    ('vips', 'https://azuracast.streams.gr/listen/vipsradio/radio.mp3', 'https://azuracast.streams.gr', 'vipsradio'),
    ('mansionnet', 'https://radio.inthemansion.com/listen/mansionnet/radio.mp3', 'https://radio.inthemansion.com', 'mansionnet'),
    ('arabesk', 'http://yayin.arabeskfm.biz:8042/stream', None, None),
    ('caster-autodj', 'https://noasrv.caster.fm:10182/autodj', None, None),
    ('sillylaird', 'https://radio.sillylaird.ca/stream', None, None),
    ('ibero', 'http://noasrv.caster.fm:10182/live', None, None),
    ('ponyville', 'https://radio.ponyvillefm.com/api/nowplaying', None, None),
    ('freakquency', 'https://radio.freakquency.de/api/nowplaying', None, None),
]


def fetch(url, timeout=8):
    row = {'url': url, 'checked_at': datetime.datetime.now(datetime.timezone.utc).isoformat()}
    try:
        req = urllib.request.Request(url, headers={'User-Agent': UA})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            row['status'] = r.status
            row['type'] = r.headers.get_content_type()
            row['final_url'] = r.url
            data = r.read(262145)
            if len(data) > 262144:
                row['error'] = 'oversize'
                return row
            text = data.decode('utf-8', errors='replace')
            if 'json' in row['type']:
                row['body'] = json.loads(text)
            else:
                row['body'] = text[:20000]
    except Exception as e:
        row['error'] = '%s: %s' % (type(e).__name__, e)
    return row


def targets():
    out = []
    for label, stream, host, code in STATIONS:
        if host:
            out.append((label + ':azura', host + '/api/nowplaying/' + code))
        enc = urllib.parse.quote(stream, safe='')
        out.append((label + ':radiometadata',
                    'https://api.radiometadata.io/api/v1/stations/by_stream_url?stream_url=' + enc))
        out.append((label + ':radiometadata-dl',
                    'https://api.radiometadata.io/api/v1/stations/by_stream_url?stream_url=' + enc + '&hide_disliked=true'))
    return out


def main():
    rows = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        futures = {pool.submit(fetch, url): (label, url) for label, url in targets()}
        for fut in concurrent.futures.as_completed(futures):
            label, url = futures[fut]
            row = fut.result()
            row['label'] = label
            rows.append(row)
    rows.sort(key=lambda r: r['label'])
    (ROOT / 'api-probes.json').write_text(json.dumps(rows, ensure_ascii=False, indent=2), encoding='utf-8')
    for row in rows:
        print('==', row['label'], row.get('status'), row.get('type'), row.get('error', ''))
        body = row.get('body')
        text = json.dumps(body, ensure_ascii=False) if not isinstance(body, str) else body
        print(text[:900])


if __name__ == '__main__':
    main()
