"""Line a list of songs up with the audio of a stream that says nothing.

The Ibero mount "/live" sends no name at all. The station itself publishes
the songs it plays with the moment at which every song started. The question
is whether the audio of the stream can be lined up with that list, so that
the app may show the song that plays now and know that it is right.

Two ways of finding the song changes in the audio are measured:

  1. the loudness of the decoded audio (the truth, but it needs a decoder);
  2. the amount of "stuff" in the raw bytes of the MP3. A silent passage is
     written with nearly nothing in it, so the bytes of a quiet passage are
     close to zero. This one needs nothing but the bytes that the app
     already receives.

Both are compared with the times of the list of the station. If the changes
of the audio and the starts of the songs agree at a constant distance, the
station is measured.
"""
import datetime
import json
import pathlib
import re
import subprocess
import sys
import time
import urllib.request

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
        raw = entry.get('fecha') or ''
        epoch, ambiguity = sourcetime.resolve(raw, observed)
        rows.append({'song': entry.get('cancion'), 'artist': entry.get('artista'),
                     'raw': raw, 'epoch': epoch, 'ambiguity_s': ambiguity})
    return rows


def decode(path):
    result = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(path), '-f', 's16le', '-ac', '1',
                             '-ar', str(RATE), '-'], capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.decode('utf-8', 'replace')[:400])
    import numpy as np
    return np.frombuffer(result.stdout, dtype='<i2').astype('float32') / 32768.0


def pcm_envelope(samples):
    import numpy as np
    step = RATE * FRAME_MS // 1000
    count = len(samples) // step
    frames = samples[:count * step].reshape(count, step)
    rms = np.sqrt((frames * frames).mean(axis=1) + 1e-12)
    return 20 * np.log10(rms + 1e-9)


def byte_envelope(path):
    """The amount of movement in the raw bytes, per 20 ms of audio."""
    import numpy as np
    data = pathlib.Path(path).read_bytes()
    # Find the first frame of the MP3 and its size, so that the bytes can be
    # put in the time of the audio.
    index = 0
    limit = min(len(data), 4 * 1024 * 1024)
    while index < limit:
        if data[index] == 0xFF and (data[index + 1] & 0xE0) == 0xE0:
            break
        index += 1
    bitrate_index = (data[index + 2] >> 4) & 0x0F
    sample_index = (data[index + 2] >> 2) & 0x03
    bitrates = [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0]
    rates = [44100, 48000, 32000, 0]
    bitrate = bitrates[bitrate_index] * 1000
    rate = rates[sample_index]
    if bitrate == 0 or rate == 0:
        return np.zeros(0), 0.0
    frame_bytes = int((1152 / 8.0) * bitrate / rate) + ((data[index + 2] >> 1) & 0x01)
    frame_ms = 1152 * 1000.0 / rate
    # Every frame is a piece of the audio; the number of bytes that are not
    # zero says how much is in it.
    values = []
    at = index
    while at + frame_bytes <= len(data):
        chunk = np.frombuffer(data[at:at + frame_bytes], dtype=np.uint8).astype('int16') - 128
        values.append(float(np.abs(chunk).mean()))
        at += frame_bytes
    if not values:
        return np.zeros(0), 0.0
    per_bucket = max(1, int(round(FRAME_MS / frame_ms)))
    usable = len(values) // per_bucket * per_bucket
    grouped = np.array(values[:usable]).reshape(-1, per_bucket).mean(axis=1)
    return 20 * np.log10(grouped + 1e-6), frame_ms


