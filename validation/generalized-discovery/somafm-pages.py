"""What does the site of SomaFM publish about the songs of a channel?

The walk of the app found the page of the list of the channels of the
station, but not the list of the songs. This script says what each of the
pages holds, so that the reader of the app can be pointed at the right one.
"""

import re
import ssl
import sys
import urllib.request

PAGES = [
    "https://somafm.com/playlist/",
    "https://somafm.com/groovesalad/",
    "https://somafm.com/groovesalad/songhistory.html",
    "https://somafm.com/songs/groovesalad.json",
]

CONTEXT = ssl.create_default_context()


def read(url):
    request = urllib.request.Request(url, headers={"User-Agent": "probe"})
    with urllib.request.urlopen(request, timeout=30, context=CONTEXT) as answer:
        return answer.read().decode("utf-8", "replace")


def main():
    for url in PAGES:
        print("== " + url)
        try:
            body = read(url)
        except Exception as failure:  # noqa: BLE001 - the point is to see it
            print("   error: " + str(failure))
            continue
        print("   bytes: " + str(len(body)))
        tables = re.findall(r"<tr[^>]*>.*?</tr>", body, re.S)
        print("   rows: " + str(len(tables)))
        for row in tables[:3]:
            cells = re.findall(r"<t[hd][^>]*>(.*?)</t[hd]>", row, re.S)
            cells = [re.sub(r"<[^>]+>", " ", cell).strip() for cell in cells]
            print("   row: " + " | ".join(cells))
        print("   names a json of songs: "
              + str(bool(re.search(r"/songs/[a-z0-9\-]+\.json", body))))
        print("   names a history: "
              + str(bool(re.search(r"songhistory", body))))


if __name__ == "__main__":
    main()
