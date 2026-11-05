"""Dumps the raw blocks of the metadata of the Ibero 90.9 stream."""
import re
import socket
import time

sock = socket.create_connection(("noasrv.caster.fm", 10182), timeout=20)
sock.sendall(b"GET /live HTTP/1.0\r\nHost: noasrv.caster.fm:10182\r\n"
             b"User-Agent: RadioDroid\r\nIcy-MetaData: 1\r\n\r\n")
head = b""
while b"\r\n\r\n" not in head:
    head += sock.recv(1024)
rest = head[head.find(b"\r\n\r\n") + 4:]
interval = int(re.search(rb"icy-metaint:\s*(\d+)", head, re.I).group(1))
print("interval:", interval)

buf = rest
audio = 0
shown = 0
deadline = time.time() + 25
while time.time() < deadline and shown < 8:
    buf += sock.recv(16384)
    while len(buf) >= interval + 1:
        length_byte = buf[interval]
        block_length = length_byte * 16
        if len(buf) < interval + 1 + block_length:
            break
        block = buf[interval + 1:interval + 1 + block_length]
        buf = buf[interval + 1 + block_length:]
        audio += interval
        print("audio=%d len=%d block=%r" % (audio, block_length, block[:160]))
        shown += 1
sock.close()
