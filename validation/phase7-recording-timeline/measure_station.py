"""
The measurement of a radio station.

The stream is read the way the app reads it: with the header that asks for
the metadata of the stream. The script writes down

  * the number of the bytes of the audio between two blocks of the metadata,
  * the place in the stream at which every song begins,
  * the length of every song,
  * the number of the bits of the audio in a second.

The place of a song is the place at which the station announced it, less
half of the distance between two blocks of the metadata: the station says
the name of the song that is playing in every block, and a song that begins
between two blocks is only noticed at the block that follows it.

The result is written as JSON, so that it can be put into the evidence of
the workspace.

    python measure_station.py <name> <url> <seconds> <out.json>
"""

import json
import re
import socket
import sys
import time
from urllib.parse import urlparse

OUT = "station-measurement.json"
NAME = "the station"
SECONDS = 90


def open_the_stream(url):
    """Opens the stream and asks for the metadata."""
    parts = urlparse(url)
    port = parts.port or (443 if parts.scheme == "https" else 80)
    host = parts.hostname
    path = parts.path or "/"
    if parts.query:
        path = path + "?" + parts.query
    request = (
        "GET %s HTTP/1.0\r\n"
        "Host: %s\r\n"
        "User-Agent: RadioDroid\r\n"
        "Icy-MetaData: 1\r\n"
        "Accept: */*\r\n"
        "Connection: close\r\n"
        "\r\n" % (path, parts.netloc)
    )
    sock = socket.create_connection((host, port), timeout=20)
    if parts.scheme == "https":
        import ssl
        sock = ssl.create_default_context().wrap_socket(sock, server_hostname=host)
    sock.sendall(request.encode("ascii"))
    return sock


def read_the_head(sock):
    """Reads the head of the answer and gives the metadata interval back."""
    head = b""
    while b"\r\n\r\n" not in head:
        piece = sock.recv(1024)
        if not piece:
            break
        head += piece
    text = head.decode("iso-8859-1", "replace")
    interval = 0
    match = re.search(r"icy-metaint:\s*(\d+)", text, re.IGNORECASE)
    if match:
        interval = int(match.group(1))
    # The socket can bring the first bytes of the audio with the head of the
    # answer. Those bytes belong to the stream, and the frames of the
    # metadata are counted from the first of them.
    marker = head.find(b"\r\n\r\n")
    rest = head[marker + 4:] if marker >= 0 else b""
    return rest, text, interval


def parse_the_metadata(block):
    """Reads the names of the song out of a block of the metadata."""
    result = {}
    try:
        text = block.decode("iso-8859-1", "replace")
    except Exception:
        return result
    for piece in text.split(";"):
        if "=" in piece:
            key, value = piece.split("=", 1)
            value = value.strip()
            if len(value) >= 2 and value[0] == "'" and value[-1] == "'":
                value = value[1:-1]
            result[key.strip().lower()] = value
    return result


def main():
    global NAME, SECONDS, OUT
    if len(sys.argv) > 1:
        NAME = sys.argv[1]
    url = sys.argv[2] if len(sys.argv) > 2 else "http://noasrv.caster.fm:10182/live"
    if len(sys.argv) > 3:
        SECONDS = int(sys.argv[3])
    if len(sys.argv) > 4:
        OUT = sys.argv[4]

    started = time.time()
    sock = open_the_stream(url)
    rest, head_text, interval = read_the_head(sock)
    if interval <= 0:
        print("The station sends no metadata.", file=sys.stderr)

    audio_bytes = 0
    songs = []
    last_title = None
    blocks_with_a_title = 0
    total = 0
    buffer = rest
    deadline = started + SECONDS

    while time.time() < deadline:
        try:
            piece = sock.recv(16384)
        except socket.timeout:
            break
        if not piece:
            break
        total += len(piece)

        if interval > 0:
            buffer += piece
            while len(buffer) >= interval + 16:
                audio = buffer[:interval]
                length_byte = buffer[interval]
                block_length = length_byte * 16
                if len(buffer) < interval + 1 + block_length:
                    break
                block = buffer[interval + 1:interval + 1 + block_length]
                buffer = buffer[interval + 1 + block_length:]

                audio_bytes += len(audio)
                now = time.time() - started
                info = parse_the_metadata(block)
                title = info.get("streamtitle", "")
                if title:
                    blocks_with_a_title += 1
                    if title != last_title:
                        songs.append({
                            "title": title,
                            "bytes": audio_bytes,
                            "at_seconds": round(now, 3),
                        })
                        last_title = title
        else:
            audio_bytes += len(piece)

    sock.close()
    elapsed = time.time() - started

    # The bit rate of the stream, measured with the bytes and the time.
    bitrate_kbps = round((audio_bytes * 8.0) / max(elapsed, 0.001) / 1000.0, 1)

    # The place of every song: the place at which it was noticed, less half
    # of the distance between two blocks. The bit rate is given in kilobits
    # per second, and the places are counted in bytes, so the number of the
    # bytes in a millisecond is the bit rate divided by eight.
    bytes_per_ms = max(bitrate_kbps / 8.0, 0.001)
    uncertainty_ms = 0.0
    if interval > 0:
        uncertainty_ms = round((interval / 2.0) / bytes_per_ms, 1)

    for index, song in enumerate(songs):
        song["place_bytes"] = max(0, song["bytes"] - (interval // 2))
        song["place_seconds"] = round(song["place_bytes"] / bytes_per_ms / 1000.0, 3)
        if index > 0:
            song["length_seconds"] = round(
                song["place_seconds"] - songs[index - 1]["place_seconds"], 3)

    result = {
        "station": NAME,
        "stream": url,
        "measured_at": time.strftime("%Y-%m-%dT%H:%M:%S"),
        "seconds_read": round(elapsed, 1),
        "audio_bytes": audio_bytes,
        "bitrate_kbps": bitrate_kbps,
        "metadata_interval_bytes": interval,
        "uncertainty_of_a_song_ms": uncertainty_ms,
        "blocks_with_a_title": blocks_with_a_title,
        "songs": songs,
        "response_head": head_text.split("\r\n\r\n")[0][:800],
    }

    with open(OUT, "w", encoding="utf-8") as out:
        json.dump(result, out, indent=2, ensure_ascii=False)

    print(json.dumps({k: v for k, v in result.items() if k != "songs"},
                     indent=2, ensure_ascii=False))
    for song in songs:
        print("  %8.3f s  %s" % (song.get("place_seconds", 0.0), song["title"]))


if __name__ == "__main__":
    main()
