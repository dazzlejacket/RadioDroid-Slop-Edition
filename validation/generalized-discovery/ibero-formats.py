"""Show every entry of the Ibero feed with the two possible readings.

The feed writes its times in more than one way. The question is which way
belongs to which entry, and the order of the list is the clue: the list is
written from the newest song to the oldest one.
"""
import datetime
import json
import time
import urllib.request

UA = "RadioDroid2 generalized discovery validation"


def get(url):
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=20) as response:
        return json.loads(response.read().decode("utf-8", "replace"))


now = time.time()
print("now UTC:", datetime.datetime.now(datetime.timezone.utc).isoformat())
data = get("https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist")["data"]
print("entries:", len(data))
print()
print("%-3s %-22s %-22s %-22s %-22s" % ("#", "raw", "dd/MM UTC", "MM/dd local(-4)", "song"))
for index, entry in enumerate(data):
    raw = entry.get("fecha") or ""
    parts = raw.split(" ")[0].split("/")
    clock = raw.split(" ")[1]
    hms = list(map(int, clock.split(":")))
    year = int(parts[2])
    first, second = int(parts[0]), int(parts[1])
    readings = []
    for label, day, month in (("dd/MM", first, second), ("MM/dd", second, first)):
        for zone_label, offset in (("UTC", 0), ("-0400", -4)):
            try:
                moment = datetime.datetime(year, month, day, *hms,
                                           tzinfo=datetime.timezone(datetime.timedelta(hours=offset)))
            except ValueError:
                continue
            readings.append("%s %s -> %s" % (label, zone_label,
                                             moment.strftime("%m-%d %H:%M:%S")))
    print("%-3d %-22s %-58s %s" % (index, raw, " | ".join(readings),
                                   (entry.get("artista") or "")[:14] + " - " + (entry.get("cancion") or "")[:18]))
