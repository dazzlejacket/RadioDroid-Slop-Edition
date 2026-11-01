"""Do the two mounts of the Ibero host carry the same program?

The AutoDJ mount names its songs in the stream itself. The names arrive at
the moments where the song changes. So the places where the song changes are
known for that mount without any guess. The live mount says nothing at all,
so the places where its song changes have to be found in the audio.

If the two mounts carry the same program, the changes of the live mount lie
on the changes of the AutoDJ mount. If they carry two different programs,
they do not.

    python mount-program.py
"""
import json
import pathlib
import subprocess

import numpy as np

ROOT = pathlib.Path(__file__).parent
RATE = 8000
FRAME_MS = 20


def decode(path):
    result = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(path), '-f', 's16le', '-ac', '1',
                             '-ar', str(RATE), '-'], capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.decode('utf-8', 'replace')[:400])
    return np.frombuffer(result.stdout, dtype='<i2').astype('float32') / 32768.0


def envelope(samples):
    step = RATE * FRAME_MS // 1000
    count = len(samples) // step
    frames = samples[:count * step].reshape(count, step)
    rms = np.sqrt((frames * frames).mean(axis=1) + 1e-12)
    return 20 * np.log10(rms + 1e-9)


def changes(db):
    """The places where the level falls far below the level of the stream."""
    floor = float(np.percentile(db, 10))
    level = float(np.percentile(db, 85))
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
        if (end - index) * FRAME_MS >= 250:
            out.append((index + end) // 2 * FRAME_MS)
        index = end
    merged = []
    for at in out:
        if merged and at - merged[-1] < 2500:
            continue
        merged.append(at)
    return merged


def best_correlation(left, right, limit_s):
    """The best correlation of two envelopes, as a number between -1 and 1."""
    size = min(left.size, right.size, limit_s * 1000 // FRAME_MS)
    a = left[:size].astype('float64')
    b = right[:size].astype('float64')
    a = (a - a.mean()) / (a.std() + 1e-9)
    b = (b - b.mean()) / (b.std() + 1e-9)
    best = 0.0
    best_lag = 0
    # The lag of the stream is unknown, so every lag in a wide range is tried.
    for lag in range(-limit_s * 1000 // FRAME_MS, limit_s * 1000 // FRAME_MS, 20):
        if lag >= 0:
            x = a[lag:]
            y = b[:size - lag]
        else:
            x = a[:size + lag]
            y = b[-lag:]
        if x.size < size // 2:
            continue
        r = float(np.dot(x, y) / (x.size * 1.0))
        if r > best:
            best = r
            best_lag = lag
    return best, best_lag * FRAME_MS


def main():
    data = json.loads((ROOT / 'ibero-parallel.json').read_text(encoding='utf-8'))
    live_file = data['live'].get('audio_file')
    autodj_file = data['autodj'].get('audio_file')
    print('live  :', live_file, data['live'].get('bytes'), 'bytes')
    print('autodj:', autodj_file, data['autodj'].get('bytes'), 'bytes')
    print('the names that the live mount sent:', data['live'].get('titles'))
    print('the names that the autodj mount sent:')
    for row in data['autodj'].get('titles', []):
        print('   at %8.1f s  %r' % (row.get('at_s', -1), row.get('title')))
    print()

    live = envelope(decode(ROOT / live_file))
    auto = envelope(decode(ROOT / autodj_file))
    live_changes = changes(live)
    auto_changes = changes(auto)
    print('song changes found in the audio: live %d, autodj %d' % (len(live_changes), len(auto_changes)))

    titles = [row for row in data['autodj'].get('titles', []) if row.get('title')]
    if titles:
        print()
        print('--- the places where the autodj mount named a song ---')
        for row in titles:
            at = row['at_s'] * 1000
            nearest = min(live_changes, key=lambda gap: abs(gap - at), default=None)
            distance = abs(nearest - at) if nearest is not None else None
            print('   at %8.1f s  %-45r  nearest change of the live mount: %s'
                  % (row['at_s'], row['title'],
                     ('%8.1f s (distance %.1f s)' % (nearest / 1000.0, distance / 1000.0))
                     if distance is not None else 'none'))

    print()
    print('--- how much the two envelopes look alike ---')
    for window in (60, 120, 300):
        control, control_lag = best_correlation(auto, auto, window)
        cross, cross_lag = best_correlation(live, auto, window)
        print('  over %3d s: the autodj mount against itself %.3f at %6d ms, '
              'the live mount against the autodj mount %.3f at %6d ms'
              % (window, control, control_lag, cross, cross_lag))

    out = {'live_changes': live_changes, 'autodj_changes': auto_changes,
           'autodj_titles': data['autodj'].get('titles'), 'live_titles': data['live'].get('titles')}
    (ROOT / 'mount-program.json').write_text(json.dumps(out, ensure_ascii=False, indent=2),
                                              encoding='utf-8')


if __name__ == '__main__':
    main()
