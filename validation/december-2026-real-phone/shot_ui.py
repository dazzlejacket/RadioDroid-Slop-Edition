import sys
import time
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
import device_lib as d

d.restart()
d.wait_text("Stations")
print("home texts:", [n.get("text") for n in d.nodes() if n.get("text")][:12])
d.shot("ui-home-light")
d.tap_text("Favorites")
time.sleep(1)
print("favorites texts:", [n.get("text") for n in d.nodes() if n.get("text")][:30])
d.shot("ui-favorites-light")
# open expanded row of QA Local Stream
node = d.find("QA Local Stream")
if node:
    x1, y1, x2, y2 = map(int, __import__("re").findall(r"\d+", node.get("bounds")))
    d.tap((x1 + x2)//2, (y1 + y2)//2)
time.sleep(.8)
print("expanded texts:", [n.get("text") for n in d.nodes() if n.get("text")][:40])
d.shot("ui-favorite-expanded-light")
d.back()
d.tap_text("Settings")
time.sleep(1)
print("settings texts:", [n.get("text") for n in d.nodes() if n.get("text")][:40])
d.shot("ui-settings-light")
d.back()
