"""Walk the search of the app by hand, to see where it stops.

The app looks for the place that names the songs in this order: the platform
of the stream, then the site of the station, then a service outside of it.
This script walks the same steps and prints every place that is read, so that
the place where the walk goes wrong can be seen.
"""
import json
import re
import sys
import urllib.error
import urllib.parse
import urllib.request

UA = "RadioDroid2 generalized discovery validation"

SONG_WORDS = ["playlist", "play-list", "nowplaying", "now-playing", "now_playing", "songlist",
              "song-list", "tracklist", "currentsong", "current-song", "current_song", "reproduccion",
              "canciones", "cancion", "sonido", "ahora", "en-directo", "musica", "musik", "jetzt",
              "aktuell", "titel", "cancao", "tocando", "lied", "melodia", "recientes", "reciente",
              "recent", "recently", "history", "historial", "programacion", "now-on-air", "on-air"]
DATA_WORDS = ["playlist", "nowplaying", "now-playing", "now_playing", "songlist", "song-list",
              "tracklist", "currentsong", "current-song", "current_song", "admin-ajax", "ajax",
              "api", "json", "xml", "reproduccion", "canciones", "cancion", "sonido", "ahora",
              "metadata", "playing", "titulo", "cancao", "tocando", "song", "track"]
URL_PATTERN = re.compile(r"(?:https?:)?//[^\s\"'<>\\)]+|[\"']((?:https?:)?[^\"'\s<>]+)[\"']")


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": UA,
                                                   "Accept": "application/json,application/xml,text/html"})
    with urllib.request.urlopen(request, timeout=8) as response:
        return response.read().decode("utf-8", "replace"), response.headers.get("Content-Type", "")


def places(html, base, words, limit=8):
    out = []
    seen = set()
    for match in URL_PATTERN.finditer(html.replace("\\/", "/")):
        raw = match.group(1) or match.group(0)
        raw = raw.strip()
        if raw.startswith("//"):
            raw = "https:" + raw
        if not raw or raw.startswith(("data:", "mailto:", "javascript:", "#", "tel:")):
            continue
        url = urllib.parse.urljoin(base, raw)
        if url in seen:
            continue
        low = url.lower()
        if not any(word in low for word in words):
            continue
        seen.add(url)
        out.append(url)
        if len(out) >= limit:
            break
    return out


def main():
    stream = sys.argv[1]
    home = sys.argv[2]
    print("stream:", stream)
    print("home:  ", home)

    # The platform of the stream.
    parts = urllib.parse.urlsplit(stream)
    print()
    print("--- the platform of the stream ---")
    for path in ("/status-json.xsl", "/statistics", "/api/nowplaying"):
        url = urllib.parse.urlunparse((parts.scheme, parts.netloc, path, "", "", ""))
        try:
            body, kind = fetch(url)
            print("   %-58s %6d bytes  %s" % (url, len(body), kind))
            if "status-json" in path:
                data = json.loads(body)
                for source in (data.get("icestats") or {}).get("source") or []:
                    print("        mount=%s title=%r" % (source.get("listenurl"), source.get("title")))
        except Exception as exc:
            print("   %-58s ERR %s" % (url, exc))

    # The site of the station.
    print()
    print("--- the site of the station ---")
    try:
        body, kind = fetch(home)
        print("   home %d bytes %s" % (len(body), kind))
    except Exception as exc:
        print("   home ERR", exc)
        return
    data_places = places(body, home, DATA_WORDS)
    song_places = places(body, home, SONG_WORDS)
    print("   data places found on the home page:")
    for url in data_places:
        print("      ", url)
    print("   song places found on the home page:")
    for url in song_places:
        print("      ", url)

    queue = list(data_places) + list(song_places)
    visited = set()
    documents = 1
    while queue and documents < 9:
        url = queue.pop(0)
        if url in visited:
            continue
        visited.add(url)
        try:
            page, kind = fetch(url)
            documents += 1
            print("   read %-70s %6d bytes %s" % (url[:70], len(page), kind))
        except Exception as exc:
            print("   read %-70s ERR %s" % (url[:70], exc))
            continue
        for inner in places(page, url, DATA_WORDS, 4):
            if inner not in visited:
                queue.append(inner)


if __name__ == "__main__":
    main()
