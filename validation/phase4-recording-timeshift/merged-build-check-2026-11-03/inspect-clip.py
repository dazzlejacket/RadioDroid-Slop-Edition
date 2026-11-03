import io, sys
d = io.open(sys.argv[1], "rb").read()
def show(off, n):
    chunk = d[off:off+n]
    hexs = " ".join("%02x" % b for b in chunk)
    txt = "".join(chr(b) if 32 <= b < 127 else "." for b in chunk)
    print("at %6d: %s" % (off, hexs))
    print("          %s" % txt)
show(0, 64)
show(188*1, 32)
show(188*2, 32)