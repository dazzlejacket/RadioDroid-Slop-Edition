"""Look at the pages of the stations that may hold the songs.

The app reads a page in the standard of the web: a row with the moment the
song started, the name of the artist and the name of the song. This script
shows what the pages of the stations really look like, so that the reader of
the app can be made to read them.
"""
import re
import sys
import urllib.request

UA = "RadioDroid2 generalized discovery validation"

PAGES = [
    ("SomaFM history", "https://somafm.com/groovesalad/songhistory.html"),
    ("SomaFM songs json", "https://somafm.com/songs/groovesalad.json"),
    ("SomaFM playlist", "https://somafm.com/playlist/"),
    ("Jazz Radio history", "https://www.jazzradio.fr/radio/history"),
    ("Flux FM playlist", "https://www.fluxfm.de/playlist"),
]


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=15) as response:
        return response.read().decode("utf-8", "replace"), response.headers.get("Content-Type", "")


for name, url in PAGES:
    print("==", name, url)
    try:
        body, kind = fetch(url)
    except Exception as exc:
        print("   ERR", exc)
        print()
        continue
    print("   %d bytes  %s" % (len(body), kind))
    if body.lstrip().startswith(("{", "[")):
        print("   ", body[:600].replace("\n", " "))
    else:
        print("   itemprop startDate:", len(re.findall(r'itemprop="startDate"', body)))
        print("   itemprop name:    ", len(re.findall(r'itemprop="name"', body)))
        print("   <time datetime:   ", len(re.findall(r'<time[^>]*datetime=', body)))
        print("   <tr> rows:        ", len(re.findall(r'(?i)<tr\b', body)))
        print("   class=...song...: ", len(re.findall(r'(?i)class="[^"]*song[^"]*"', body)))
        for match in re.finditer(r'(?is)<(?:tr|li|div)\b[^>]*(?:song|track|title)[^>]*>.{0,300}', body):
            text = re.sub(r'<[^>]+>', ' ', match.group())
            text = ' '.join(text.split())
            if text:
                print("      row:", text[:150])
                break
        for match in re.finditer(r'(?i)"(artist|title|track|song|date|time|played_at)"\s*:', body):
            print("      json key:", match.group(1))
            break
    print()
