"""What do the pages of the site of Ibero 90.9 say about the stream?

The station publishes the songs that it plays, and the site of the station
has a page of its own player. That page names the mount of the stream. This
script says which page names the stream, so that the proof of the identity
of the station is known.
"""

import re
import ssl
import sys
import urllib.request

PAGES = [
    "https://ibero909.fm/",
    "https://ibero909.fm/playlist/",
    "https://ibero909.fm/radio-player/",
    "https://ibero909.fm/programacion/",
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
            html = read(url)
        except Exception as failure:  # noqa: BLE001 - the point is to see it
            print("   error: " + str(failure))
            continue
        print("   bytes: " + str(len(html)))
        print("   names the host of the stream: " + str("noasrv" in html))
        sources = re.findall(r"<source[^>]*>", html)
        print("   sources: " + " | ".join(sources[:4]))
        players = sorted(set(re.findall(r'href="([^"]*player[^"]*)"', html)))
        print("   links to a player: " + " | ".join(players[:6]))
        print("   names the feed of the songs: " + str("get_radio_playlist" in html))


if __name__ == "__main__":
    main()
