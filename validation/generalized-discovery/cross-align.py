"""Find the distance between the song changes of a stream and the list of a source.

The stream says nothing. The source says when every song started. The two
are put next to each other by trying every distance and counting how many of
the song changes of the source land on a song change of the audio. The
distance that explains the most of them is the distance of the station, and
how close they all lie together says how good the distance is.

    python cross-align.py <capture> <started_epoch> [playlist.json]
"""
import datetime
import json
import pathlib
import subprocess
import sys
import time
import urllib.request

import numpy as np

import sourcetime

ROOT = pathlib.Path(__file__).parent
UA = 'RadioDroid2 generalized discovery validation'
IBERO_AJAX = 'https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist'
RATE = 8000
FRAME_MS = 20


def fetch_playlist():
    request = urllib.request.Request(IBERO_AJAX, headers={'User-Agent': UA})
    with urllib.request.urlopen(request, timeout=20) as response:
        data = json.loads(response.read().decode('utf-8', 'replace'))
    observed = time.time()
    rows = []
    for entry in (data.get('data') or []):
        epoch, ambiguity = sourcetime.resolve(entry.get('fecha') or '', observed)
        rows.append({'song': entry.get('cancion'), 'artist': entry.get('artista'),
                     'raw': entry.get('fecha'), 'epoch': epoch, 'ambiguity_s': ambiguity})
    return rows


def decode(path):
    result = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(path), '-f', 's16le', '-ac', '1',
                             '-ar', str(RATE), '-'], capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.decode('utf-8', 'replace')[:400])
    return np.frombuffer(result.stdout, dtype='<i2').astype('float32') / 32768.0


def envelope_db(samples):
    step = RATE * FRAME_MS // 1000
    count = len(samples) // step
    frames = samples[:count * step].reshape(count, step)
    rms = np.sqrt((frames * frames).mean(axis=1) + 1e-12)
    return 20 * np.log10(rms + 1e-9)


def gaps(db, floor_percentile=10.0, rise_db=6.0, min_gap_ms=200, merge_ms=1500):
    """Places where the stream is much quieter than it is on average."""
    if db.size == 0:
        return []
    floor = float(np.percentile(db, floor_percentile))
    level = float(np.percentile(db, 85))
    # A gap is a place that is near the floor of the stream and clearly below
    # its own average.
    quiet = db < max(floor + 3.0, level - 22.0)
    out = []
    index = 0
    while index < quiet.size:
        if not quiet[index]:
            index += 1
            continue
        end = index
        while end < quiet.size and quiet[end]:
            end += 1
        if (end - index) * FRAME_MS >= min_gap_ms:
            out.append({'start_ms': index * FRAME_MS, 'end_ms': end * FRAME_MS,
                        'at_ms': (index + end) // 2 * FRAME_MS,
                        'length_ms': (end - index) * FRAME_MS})
        index = end
    merged = []
    for gap in out:
        if merged and gap['start_ms'] - merged[-1]['end_ms'] < merge_ms:
            merged[-1]['end_ms'] = gap['end_ms']
            merged[-1]['at_ms'] = (merged[-1]['start_ms'] + merged[-1]['end_ms']) // 2
            merged[-1]['length_ms'] = merged[-1]['end_ms'] - merged[-1]['start_ms']
        else:
            merged.append(gap)
    return merged, floor, level


def scan(changes_ms, gap_ms, tolerance_ms, window_ms):
    """The distance that explains the most song changes."""
    best = None
    for offset in range(-window_ms, window_ms + 1, 100):
        matched = []
        for change in changes_ms:
            want = change + offset
            nearest = None
            for gap in gap_ms:
                distance = abs(gap - want)
                if nearest is None or distance < nearest:
                    nearest = distance
            if nearest is not None and nearest <= tolerance_ms:
                matched.append((change, nearest))
        if len(matched) >= 2:
            distances = [m[1] for m in matched]
            spread = max(distances) - min(distances)
            if best is None or len(matched) > best['matched'] or (
                    len(matched) == best['matched'] and spread < best['spread']):
                best = {'offset_ms': offset, 'matched': len(matched), 'spread': spread,
                        'total': len(changes_ms), 'pairs': matched}
    return best


def main():
    capture = sys.argv[1]
    started_epoch = float(sys.argv[2])
    duration = float(sys.argv[3]) if len(sys.argv) > 3 else 900.0

    playlist = fetch_playlist()
    samples = decode(capture)
    db = envelope_db(samples)
    gap_list, floor, level = gaps(db)
    gap_ms = [g['at_ms'] for g in gap_list]

    window_ms = int(duration * 1000)
    changes = []
    for row in playlist:
        offset = int((row['epoch'] - started_epoch) * 1000)
        if 0 <= offset <= window_ms:
            changes.append({'offset_ms': offset, 'song': row['song'], 'artist': row['artist'],
                            'raw': row['raw'], 'ambiguity_s': row['ambiguity_s']})
    changes.sort(key=lambda c: c['offset_ms'])

    print('capture: %s  duration %.1f s' % (pathlib.Path(capture).name, duration))
    print('audio level %.2f dB, floor %.2f dB, gaps %d' % (level, floor, len(gap_list)))
    print('song changes of the source inside the capture: %d' % len(changes))
    for change in changes:
        print('    %8.1f s  %s - %s   (raw %r)' % (change['offset_ms'] / 1000.0, change['artist'],
                                                    change['song'], change['raw']))
    print('gaps of the audio (ms):', [g['at_ms'] for g in gap_list][:40])

    best = scan([c['offset_ms'] for c in changes], gap_ms, 1500, 60000)
    print()
    if best is None:
        print('no distance explains two song changes')
    else:
        print('best distance: %d ms, %d of %d changes matched, spread %d ms'
              % (best['offset_ms'], best['matched'], best['total'], best['spread']))
        for change, distance in best['pairs']:
            print('    change %8.1f s  distance %5d ms  %s' % (change / 1000.0, distance,
                                                              next(c['song'] for c in changes if c['offset_ms'] == change)))
    out = {'capture': str(capture), 'started_epoch': started_epoch,
           'level_db': level, 'floor_db': floor, 'gaps': gap_list, 'changes': changes,
           'best': best}
    (ROOT / 'cross-align.json').write_text(json.dumps(out, ensure_ascii=False, indent=2),
                                            encoding='utf-8')


if __name__ == '__main__':
    main()
