"""Look at the sites of the stations of the matrix and find the places that
may hold the songs.

The rules are the ones of the app: only the links of the site itself, only
the places whose name says that they may hold songs, and the places that
name a list of songs come first.
"""
import re
import sys
import urllib.parse
import urllib.request

UA = "RadioDroid2 generalized discovery validation"
SONG_WORDS = ["playlist", "nowplaying", "now-playing", "songlist", "tracklist", "songs",
              "song", "canciones", "cancion", "reproduccion", "sonido", "ahora", "musica",
              "played", "playing", "track", "metadata", "titulo", "history", "recent",
              "recientes", "programacion", "onair", "on-air", "live-info", "now"]
DATA_WORDS = SONG_WORDS + ["api", "json", "xml", "ajax", "admin-ajax", "data", "feed"]

HOMES = [
    ("SomaFM", "https://somafm.com/groovesalad/"),
    ("SomaFM main", "https://somafm.com/"),
    ("Radio Paradise", "https://radioparadise.com/"),
    ("Radio Caprice", "http://radcap.ru/"),
    ("KEXP", "https://www.kexp.org/"),
    ("Antenne Bayern", "https://www.antenne.de/programm/empfang/antenne-bayern-hoeren-internet"),
    ("FIP", "https://www.fip.fr/"),
    ("Radio Nova", "https://www.nova.fr/"),
    ("Jazz Radio", "https://www.jazzradio.fr/"),
    ("Flux FM", "https://www.fluxfm.de/"),
    ("NTS", "https://www.nts.live/"),
    ("KCRW", "https://www.kcrw.com/"),
    ("Radio Swiss Jazz", "https://www.radioswissjazz.ch/"),
    ("Triple J", "https://www.abc.net.au/triplej/"),
]


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=12) as response:
        return response.read().decode("utf-8", "replace")


def places(html, base):
    out = []
    seen = set()
    for match in re.finditer(r'(?is)<(?:a|link)\b[^>]*href="([^"]+)"', html):
        raw = match.group(1).strip()
        if not raw or raw.startswith(("data:", "mailto:", "javascript:", "#", "tel:")):
            continue
        url = urllib.parse.urljoin(base, raw)
        if url in seen:
            continue
        seen.add(url)
        out.append(url)
    return out


def main():
    for name, home in HOMES:
        print("==", name, home)
        try:
            body = fetch(home)
        except Exception as exc:
            print("   ERR", exc)
            continue
        found = [url for url in places(body, home)
                 if any(word in url.lower() for word in DATA_WORDS)]
        for url in found[:10]:
            print("   ", url)
        if not found:
            print("    (no place with a name that says of songs)")
        print()


if __name__ == "__main__":
    main()