def gaps(db, drop_db=12.0, min_gap_ms=120):
    """The places where the level drops much below the level of the stream."""
    import numpy as np
    if db.size == 0:
        return []
    level = np.percentile(db, 85)
    threshold = max(-45.0, level - drop_db)
    below = db < threshold
    out = []
    index = 0
    while index < below.size:
        if not below[index]:
            index += 1
            continue
        end = index
        while end < below.size and below[end]:
            end += 1
        if (end - index) * FRAME_MS >= min_gap_ms:
            out.append({'start_ms': index * FRAME_MS, 'end_ms': end * FRAME_MS,
                        'at_ms': (index + end) // 2 * FRAME_MS,
                        'length_ms': (end - index) * FRAME_MS})
        index = end
    merged = []
    for gap in out:
        if merged and gap['start_ms'] - merged[-1]['end_ms'] < 1500:
            merged[-1]['end_ms'] = gap['end_ms']
            merged[-1]['at_ms'] = (merged[-1]['start_ms'] + gap['end_ms']) // 2
            merged[-1]['length_ms'] = merged[-1]['end_ms'] - merged[-1]['start_ms']
        else:
            merged.append(gap)
    return merged


def align(audio_gaps, song_starts, tolerance_ms=2500):
    """The distance between the changes of the audio and the starts of the songs."""
    pairs = []
    for song in song_starts:
        best = None
        for gap in audio_gaps:
            distance = abs(gap['at_ms'] - song['offset_ms'])
            if best is None or distance < best[0]:
                best = (distance, gap)
        if best is not None and best[0] <= tolerance_ms:
            pairs.append({'song': song['song'], 'artist': song['artist'],
                          'audio_at_ms': best[1]['at_ms'], 'song_offset_ms': song['offset_ms'],
                          'distance_ms': best[0],
                          'offset_ms': song['offset_ms'] - best[1]['at_ms']})
    return pairs


def main():
    capture = sys.argv[1]
    started_epoch = float(sys.argv[2]) if len(sys.argv) > 2 else None
    playlist = fetch_playlist()
    print('playlist entries:', len(playlist))
    for row in playlist[:8]:
        print('    %s  raw=%r  %s - %s' % (datetime.datetime.fromtimestamp(row['epoch'], datetime.timezone.utc).isoformat(),
                                           row['raw'], row['artist'], row['song']))

    samples = decode(capture)
    db = pcm_envelope(samples)
    pcm_gaps = gaps(db)
    print('pcm level db:', round(float(__import__('numpy').percentile(db, 85)), 2),
          'gaps:', len(pcm_gaps))

    byte_db, frame_ms = byte_envelope(capture)
    byte_gaps = gaps(byte_db, drop_db=10.0)
    print('byte level db:', round(float(__import__('numpy').percentile(byte_db, 85)), 2),
          'gaps:', len(byte_gaps), 'frame_ms', round(frame_ms, 2))

    if started_epoch is None:
        return
    out = {'capture': str(capture), 'started_epoch': started_epoch, 'playlist': [
        {'song': r['song'], 'artist': r['artist'], 'epoch': r['epoch'],
         'offset_ms': round((r['epoch'] - started_epoch) * 1000)} for r in playlist],
        'pcm_gaps': pcm_gaps, 'byte_gaps': byte_gaps,
        'pcm_pairs': align(pcm_gaps, [{'song': r['song'], 'artist': r['artist'],
                                       'offset_ms': round((r['epoch'] - started_epoch) * 1000)}
                                      for r in playlist]),
        'byte_pairs': align(byte_gaps, [{'song': r['song'], 'artist': r['artist'],
                                         'offset_ms': round((r['epoch'] - started_epoch) * 1000)}
                                        for r in playlist])}
    (ROOT / 'alignment.json').write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding='utf-8')
    print('--- pairs with the decoded audio ---')
    for pair in out['pcm_pairs']:
        print('   distance %6d ms  offset %7d ms  %s' % (pair['distance_ms'], pair['offset_ms'],
                                                         pair['song']))
    print('--- pairs with the raw bytes ---')
    for pair in out['byte_pairs']:
        print('   distance %6d ms  offset %7d ms  %s' % (pair['distance_ms'], pair['offset_ms'],
                                                         pair['song']))


if __name__ == '__main__':
    main()
