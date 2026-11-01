"""Put the three Ibero sources and the two mounts next to each other.

The measurement answers four questions:

  1. Do the sources name the same song at the same time?
  2. How old is the newest song of a source at the moment it is read?
  3. Does the audio of the mount of the live stream carry the songs that the
     station publishes?
  4. Do the two mounts carry the same audio, or are they two programs?

    python analyze-parallel.py
"""
import datetime
import json
import pathlib
import re
import subprocess

import numpy as np

import sourcetime

ROOT = pathlib.Path(__file__).parent
RATE = 8000
FRAME_MS = 20


def load():
    return json.loads((ROOT / 'ibero-parallel.json').read_text(encoding='utf-8'))


def iso(epoch):
    return datetime.datetime.fromtimestamp(epoch, datetime.timezone.utc).isoformat()


def source_timeline(data):
    ibero = []
    for row in data['ibero_own']:
        body = row.get('body') or []
        if body:
            ibero.append((row['epoch'], body[0].get('artist'), body[0].get('song'), body[0].get('raw')))
    myradio = []
    for row in data['myradioenvivo']:
        body = row.get('body') or []
        if body:
            live = [entry for entry in body if entry.get('live')]
            entry = live[0] if live else body[0]
            myradio.append((row['epoch'], entry.get('artist'), entry.get('song'), entry.get('raw')))
    autodj = []
    for row in data['icecast']:
        for entry in (row.get('body') or []):
            if '/autodj' in (entry.get('mount') or ''):
                autodj.append((row['epoch'], entry.get('title'), entry.get('updated')))
                break
    return ibero, myradio, autodj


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


def gaps(db):
    """The places where the level falls far below the level of the stream."""
    if db.size == 0:
        return []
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
        if (end - index) * FRAME_MS >= 200:
            out.append((index + end) // 2 * FRAME_MS)
        index = end
    merged = []
    for at in out:
        if merged and at - merged[-1] < 2000:
            continue
        merged.append(at)
    return merged


def correlate(left, right, limit_seconds):
    """The best distance between two envelopes, and how good it is."""
    size = min(left.size, right.size, limit_seconds * 1000 // FRAME_MS)
    left = left[:size] - left[:size].mean()
    right = right[:size] - right[:size].mean()
    spectrum = np.fft.rfft(left) * np.conj(np.fft.rfft(right))
    correlation = np.fft.irfft(spectrum, size)
    correlation = np.concatenate((correlation[-(size - 1):], correlation))
    shifts = np.arange(-(size - 1), size)
    best = int(np.argmax(correlation))
    peak = float(correlation[best])
    noise = float(np.std(correlation))
    return {'shift_ms': int(shifts[best] * FRAME_MS),
            'peak_over_noise': round(peak / noise, 2) if noise > 0 else 0.0}


def main():
    data = load()
    ibero, myradio, autodj = source_timeline(data)
    print('window of %d seconds, polls: ibero %d, myradio %d, icecast %d'
          % (data['seconds'], len(ibero), len(myradio), len(autodj)))
    print()

    print('--- the song that every source names ---')
    for label, rows in (('ibero own', ibero), ('myradioenvivo', myradio)):
        if rows:
            epoch, artist, song, raw = rows[0]
            print('  %-16s %s  %s - %s   (raw %r)' % (label, iso(epoch), artist, song, raw))
    if autodj:
        epoch, title, updated = autodj[0]
        print('  %-16s %s  %r   (updated %r)' % ('autodj mount', iso(epoch), title, updated))
    print()

    print('--- how the newest song of the station changes ---')
    seen = []
    for epoch, artist, song, raw in ibero:
        if not seen or seen[-1][1] != song:
            seen.append((epoch, song))
    for epoch, song in seen:
        print('  %s  %s' % (iso(epoch), song))
    print()

    print('--- how old is the newest song of the station? ---')
    ages = []
    for epoch, artist, song, raw in ibero:
        start, ambiguity = sourcetime.resolve(raw, epoch)
        if start:
            ages.append(epoch - start)
    if ages:
        print('  at the moment of the reading the newest song is %.0f..%.0f s old'
              % (min(ages), max(ages)))
    print()

    print('--- do the sources name the same songs? ---')
    ibero_songs = set()
    for epoch, artist, song, raw in ibero:
        ibero_songs.add((song or '').strip().lower())
    myradio_songs = set()
    for epoch, artist, song, raw in myradio:
        myradio_songs.add((song or '').strip().lower())
    print('  songs named by the station: %d, by the third party: %d, in both: %d'
          % (len(ibero_songs), len(myradio_songs), len(ibero_songs & myradio_songs)))
    print()

    print('--- do the two mounts carry the same audio? ---')
    live_file = data['live'].get('audio_file')
    autodj_file = data['autodj'].get('audio_file')
    result = {}
    if live_file and autodj_file:
        live = envelope(decode(ROOT / live_file))
        auto = envelope(decode(ROOT / autodj_file))
        control = correlate(live, live, 120)
        same = correlate(live, auto, 120)
        live_gaps = gaps(live)
        auto_gaps = gaps(auto)
        matched = []
        for gap in live_gaps:
            nearest = min(auto_gaps, key=lambda other: abs(other - gap), default=None)
            if nearest is not None and abs(nearest - gap) < 1500:
                matched.append((gap, nearest))
        result = {'control_peak_over_noise': control['peak_over_noise'],
                  'control_shift_ms': control['shift_ms'],
                  'peak_over_noise': same['peak_over_noise'],
                  'shift_ms': same['shift_ms'],
                  'live_gaps': len(live_gaps), 'autodj_gaps': len(auto_gaps),
                  'matched_gaps': len(matched),
                  'live_gap_times': live_gaps[:40], 'autodj_gap_times': auto_gaps[:40]}
        print('  control (the live mount against itself): peak over noise %.2f at %d ms'
              % (control['peak_over_noise'], control['shift_ms']))
        print('  live mount against the autodj mount: peak over noise %.2f at %d ms'
              % (same['peak_over_noise'], same['shift_ms']))
        print('  song changes: live %d, autodj %d, of which %d lie on the same place'
              % (len(live_gaps), len(auto_gaps), len(matched)))
        verdict = ('the same audio' if same['peak_over_noise'] > 0.5 * control['peak_over_noise']
                   else 'two different programs')
        result['verdict'] = verdict
        print('  verdict: %s' % verdict)
    print()

    out = {'ibero': ibero, 'myradioenvivo': myradio, 'autodj': autodj, 'comparison': result}
    (ROOT / 'ibero-analysis.json').write_text(json.dumps(out, ensure_ascii=False, indent=2),
                                              encoding='utf-8')


if __name__ == '__main__':
    main()
