"""What does the page of a channel of SomaFM name?

The walk of the app starts at the page of the channel and looks for the
place that names the songs. This script lists the links of that page, so
that the walk of the app can be compared with what the page offers.
"""

import re
import ssl
import sys
import urllib.request

CONTEXT = ssl.create_default_context()

WORDS = ("song", "recent", "chart", "history", "json", "api", "play", "playlist")


def read(url):
    request = urllib.request.Request(url, headers={"User-Agent": "probe"})
    with urllib.request.urlopen(request, timeout=30, context=CONTEXT) as answer:
        return answer.read().decode("utf-8", "replace")


def main():
    for url in sys.argv[1:] or ["https://somafm.com/groovesalad/"]:
        print("== " + url)
        try:
            body = read(url)
        except Exception as failure:  # noqa: BLE001 - the point is to see it
            print("   error: " + str(failure))
            continue
        links = sorted(set(re.findall(r'href="([^"]+)"', body)))
        print("   links: " + str(len(links)))
        for link in links:
            if any(word in link.lower() for word in WORDS):
                print("   " + link)
        for script in re.findall(r'<script[^>]*>(.{0,400})', body, re.S):
            if ".json" in script:
                print("   script names a json: "
                      + " ".join(script.split())[:200])


if __name__ == "__main__":
    main()
