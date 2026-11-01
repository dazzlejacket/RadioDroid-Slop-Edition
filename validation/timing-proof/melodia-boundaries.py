"""Where does the song of the feed begin in the audio of the station?

The detector finds the song changes in the audio on its own, without looking
at the names of the feed. It does that the way a listener does: two passages
of the music that sound alike belong to the same song, two passages that
sound different belong to different songs. The self similarity of the audio
says which is which, and the place where the music changes its mind is the
place where the similarity of the audio with itself drops.

The result is compared with the times that the feed gives for the songs. When
the distance between the two is the same for every song, the feed can be lined
up with the audio. When it changes from song to song, it cannot.

    python melodia-boundaries.py
"""
import json
import pathlib
import subprocess

import numpy as np
from scipy.signal import medfilt

ROOT = pathlib.Path(__file__).parent
RATE = 8000
HOP = 2048           # 256 ms between two frames
WINDOW = 2048        # 256 ms of audio in one frame
KERNEL = 32          # the checkerboard kernel reaches 8 s into the past and the future


def decode(path):
    result = subprocess.run(
        ['ffmpeg', '-v', 'error', '-i', str(path), '-f', 's16le', '-ac', '1', '-ar', str(RATE), '-'],
        capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.decode('utf-8', 'replace')[:400])
    return np.frombuffer(result.stdout, dtype='<i2').astype(np.float32) / 32768.0


def features(samples):
    """The spectrum of every frame, folded into a few dozen bands."""
    count = 1 + (len(samples) - WINDOW) // HOP
    frames = np.lib.stride_tricks.as_strided(
        samples, shape=(count, WINDOW), strides=(samples.strides[0] * HOP, samples.strides[0]))
    window = np.hanning(WINDOW)
    magnitudes = np.abs(np.fft.rfft(frames * window, axis=1)) + 1e-6
    bands = []
    edges = np.linspace(0, magnitudes.shape[1], 49).astype(int)
    for low, high in zip(edges[:-1], edges[1:]):
        bands.append(np.log(magnitudes[:, low:high].mean(axis=1)))
    return np.stack(bands, axis=1)


def self_similarity(bands):
    """How much every frame of the audio resembles every other frame."""
    centred = bands - bands.mean(axis=0)
    norms = np.linalg.norm(centred, axis=1, keepdims=True)
    normalised = centred / np.maximum(norms, 1e-9)
    similarity = normalised @ normalised.T
    return np.clip(similarity, -1.0, 1.0)


def checkerboard(similarity, kernel):
    """The place where the music changes its mind.

    A square of the similarity matrix is compared with the squares above it and
    below it. The place where the audio changes its song is the place where the
    square is unlike both of its neighbours."""
    size = similarity.shape[0]
    score = np.zeros(size)
    for index in range(kernel, size - kernel):
        here = similarity[index - kernel:index, index:index + kernel]
        before = similarity[index - kernel:index, index - kernel:index]
        after = similarity[index:index + kernel, index:index + kernel]
        score[index] = (before.mean() + after.mean()) / 2.0 - here.mean()
    return score


def peaks(curve, threshold, distance):
    found = []
    last = -distance
    for index in range(1, len(curve) - 1):
        if curve[index] < threshold:
            continue
        if curve[index] < curve[index - 1] or curve[index] < curve[index + 1]:
            continue
        if index - last < distance:
            if found and curve[index] > curve[found[-1]]:
                found[-1] = index
            continue
        found.append(index)
        last = index
    return found


def epoch_of_block(blocks, byte_offset):
    seen = 0
    for length, at in blocks:
        seen += length
        if seen >= byte_offset:
            return at
    return blocks[-1][1] if blocks else 0


def main():
    state = json.loads((ROOT / 'melodia-timing.json').read_text(encoding='utf-8'))
    blocks = [(row['length'], row['at']) for row in state['blocks']]
    samples = decode(ROOT / 'melodia-proxy.mp3')
    bands = features(samples)
    similarity = self_similarity(bands)
    curve = checkerboard(similarity, KERNEL)
    del similarity

    distance = int(8.0 / (HOP / RATE))
    median = float(np.median(curve))
    for factor in (1.5, 2.0, 2.5, 3.0, 4.0):
        found = peaks(curve, factor * median, distance)
        print('factor %.1f -> %d places' % (factor, len(found)))

    # The times of the feed, and only the ones that lie inside the capture.
    songs = {}
    for row in state['feed']:
        for item in row.get('rows', []):
            if item['played'] and item['title']:
                songs[item['played']] = item
    first_epoch = blocks[0][1]
    last_epoch = blocks[-1][1]
    transitions = []
    previous = None
    for played in sorted(songs):
        if previous is not None and songs[played]['title'] != songs[previous]['title']:
            if first_epoch <= played <= last_epoch:
                transitions.append(played)
        previous = played

    best = None
    for factor in (1.5, 2.0, 2.5, 3.0, 4.0):
        found = peaks(curve, factor * median, distance)
        matched = sum(1 for played in transitions
                      if any(abs((blocks[0][1] + index * HOP / RATE) - played) < 4.0 for index in found))
        print('factor %.1f: %d places, %d of %d song changes of the feed found within 4 s'
              % (factor, len(found), matched, len(transitions)))
        if best is None or matched > best[0]:
            best = (matched, factor, found)
    matched, factor, found = best
    print()
    print('chosen factor %.1f with %d of %d song changes found' % (factor, matched, len(transitions)))

    boundaries = []
    for index in found:
        second = index * HOP / RATE
        byte_offset = int(second * RATE * 2)
        boundaries.append({'at_s': round(second, 3),
                           'host_epoch': epoch_of_block(blocks, byte_offset),
                           'strength': round(float(curve[index]), 4)})

    print()
    print('--- the song changes of the feed against the place in the audio ---')
    lags = []
    for played in transitions:
        item = songs[played]
        nearest = min(boundaries, key=lambda row: abs(row['host_epoch'] - played))
        lag = nearest['host_epoch'] - played
        lags.append(lag)
        print('  feed %-46s lag %+8.2f s' % ((item['artist'] + ' - ' + item['title'])[:46], lag))
    if lags:
        values = np.array(lags)
        print()
        print('lag min %+.2f max %+.2f spread %.2f s over %d songs'
              % (values.min(), values.max(), values.max() - values.min(), len(lags)))
        print('median %+.2f  mean %+.2f  biggest distance from the median %.2f s'
              % (float(np.median(values)), float(values.mean()),
                 float(np.max(np.abs(values - np.median(values))))))

    (ROOT / 'melodia-boundaries.json').write_text(json.dumps(
        {'factor': factor, 'boundaries': boundaries, 'feed_transitions': transitions,
         'lags': lags, 'audio_seconds': len(samples) / RATE,
         'capture_first_epoch': first_epoch, 'capture_last_epoch': last_epoch},
        ensure_ascii=False, indent=2), encoding='utf-8')
    print()
    print('written to melodia-boundaries.json')


if __name__ == '__main__':
    main()
