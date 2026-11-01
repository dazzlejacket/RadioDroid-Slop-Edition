"""Is the lag of the Melodia feed a constant that can be measured?

The station has no song name in the stream at all. The only names come from a
feed of the service, and the feed says when a song started. The question is
whether that time is the time the song starts in the audio that the listener
hears, or whether it drifts.

The measurement uses one clock only. The audio of the station is read from the
proxy of the service and every block of it is written down with the time at
which it arrived. The feed is asked over and over again and every answer is
written down with the time of the question. The song changes in the audio are
found by the energy of the audio alone, so the detector knows nothing about
the names.

The result is the distance between the place where the audio changed its song
and the time the feed gave for that song. When that distance is the same for
every song, the lag is a constant and the feed can be lined up with the audio.
When it changes from song to song, the feed cannot be lined up with the audio.

The segments of the HLS version of the station carry the time of the provider
in their address (elp=). That clock is measured too, so that the question of
the HLS version - does the segment clock of the provider help? - is answered
with a number and not with an opinion.
"""
import datetime
import json
import pathlib
import re
import socket
import ssl
import subprocess
import sys
import threading
import time
import urllib.parse
import urllib.request

import numpy as np

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 timing proof validation'

FEED = 'https://api.instant.audio/data/playlist/11/melodia'
MANIFEST = 'https://r50.letio.com/io/?gs=7000&idCDN=50&try=0&type=segments.m3u8'
PROXY = 'https://c60.letio.com/ShoutcastProxy.ashx?ids=7000'

RATE = 8000
FRAME_MS = 20


def get(url, timeout=15, limit=200000):
    request = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return response.read(limit)


def fetch_feed():
    """The names the service gives and the time it gives for their start."""
    data = json.loads(get(FEED).decode('utf-8', 'replace'))
    rows = []
    for item in (data.get('result') or []):
        rows.append({'artist': item.get('track_artist', ''),
                     'title': item.get('track_title', ''),
                     'played': item.get('track_played', 0)})
    return rows


def capture_proxy(path, seconds, stop):
    """Reads the audio of the station and writes down when every block arrived."""
    parts = urllib.parse.urlsplit(PROXY)
    raw = socket.create_connection((parts.hostname, 443), timeout=15)
    raw = ssl.create_default_context().wrap_socket(raw, server_hostname=parts.hostname)
    raw.sendall(('GET %s HTTP/1.0\r\nHost: %s\r\nUser-Agent: %s\r\nIcy-MetaData: 1\r\n'
                 'Connection: close\r\n\r\n' % (parts.path + '?' + parts.query,
                                                 parts.netloc, UA)).encode())
    head = b''
    while b'\r\n\r\n' not in head:
        chunk = raw.recv(4096)
        if not chunk:
            break
        head += chunk
    _, _, body = head.partition(b'\r\n\r\n')
    headers = {}
    for line in head.decode('latin-1').split('\r\n')[1:]:
        if ':' in line:
            name, _, value = line.partition(':')
            headers[name.strip().lower()] = value.strip()
    started = time.time()
    blocks = []
    with open(path, 'wb') as handle:
        if body:
            handle.write(body)
            blocks.append((len(body), started))
        while time.time() - started < seconds and not stop.is_set():
            try:
                chunk = raw.recv(65536)
            except Exception:
                break
            if not chunk:
                break
            handle.write(chunk)
            blocks.append((len(chunk), time.time()))
    try:
        raw.close()
    except Exception:
        pass
    return headers, blocks


def poll_feed(seconds, stop, out):
    """Asks the feed of the service over and over again."""
    while time.time() - out['started'] < seconds and not stop.is_set():
        try:
            rows = fetch_feed()
            out['feed'].append({'at': time.time(), 'rows': rows})
        except Exception as exc:
            out['feed'].append({'at': time.time(), 'error': '%s: %s' % (type(exc).__name__, exc)})
        time.sleep(5)


def poll_manifest(seconds, stop, out):
    """Reads the list of the segments of the HLS version and its clock."""
    while time.time() - out['started'] < seconds and not stop.is_set():
        try:
            body = get(MANIFEST).decode('utf-8', 'replace')
            segments = []
            for duration, url in re.findall(r'#EXTINF:([\d.,]+),\s*[\r\n]+(https?://\S+)', body):
                found = re.search(r'elp=(\d{14})', url)
                segments.append({'elp': found.group(1) if found else '',
                                 'duration': float(duration.replace(',', '.'))})
            out['manifest'].append({'at': time.time(), 'segments': segments})
        except Exception as exc:
            out['manifest'].append({'at': time.time(), 'error': '%s: %s' % (type(exc).__name__, exc)})
        time.sleep(6)


def decode(path):
    result = subprocess.run(
        ['ffmpeg', '-v', 'error', '-i', str(path), '-f', 's16le', '-ac', '1', '-ar', str(RATE), '-'],
        capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.decode('utf-8', 'replace')[:400])
    return np.frombuffer(result.stdout, dtype='<i2').astype(np.float32) / 32768.0


def envelope(samples):
    step = RATE * FRAME_MS // 1000
    count = len(samples) // step
    if count == 0:
        return np.zeros(0)
    frames = samples[:count * step].reshape(count, step)
    return np.sqrt((frames * frames).mean(axis=1) + 1e-12)


def median(values):
    return float(np.median(values)) if len(values) else -100.0


