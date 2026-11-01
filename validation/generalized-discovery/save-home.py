import re
import urllib.request

UA = "RadioDroid2 generalized discovery validation"
request = urllib.request.Request("https://ibero909.fm/", headers={"User-Agent": UA})
with urllib.request.urlopen(request, timeout=20) as response:
    body = response.read().decode("utf-8", "replace")
open("ibero-home.html", "w", encoding="utf-8").write(body)
print("bytes", len(body))
anchors = re.findall(r'(?is)<a\b[^>]*>', body)
print("anchor tags", len(anchors))
print("with href", len([a for a in anchors if 'href=' in a]))
links = re.findall(r'(?is)<link\b[^>]*>', body)
print("link tags", len(links))
print("playlist in body:", body.count("playlist"))
print("href with playlist:", len(re.findall(r'(?i)href="[^"]*playlist[^"]*"', body)))
for match in re.findall(r'(?i)href="[^"]*playlist[^"]*"', body)[:6]:
    print("   ", match)
