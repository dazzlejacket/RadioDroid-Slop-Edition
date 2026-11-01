"""Find the song boundaries inside a captured radio stream.

The audio is decoded to a low rate mono PCM and the energy of every short
frame is measured. A run of frames that is much quieter than the stream itself
is a gap between two songs. The result is a list of candidate boundaries in
seconds from the beginning of the capture, so that they can be compared with
the times at which a station announced a new song.
"""
import json, pathlib, subprocess, sys
import numpy as np

ROOT = pathlib.Path(__file__).parent
FRAME_MS = 20
RATE = 8000


def decode(path):
    result = subprocess.run(
        ['ffmpeg', '-v', 'error', '-i', str(path), '-f', 's16le', '-ac', '1', '-ar', str(RATE), '-'],
        capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.decode('utf-8', 'replace')[:500])
    return np.frombuffer(result.stdout, dtype='<i2').astype(np.float32) / 32768.0


def envelope(samples):
    step = RATE * FRAME_MS // 1000
    count = len(samples) // step
    if count == 0:
        return np.zeros(0)
    frames = samples[:count * step].reshape(count, step)
    return np.sqrt((frames * frames).mean(axis=1) + 1e-12)


def boundaries(rms, quiet_db=-45.0, drop_db=12.0, min_gap_ms=120, merge_ms=1500):
    """Gaps that are much quieter than the running level of the stream."""
    if rms.size == 0:
        return []
    db = 20 * np.log10(rms + 1e-9)
    # The level of the stream itself: a high percentile of the frames.
    level = np.percentile(db, 85)
    threshold = max(quiet_db, level - drop_db)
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
        length_ms = (end - index) * FRAME_MS
        if length_ms >= min_gap_ms:
            out.append({'start_s': round(index * FRAME_MS / 1000.0, 3),
                        'end_s': round(end * FRAME_MS / 1000.0, 3),
                        'length_ms': length_ms,
                        'at_s': round((index + end) / 2.0 * FRAME_MS / 1000.0, 3)})
        index = end
    merged = []
    for gap in out:
        if merged and (gap['start_s'] - merged[-1]['end_s']) * 1000 < merge_ms:
            merged[-1]['end_s'] = gap['end_s']
            merged[-1]['length_ms'] = int((merged[-1]['end_s'] - merged[-1]['start_s']) * 1000)
            merged[-1]['at_s'] = round((merged[-1]['start_s'] + merged[-1]['end_s']) / 2.0, 3)
        else:
            merged.append(gap)
    return merged


def analyse(path):
    samples = decode(path)
    rms = envelope(samples)
    db = 20 * np.log10(rms + 1e-9)
    gaps = boundaries(rms)
    return {'file': pathlib.Path(path).name,
            'duration_s': round(len(samples) / RATE, 2),
            'frames': int(rms.size),
            'level_db': round(float(np.percentile(db, 85)), 2) if db.size else 0.0,
            'floor_db': round(float(np.percentile(db, 10)), 2) if db.size else 0.0,
            'quiet_db': round(float(np.percentile(db, 2)), 2) if db.size else 0.0,
            'gaps': gaps}


def main():
    rows = []
    for arg in sys.argv[1:]:
        row = analyse(ROOT / arg if not pathlib.Path(arg).is_absolute() else pathlib.Path(arg))
        rows.append(row)
        print('==', row['file'], 'duration', row['duration_s'], 'level', row['level_db'],
              'floor', row['floor_db'], 'quiet', row['quiet_db'], 'gaps', len(row['gaps']))
        for gap in row['gaps']:
            print('   ', gap)
    (ROOT / 'energy-result.json').write_text(json.dumps(rows, ensure_ascii=False, indent=2),
                                             encoding='utf-8')


if __name__ == '__main__':
    main()