def boundaries(db):
    """The places where the audio changed its song.

    Two rules, both of them about the energy of the audio only. A place where
    the audio is much quieter than the stream around it is a gap between two
    songs. A place where the level before it and the level after it stay
    different for a second is a step from one song to the next. A quiet part
    of a song only makes the first rule fire, and the second rule keeps it
    from being counted twice."""
    marks = []
    context = 250            # five seconds of context
    silence_db = -48.0
    hole_drop_db = 12.0
    step_db = 9.0
    min_hole_ms = 180
    hole_start = None
    for i in range(len(db)):
        if i < context // 4:
            continue
        level = median(db[max(0, i - context):i])
        threshold = max(silence_db, level - hole_drop_db)
        if db[i] < threshold:
            if hole_start is None:
                hole_start = i
            continue
        if hole_start is not None:
            if (i - hole_start) * FRAME_MS >= min_hole_ms:
                marks.append((hole_start * FRAME_MS / 1000.0, 'hole'))
            hole_start = None
    half = 50                 # one second
    for i in range(half, len(db) - half * 3):
        before = median(db[i - half:i])
        after = median(db[i:i + half * 2])
        if abs(after - before) >= step_db:
            marks.append((i * FRAME_MS / 1000.0, 'step'))
    merged = []
    for position, kind in sorted(marks):
        if merged and position - merged[-1][0] < 4.0:
            continue
        merged.append((position, kind))
    return merged


def epoch_of_block(blocks, byte_offset):
    """The time at which the block that holds this byte was read."""
    seen = 0
    for length, at in blocks:
        seen += length
        if seen >= byte_offset:
            return at
    return blocks[-1][1] if blocks else 0


def main():
    seconds = int(sys.argv[1]) if len(sys.argv) > 1 else 900
    audio = ROOT / 'melodia-proxy.mp3'
    stop = threading.Event()
    out = {'started': time.time(), 'seconds': seconds, 'feed': [], 'manifest': []}

    threads = [threading.Thread(target=poll_feed, args=(seconds, stop, out)),
               threading.Thread(target=poll_manifest, args=(seconds, stop, out))]
    for thread in threads:
        thread.daemon = True
        thread.start()
    headers, blocks = capture_proxy(audio, seconds, stop)
    stop.set()
    for thread in threads:
        thread.join(timeout=10)

    out['proxy_headers'] = headers
    out['blocks'] = [{'length': length, 'at': at} for length, at in blocks]

    # The clock of the provider in the address of the segments.
    elp_rows = []
    for row in out['manifest']:
        if not row.get('segments'):
            continue
        last = row['segments'][-1]
        if not last['elp']:
            continue
        stamp = datetime.datetime.strptime(last['elp'], '%Y%m%d%H%M%S').replace(
            tzinfo=datetime.timezone.utc).timestamp()
        elp_rows.append({'at': row['at'], 'elp': last['elp'], 'as_utc': stamp,
                         'difference_s': row['at'] - stamp,
                         'live_edge_behind_s': row['at'] - stamp - last['duration']})
    out['elp_clock'] = elp_rows

    # The song changes in the audio.
    samples = decode(audio)
    db = 20 * np.log10(envelope(samples) + 1e-9)
    marks = boundaries(db)
    byte_rate = RATE * 2
    out['duration_s'] = len(samples) / RATE
    out['marks'] = [{'at_s': round(position, 3), 'kind': kind,
                     'host_epoch': epoch_of_block(blocks, int(position * byte_rate))}
                    for position, kind in marks]

    # The distance between every song change and the time the feed gave.
    seen = {}
    for row in out['feed']:
        for item in row.get('rows', []):
            if item['played'] and item['title']:
                seen[item['played']] = item
    out['feed_songs'] = sorted(seen.values(), key=lambda item: item['played'])
    lags = []
    for mark in out['marks']:
        best = None
        for played, item in seen.items():
            distance = abs(mark['host_epoch'] - played)
            if best is None or distance < best[0]:
                best = (distance, played, item)
        if best is None:
            continue
        lags.append({'mark_at_s': mark['at_s'], 'kind': mark['kind'],
                     'host_epoch': mark['host_epoch'], 'feed_played': best[1],
                     'lag_s': round(mark['host_epoch'] - best[1], 3),
                     'artist': best[2]['artist'], 'title': best[2]['title']})
    out['lags'] = lags

    (ROOT / 'melodia-timing.json').write_text(json.dumps(out, ensure_ascii=False, indent=2),
                                               encoding='utf-8')
    print('audio seconds %.1f, blocks %d, marks %d' % (out['duration_s'], len(blocks), len(marks)))
    print('feed answers %d, songs seen %d' % (len(out['feed']), len(out['feed_songs'])))
    if elp_rows:
        middle = elp_rows[len(elp_rows) // 2]
        print('elp clock: last segment %s, difference to utc %.1f s (%.3f h), live edge %.1f s behind'
              % (middle['elp'], middle['difference_s'], middle['difference_s'] / 3600.0,
                 middle['live_edge_behind_s']))
        print('  difference spread %.1f s' % (max(r['difference_s'] for r in elp_rows)
                                               - min(r['difference_s'] for r in elp_rows)))
    print('--- the distance between the audio and the feed ---')
    for lag in lags:
        print('  mark %8.2f %-5s lag %9.1f s  %s - %s'
              % (lag['mark_at_s'], lag['kind'], lag['lag_s'], lag['artist'][:28], lag['title'][:40]))
    if lags:
        values = [lag['lag_s'] for lag in lags]
        print('lag min %.1f max %.1f spread %.1f s' % (min(values), max(values), max(values) - min(values)))


if __name__ == '__main__':
    main()
