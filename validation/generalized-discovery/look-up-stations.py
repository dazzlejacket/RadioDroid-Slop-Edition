"""Look up stations in the public directory, to build the list of the test.

For every name the address of the stream and the address of the site of the
station are asked for. The site is the seed of the search of the app: it is
where the songs of the station may be published.
"""
import json
import sys
import urllib.parse
import urllib.request

UA = "RadioDroid2 generalized discovery validation"
NAMES = [
    "Ibero 90.9", "Melodia Stereo", "KEXP", "Radio Paradise", "SomaFM",
    "Radio Swiss Jazz", "Radio Nova", "FIP", "Jazz Radio", "Antenne Bayern",
    "Radio 538", "Flux FM", "Radio France Inter", "NTS Radio", "Resident Advisor",
    "KCRW", "Triple J", "Radio Caprice", "Radio Erl", "Funkhaus Salz",
]


def get(url):
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=20) as response:
        return json.loads(response.read().decode("utf-8", "replace"))


def main():
    out = {}
    for name in NAMES:
        query = urllib.parse.quote(name)
        try:
            rows = get("https://de1.api.radio-browser.info/json/stations/search?name=" + query
                       + "&hidebroken=true&limit=8&order=clickcount&reverse=true")
        except Exception as exc:
            print("ERR", name, exc)
            continue
        picks = []
        for row in rows:
            picks.append({"name": (row.get("name") or "").strip(),
                          "url": row.get("url"), "homepage": row.get("homepage"),
                          "codec": row.get("codec"), "country": row.get("country")})
        out[name] = picks
        print("==", name)
        for pick in picks[:4]:
            print("   %-52s %-58s %s" % (pick["name"][:52], str(pick["url"])[:58], pick["homepage"]))
    with open("stations.json", "w", encoding="utf-8") as handle:
        json.dump(out, handle, ensure_ascii=False, indent=2)


if __name__ == "__main__":
    main()
