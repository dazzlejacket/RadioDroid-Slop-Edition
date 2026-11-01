"""How far behind is the audio that the listener hears?

Melodia gives the exact time at which a song started, but the stream itself
carries no name at all. Two transports of the same station are read at the
same time: the proxy, which delivers the audio as it is produced, and the
segments of the HLS version, whose address carries the clock of the provider.

The audio of the two transports is the same music, so the place in the proxy
where a segment of the HLS version belongs can be found by comparing the two
waveforms. That place is the delay of the HLS version. With that number the
question of the lag has an answer with a measurement in it.

    python melodia-transport-delay.py [seconds]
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
PROXY = 'https://c60.letio.com/ShoutcastProxy.ashx?ids=7000'
MANIFEST = 'https://r50.letio.com/io/?gs=7000&idCDN=50&try=0&type=segments.m3u8'
RATE = 8000


def capture_proxy(path, seconds, stop):
    parts = urllib.parse.urlsplit(PROXY)
    raw = socket.create_connection((parts.hostname, 443), timeout=15)
    raw = ssl.create_default_context().wrap_socket(raw, server_hostname=parts.hostname)
    raw.sendall(('GET %s HTTP/1.0\r\nHost: %s\r\nUser-Agent: %s\r\nConnection: close\r\n\r\n'
                  % (parts.path + '?' + parts.query, parts.netloc, UA)).encode())
    head = b''
    while b'\r\n\r\n' not in head:
        chunk = raw.recv(4096)
        if not chunk:
            break
        head += chunk
    _, _, body = head.partition(b'\r\n\r\n')
    blocks = []
    started = time.time()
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
    return blocks


def download_segments(seconds, stop, out):
    """Reads the segments of the HLS version and the clock in their address."""
    seen = set()
    while time.time() - out['started'] < seconds and not stop.is_set():
        try:
            request = urllib.request.Request(MANIFEST, headers={'User-Agent': UA})
            with urllib.request.urlopen(request, timeout=10) as response:
                body = response.read().decode('utf-8', 'replace')
            for duration, url in re.findall(r'#EXTINF:([\d.,]+),\s*[\r\n]+(https?://\S+)', body):
                found = re.search(r'elp=(\d{14})', url)
                if not found or found.group(1) in seen:
                    continue
                seen.add(found.group(1))
                request = urllib.request.Request(url, headers={'User-Agent': UA})
                with urllib.request.urlopen(request, timeout=15) as response:
                    data = response.read()
                out['segments'].append({'elp': found.group(1),
                                        'duration': float(duration.replace(',', '.')),
                                        'at': time.time(), 'bytes': data})
        except Exception as exc:
            out['errors'].append('%s: %s' % (type(exc).__name__, exc))
        time.sleep(2.0)


def envelope(path_or_bytes):
    if isinstance(path_or_bytes, bytes):
        path = ROOT / '_segment.ts'
        path.write_bytes(path_or_bytes)
        source = str(path)
    else:
        source = str(path_or_bytes)
    result = subprocess.run(
        ['ffmpeg', '-v', 'error', '-i', source, '-f', 's16le', '-ac', '1', '-ar', str(RATE), '-'],
        capture_output=True)
    if result.returncode != 0:
        return np.zeros(0)
    samples = np.frombuffer(result.stdout, dtype='<i2').astype(np.float32) / 32768.0
    step = RATE // 10
    count = len(samples) // step
    if count == 0:
        return np.zeros(0)
    frames = samples[:count * step].reshape(count, step)
    return np.sqrt((frames * frames).mean(axis=1) + 1e-12)


def main():
    seconds = int(sys.argv[1]) if len(sys.argv) > 1 else 300
    proxy_path = ROOT / 'melodia-delay-proxy.mp3'
    stop = threading.Event()
    out = {'started': time.time(), 'segments': [], 'errors': []}
    worker = threading.Thread(target=download_segments, args=(seconds, stop, out), daemon=True)
    worker.start()
    blocks = capture_proxy(proxy_path, seconds, stop)
    stop.set()
    worker.join(timeout=10)

    proxy = envelope(proxy_path)
    print('proxy: %d blocks, %d envelope frames' % (len(blocks), len(proxy)))
    print('segments: %d' % len(out['segments']))

    results = []
    for segment in out['segments']:
        other = envelope(segment['bytes'])
        if len(other) < 10 or len(proxy) < 10:
            continue
        # The envelope of the segment against the envelope of the proxy. The
        # best place of the proxy for this segment is the answer.
        size = len(proxy) + len(other)
        spectrum_proxy = np.fft.rfft(proxy, size)
        spectrum_other = np.fft.rfft(other, size)
        correlation = np.fft.irfft(spectrum_proxy * np.conj(spectrum_other), size)
        shift = int(np.argmax(correlation))
        if shift > len(proxy) // 2:
            shift -= size
        norm = np.linalg.norm(proxy) * np.linalg.norm(other) + 1e-9
        score = float(correlation.max() / norm)
        # The moment in the proxy at which this segment starts.
        proxy_second = shift / 10.0
        byte_offset = int(proxy_second * RATE * 2)
        seen = 0
        wall = None
        for length, at in blocks:
            seen += length
            if seen >= byte_offset:
                wall = at
                break
        if wall is None:
            continue
        elp = datetime.datetime.strptime(segment['elp'], '%Y%m%d%H%M%S').replace(
            tzinfo=datetime.timezone.utc).timestamp()
        results.append({'elp': segment['elp'], 'score': round(score, 4),
                        'proxy_second': round(proxy_second, 2),
                        'wall_clock_of_that_place': wall,
                        'elp_as_utc': elp,
                        'wall_minus_elp_as_utc': round(wall - elp, 2),
                        'seconds_of_audio_behind_the_wall_clock': round(wall - elp, 2)})
        print('  elp=%s score=%.4f place in the proxy %8.2f s  wall-elp %+9.2f s'
              % (segment['elp'], score, proxy_second, wall - elp))

    (ROOT / 'melodia-transport-delay.json').write_text(json.dumps(
        {'seconds': seconds, 'results': results, 'errors': out['errors'][:20],
         'segments': len(out['segments'])}, ensure_ascii=False, indent=2), encoding='utf-8')
    if results:
        values = [row['wall_minus_elp_as_utc'] for row in results]
        print('the difference between the wall clock and the clock of the provider:')
        print('  min %+.2f max %+.2f spread %.2f s over %d segments'
              % (min(values), max(values), max(values) - min(values), len(values)))


if __name__ == '__main__':
    main()
