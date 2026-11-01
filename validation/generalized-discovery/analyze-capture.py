"""Look at one captured radio stream and say what it carries.

The question is whether a stream without a name can still be lined up with a
list of songs that somebody else publishes. Two things are measured:

  1. the names that the stream itself sends (ICY and ID3);
  2. the loudness of the stream, taken from the size of the frames of the
     MP3, because a silent passage is written with fewer bits than music.

The second one is the only safe way to find a song change in a stream that
says nothing: the bytes are already there, nothing of the playback has to be
changed.
"""
import json
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).parent
ICY_TITLE = re.compile(rb"StreamTitle='([^']*)'")
ICY_ARTIST = re.compile(rb"StreamArtist='([^']*)'")
ID3_TITLE = re.compile(rb"TIT2(.{0,40})", re.DOTALL)


def icy_names(data):
    titles = [m.group(1).decode('utf-8', 'replace') for m in ICY_TITLE.finditer(data)]
    artists = [m.group(1).decode('utf-8', 'replace') for m in ICY_ARTIST.finditer(data)]
    return titles, artists


def id3_names(data):
    out = []
    for match in re.finditer(rb"ID3", data):
        start = match.start()
        chunk = data[start:start + 512]
        for tag in (b"TIT2", b"TPOS", b"TPE1"):
            if tag in chunk:
                out.append(tag.decode('ascii') + "@" + str(start))
                break
    return out


def mp3_frames(data):
    """The sizes of the frames of the MP3, with the time of every frame."""
    # A frame starts with eleven bits of 1. Look for the first one.
    index = 0
    limit = min(len(data), 4 * 1024 * 1024)
    while index < limit:
        if data[index] == 0xFF and (data[index + 1] & 0xE0) == 0xE0:
            break
        index += 1
    if index >= limit:
        return []
    bitrate_index = (data[index + 2] >> 4) & 0x0F
    sample_index = (data[index + 2] >> 2) & 0x03
    bitrates = [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0]
    rates = [44100, 48000, 32000, 0]
    bitrate = bitrates[bitrate_index] * 1000
    rate = rates[sample_index]
    padding = (data[index + 2] >> 1) & 0x01
    if bitrate == 0 or rate == 0:
        return []
    samples = 1152
    frame_bytes = int((samples / 8.0) * bitrate / rate) + padding
    frames = []
    at = index
    while at + frame_bytes <= len(data):
        frames.append((at, frame_bytes))
        at += frame_bytes
    return frames


def envelope(data, frames, bucket_ms=250):
    """The number of bytes per bucket. A quiet passage uses fewer bytes."""
    if not frames:
        return []
    bitrate = None
    out = []
    bucket = bucket_ms
    index = 0
    start = frames[0][0]
    while index < len(frames):
        end = index
        limit = start + bucket
        while end < len(frames) and frames[end][0] < limit:
            end += 1
        span = frames[end - 1][0] + frames[end - 1][1] - frames[index][0] if end > index else 0
        out.append({'t_ms': round((frames[index][0] - start) * 1000.0 / (len(data) / max(1, len(frames)) / 1000.0), 1),
                    'bytes': span})
        index = end
    return out


def analyse(path):
    data = pathlib.Path(path).read_bytes()
    titles, artists = icy_names(data)
    frames = mp3_frames(data)
    result = {'file': pathlib.Path(path).name, 'bytes': len(data),
              'icy_titles': titles[:40], 'icy_artists': artists[:40],
              'icy_title_count': len(titles), 'icy_artist_count': len(artists),
              'id3_tags': id3_names(data)[:10], 'id3_count': len(id3_names(data)),
              'mp3_frame_count': len(frames),
              'frame_bytes': frames[0][1] if frames else 0}
    return result, data, frames


def main():
    for arg in sys.argv[1:]:
        result, data, frames = analyse(arg)
        print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
