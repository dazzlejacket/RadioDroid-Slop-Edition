#!/usr/bin/env python3
"""Mock stream + scrobble endpoint for the QA package on the real phone.

Runs on 127.0.0.1:8099 and is reached through `adb reverse tcp:8099 tcp:8099`.
It only sends synthesized audio and records the scrobble requests it receives.
It never touches the data of the regular RadioDroid package.
"""
import json
import os
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

OUT = os.path.dirname(os.path.abspath(__file__))
LOG = os.path.join(OUT, "qa_server_requests.jsonl")
lock = threading.Lock()

FRAME_HEADER = b"\xff\xfb\x90\x00"
FRAME_SIZE = 417
FRAME_BODY = FRAME_HEADER + b"\x00" * (FRAME_SIZE - len(FRAME_HEADER))
ICY_METAINT = 16000
RATE = 16000
SONG_SECONDS = float(os.environ.get("QA_SONG_SECONDS", "25"))


def log(entry):
    with lock:
        with open(LOG, "a", encoding="utf-8") as handle:
            handle.write(json.dumps(entry) + "\n")
            handle.flush()


def metadata_block(text):
    payload = "StreamTitle='%s';" % text
    raw = payload.encode("utf-8")
    blocks = (len(raw) + 15) // 16
    return bytes([blocks]) + raw.ljust(blocks * 16, b"\x00")


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.0"

    def log_message(self, fmt, *args):
        pass

    def do_POST(self):
        path = urlparse(self.path).path
        length = int(self.headers.get("Content-Length", "0"))
        body = self.rfile.read(length).decode("utf-8", errors="replace")
        if path == "/1/submit-listens":
            log({"kind": "listenbrainz", "t": time.time(),
                 "authorization": self.headers.get("Authorization", ""),
                 "content_type": self.headers.get("Content-Type", ""),
                 "body": body})
            answer = b'{"status":"ok"}'
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(answer)))
            self.end_headers()
            self.wfile.write(answer)
            return
        if path.startswith("/2.0"):
            log({"kind": "lastfm", "t": time.time(), "method": "POST",
                 "path": self.path, "body": body})
            answer = b'{"nowplaying":{"artist":{"#text":"ok"}},"scrobbles":{"@attr":{"accepted":1}}}'
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(answer)))
            self.end_headers()
            self.wfile.write(answer)
            return
        self.send_response(404)
        self.end_headers()

    def do_GET(self):
        parsed = urlparse(self.path)
        path = parsed.path
        if path.startswith("/2.0"):
            params = {k: v[0] for k, v in parse_qs(parsed.query).items()}
            log({"kind": "lastfm", "t": time.time(), "method": params.get("method", ""),
                 "params": params})
            answer = (b'{"nowplaying":{"artist":{"#text":"ok"}}}'
                      if params.get("method") == "track.updateNowPlaying"
                      else b'{"scrobbles":{"@attr":{"accepted":1}}}')
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(answer)))
            self.end_headers()
            self.wfile.write(answer)
            return
        if path in ("/stream/qa", "/stream/stable"):
            log({"kind": "stream", "t": time.time(), "path": path})
            self.send_response(200)
            self.send_header("Content-Type", "audio/mpeg")
            self.send_header("Cache-Control", "no-cache")
            self.send_header("Connection", "close")
            self.send_header("icy-metaint", str(ICY_METAINT))
            self.send_header("icy-name", "QA Mock Stream")
            self.send_header("icy-br", "128")
            self.end_headers()
            started = time.time()
            written = 0
            position = 0
            frames = FRAME_BODY * 64
            try:
                while True:
                    period = b""
                    while len(period) < ICY_METAINT:
                        piece = frames[position:position + (ICY_METAINT - len(period))]
                        if not piece:
                            position = 0
                            continue
                        position += len(piece)
                        period += piece
                    target = started + written / float(RATE)
                    delay = target - time.time()
                    if delay > 0:
                        time.sleep(delay)
                    self.wfile.write(period)
                    if path == "/stream/stable":
                        title = "QA Artist - QA Song"
                    else:
                        song = int((time.time() - started) // SONG_SECONDS) + 1
                        title = "QA Artist %02d - QA Song %02d" % (song, song)
                    self.wfile.write(metadata_block(title))
                    self.wfile.flush()
                    written += len(period)
            except (BrokenPipeError, ConnectionResetError, OSError):
                return
        if path == "/health":
            answer = b"ok"
            self.send_response(200)
            self.send_header("Content-Length", str(len(answer)))
            self.end_headers()
            self.wfile.write(answer)
            return
        self.send_response(404)
        self.end_headers()


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8099
    if os.path.exists(LOG):
        os.remove(LOG)
    server = ThreadingHTTPServer(("127.0.0.1", port), Handler)
    server.daemon_threads = True
    print("QA mock server on http://127.0.0.1:%d/" % port, flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
