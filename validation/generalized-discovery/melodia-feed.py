"""How fresh is the list of the songs of Melodia Stereo?

The app ships with the address of the list of the station, because the
station does not publish a list of its own. The list comes from a service
outside of the station, and the service puts it behind a cache. This script
says how old the newest song of the list is, and what the cache answers, so
that the reason why the app finds nothing for this station can be seen.

The window of freshness of the app is six minutes
(MetadataFreshness.MAX_AGE_MS). A list whose newest song is older than that
is not published, and that is the rule, not a failure.
"""

import datetime
import json
import sys
import time
import urllib.request

FEED = "https://api.instant.audio/data/playlist/11/melodia"
HEADERS = {
    "User-Agent": "okhttp/4.12.0",
    "Accept": "application/json,application/xml,text/xml,text/html",
    "Cache-Control": "no-cache",
}


def read():
    request = urllib.request.Request(FEED, headers=HEADERS)
    with urllib.request.urlopen(request, timeout=30) as answer:
        body = answer.read().decode("utf-8")
        cache = answer.headers.get("Cache-Control", "")
        status = answer.headers.get("CF-Cache-Status", "")
        return json.loads(body), cache, status


def main():
    rounds = int(sys.argv[1]) if len(sys.argv) > 1 else 1
    interval = int(sys.argv[2]) if len(sys.argv) > 2 else 0
    report = []
    for index in range(rounds):
        now = datetime.datetime.now(datetime.timezone.utc)
        try:
            data, cache, status = read()
        except Exception as failure:  # noqa: BLE001 - the point is to see it
            print("error: " + str(failure))
            continue
        rows = data.get("result") or []
        newest = None
        for row in rows:
            stamp = row.get("track_played", 0)
            if newest is None or stamp > newest:
                newest = stamp
        age = -1
        if newest:
            age = int((now - datetime.datetime.fromtimestamp(newest, datetime.timezone.utc)).total_seconds())
        print("== " + now.strftime("%Y-%m-%d %H:%M:%S") + " UTC, rows: " + str(len(rows))
              + ", newest: " + str(newest) + ", age: " + str(age) + " s")
        print("   cache-control: " + cache + ", cf-cache-status: " + status)
        if newest:
            for row in rows:
                if row.get("track_played") == newest:
                    print("   song: " + str(row.get("track_artist")) + " - " + str(row.get("track_title")))
        report.append({
            "observed": now.strftime("%Y-%m-%d %H:%M:%S"),
            "rows": len(rows),
            "newest": newest,
            "ageSeconds": age,
            "cacheControl": cache,
            "cfCacheStatus": status,
        })
        if interval > 0 and index + 1 < rounds:
            time.sleep(interval)
    with open("melodia-feed.json", "w", encoding="utf-8") as target:
        json.dump(report, target, indent=2)
    print("report: melodia-feed.json")


if __name__ == "__main__":
    main()
