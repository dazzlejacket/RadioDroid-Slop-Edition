"""How far behind is the list of the songs of Ibero 90.9?

The list of the station names the moment at which every song started. This
script says how old the newest song of the list is, and how the list moves.
"""

import datetime
import json
import ssl
import sys
import urllib.request

FEED = "https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist"
CONTEXT = ssl.create_default_context()


def read():
    request = urllib.request.Request(FEED, headers={"User-Agent": "probe"})
    with urllib.request.urlopen(request, timeout=30, context=CONTEXT) as answer:
        return json.loads(answer.read().decode("utf-8"))


def main():
    rounds = int(sys.argv[1]) if len(sys.argv) > 1 else 1
    for index in range(rounds):
        now = datetime.datetime.now(datetime.timezone.utc)
        try:
            data = read()
        except Exception as failure:  # noqa: BLE001 - the point is to see it
            print("error: " + str(failure))
            continue
        songs = data.get("data") or []
        print("== " + now.strftime("%Y-%m-%d %H:%M:%S") + " UTC, songs: " + str(len(songs)))
        for song in songs[:4]:
            stamp = song.get("fecha")
            print("   " + str(stamp) + "  " + str(song.get("artista")) + " - " + str(song.get("cancion")))
        if songs:
            first = songs[0].get("fecha", "")
            for pattern in ("%d/%m/%Y %H:%M:%S", "%m/%d/%Y %H:%M:%S"):
                try:
                    moment = datetime.datetime.strptime(first, pattern).replace(
                        tzinfo=datetime.timezone.utc)
                    age = (now - moment).total_seconds()
                    print("   newest song: " + str(first) + " -> age " + str(int(age)) + " s")
                    break
                except ValueError:
                    continue


if __name__ == "__main__":
    main()
