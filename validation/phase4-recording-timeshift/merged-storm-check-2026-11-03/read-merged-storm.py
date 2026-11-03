import io
import json
import os

# Reads the file of the session of the storm in the build of the merge and
# prints the numbers in the form the report uses.

HERE = os.path.dirname(os.path.abspath(__file__))
SESS = os.path.join(HERE, "sessions-merged-storm")


def num(d, k, default=0):
    v = (d.get("metrics") or {}).get(k, default)
    try:
        return int(v)
    except (TypeError, ValueError):
        return default


def main():
    path = os.path.join(SESS, "merged-storm.json")
    if not os.path.exists(path):
        print("the file of the session is not there: " + path)
        for name in sorted(os.listdir(SESS)) if os.path.isdir(SESS) else []:
            print("   " + name)
        return
    d = json.load(io.open(path, encoding="utf-8"))
    m = d.get("metrics") or {}
    dur = num(d, "duration_ms")
    total = num(d, "measured_seconds") * 1000
    bytes_ = num(d, "bytes")
    rate = (bytes_ / (total / 1000.0)) if total else 0
    rendered = num(d, "rendered_progress_ms")
    pids = []
    for r in d.get("readings") or []:
        pid = str(r.get("pid"))
        if pid not in pids:
            pids.append(pid)
    lines = d.get("all_lines") or []
    print("=== the session of the storm in the build of the merge")
    print("   station          :", d.get("station"))
    print("   log window       :", lines[0][:14] if lines else "?", "->", lines[-1][:14] if lines else "?")
    print("   pids             :", pids)
    print("   readers (max)    :", d.get("max_readers"))
    print("   duration         : %d ms (%d s measured)" % (dur, num(d, "measured_seconds")))
    print("   bytes            : %d  (%.0f a second)" % (bytes_, rate))
    print("   buffering events : %d (%s ms)" % (num(d, "buffering_events"), m.get("buffering_total_ms")))
    print("   underruns        :", m.get("audio_underruns"))
    print("   position jumps   :", num(d, "position_jumps"))
    print("   errors / stalls  :", num(d, "errors"), "/", num(d, "stalls"))
    print("   reconnects       :", num(d, "reconnects"), "(successes:", m.get("reconnect_successes"), ")")
    print("   first audio      :", m.get("first_audio_ms"), "ms")
    print("   rendered         : %d ms of %d ms (%.0f %%)" % (rendered, total, 100.0 * rendered / total if total else 0))
    print("   playback_loops   :", m.get("playback_loops"), "(the field of the reliability phase)")
    errs = d.get("error_lines") or []
    if errs:
        print("   error lines      :")
        for line in errs[:5]:
            print("      " + str(line)[:120])


if __name__ == "__main__":
    main()
