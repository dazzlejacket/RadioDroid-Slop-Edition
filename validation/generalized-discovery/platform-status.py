"""Ask the platforms of the stations of the matrix for their status.

The platform of a stream names the mount of the stream. The app only uses the
name when the mount in the status is exactly the stream of the station.
"""
import json
import sys
import urllib.request

UA = "RadioDroid2 generalized discovery validation"


def get(url):
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=12) as response:
        return response.read().decode("utf-8", "replace")


CASES = [
    ("FIP", "http://icecast.radiofrance.fr/fip-hifi.aac"),
    ("Radio Nova", "https://novazz.ice.infomaniak.ch/novazz-128.mp3"),
    ("Jazz Radio", "https://jazzradio.ice.infomaniak.ch/jazzradio-high.mp3"),
    ("Antenne Bayern", "http://mp3channels.webradio.antenne.de/antenne"),
    ("Flux FM", "https://fluxfm.streamabc.net/flx-fluxfmberlin-mp3-128-5859"),
    ("Radio Swiss Jazz", "http://stream.srg-ssr.ch/m/rsj/mp3_128"),
    ("SomaFM", "https://ice1.somafm.com/groovesalad-128-mp3"),
    ("NTS", "http://stream-relay-geo.ntslive.net/stream"),
    ("Radio Caprice", "http://79.120.39.202:9125/"),
]


def show(name, stream):
    import urllib.parse
    parts = urllib.parse.urlsplit(stream)
    origin = "%s://%s" % (parts.scheme, parts.netloc)
    print("==", name, stream)
    for path in ("/status-json.xsl", "/statistics?json=1", "/api/nowplaying"):
        url = origin + path
        try:
            body = get(url)
            print("   %-52s %6d bytes" % (url, len(body)))
            if "json" in path and body.startswith("{"):
                data = json.loads(body)
                sources = (data.get("icestats") or {}).get("source") or []
                if isinstance(sources, dict):
                    sources = [sources]
                for source in sources:
                    print("        mount=%r title=%r" % (source.get("listenurl"), source.get("title")))
                if data.get("now_playing"):
                    playing = data["now_playing"]
                    print("        now_playing:", json.dumps(playing)[:220])
                if data.get("source"):
                    print("        source:", json.dumps(data["source"])[:220])
        except Exception as exc:
            print("   %-52s ERR %s" % (url, exc))
    print()


for name, stream in CASES:
    try:
        show(name, stream)
    except Exception as exc:
        print("==", name, "failed", exc)
