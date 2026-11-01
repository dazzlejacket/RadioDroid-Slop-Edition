"""A song change detector for a radio stream, tested against known changes.

The detector works on the energy of the audio only. It knows nothing about
the titles of the station. The test prints the places it marks, so that they
can be compared with the places where the station announced a new song.
"""
import json, pathlib, subprocess, sys
import numpy as np

ROOT = pathlib.Path(__file__).parent
RATE = 8000
FRAME_MS = 20
CONTEXT = 500          # frames of context, 10 seconds
SILENCE_DB = -48.0
HOLE_DROP_DB = 12.0
STEP_DB = 9.0
MIN_HOLE_MS = 180
MIN_SEPARATION_S = 4.0


def decode(path):
    result = subprocess.run(
        ['ffmpeg', '-v', 'error', '-i', str(path), '-f', 's16le', '-ac', '1', '-ar', str(RATE), '-'],
        capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.decode('utf-8', 'replace')[:400])
    return np.frombuffer(result.stdout, dtype='<i2').astype(np.float32) / 32768.0


def frames(samples):
    step = RATE * FRAME_MS // 1000
    count = len(samples) // step
    if count == 0:
        return np.zeros(0)
    block = samples[:count * step].reshape(count, step)
    return np.sqrt((block * block).mean(axis=1) + 1e-12)


def median(values):
    return float(np.median(values)) if len(values) else -100.0


def detect(db):
    marks = []
    hole_start = None
    for i in range(len(db)):
        if i < CONTEXT // 4:
            continue
        context = median(db[max(0, i - CONTEXT):i])
        threshold = max(SILENCE_DB, context - HOLE_DROP_DB)
        if db[i] < threshold:
            if hole_start is None:
                hole_start = i
            continue
        if hole_start is not None:
            length = (i - hole_start) * FRAME_MS
            if length >= MIN_HOLE_MS:
                marks.append((hole_start * FRAME_MS / 1000.0, 'hole'))
            hole_start = None
    # A step: the level before a place and the level after it stay different.
    half = 50  # one second
    for i in range(half, len(db) - half * 3):
        before = median(db[i - half:i])
        after = median(db[i:i + half * 2])
        if abs(after - before) >= STEP_DB:
            marks.append((i * FRAME_MS / 1000.0, 'step'))
    merged = []
    for position, kind in sorted(marks):
        if merged and position - merged[-1][0] < MIN_SEPARATION_S:
            continue
        merged.append((position, kind))
    return merged


def main():
    path = sys.argv[1]
    truth_file = sys.argv[2] if len(sys.argv) > 2 else None
    samples = decode(path)
    rms = frames(samples)
    db = 20 * np.log10(rms + 1e-9)
    marks = detect(db)
    print('file', pathlib.Path(path).name, 'duration', round(len(samples) / RATE, 2), 'marks', len(marks))
    for position, kind in marks:
        print('   %8.2f  %s' % (position, kind))
    if truth_file:
        truth = json.loads(pathlib.Path(truth_file).read_text(encoding='utf-8'))
        titles = [t for t in truth.get('inband_titles', []) if t.get('title', '').strip()]
        print('--- known song changes (in-band title) ---')
        for title in titles:
            print('   at %8.2f  %s' % (title['at'], title['title'][:70]))
            best = None
            for position, kind in marks:
                distance = abs(position - title['at'])
                if best is None or distance < best[0]:
                    best = (distance, position, kind)
            if best:
                print('        nearest mark %8.2f (%s) distance %.2f s' % (best[1], best[2], best[0]))


if __name__ == '__main__':
    main()
