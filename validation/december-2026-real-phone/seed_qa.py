import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import device_lib as d

stations = [
    d.station("QA Local Stream", "http://127.0.0.1:8099/stream/stable", "qa-local",
              homepage="", codec="MP3", imported=True,
              favicon="https://chirpradio.org/favicon.png"),
    d.station("QA Custom Metadata", "http://127.0.0.1:8099/stream/stable", "qa-custom",
              homepage="", codec="MP3", imported=True),
    d.station("QA Recording", "http://127.0.0.1:8099/stream/qa", "qa-recording",
              homepage="", codec="MP3", imported=True),
    d.station("QA Legacy Deleted Fixture", "http://127.0.0.1:8099/stream/stable", "qa-legacy",
              homepage="", codec="MP3", imported=False, legacy_deleted=True),
    d.station("KEXP 90.3", "https://kexp.streamguys1.com/kexp160.aac", "qa-kexp",
              homepage="https://www.kexp.org/", country="United States", state="Seattle",
              codec="AAC", bitrate=160, tags="indie, public radio", imported=True),
    d.station("CHIRP Radio", "https://chirpradio1.streamguys1.com/live", "qa-chirp",
              homepage="https://www.chirpradio.org/", country="United States", state="Chicago",
              codec="MP3", bitrate=128, tags="public radio", imported=True,
              favicon="https://chirpradio.org/favicon.png"),
    d.station("Radio Paradise", "https://stream.radioparadise.com/mp3-128", "qa-rp",
              homepage="https://radioparadise.com/", country="United States", state="Eureka",
              codec="MP3", bitrate=128, tags="eclectic, free", imported=True),
    d.station("KCRW 89.9", "https://streams.kcrw.com/kcrw_mp3", "qa-kcrw",
              homepage="https://www.kcrw.com/", country="United States", state="Santa Monica",
              codec="MP3", bitrate=128, tags="public radio", imported=True),
]

custom = [
    "CUSTOM", "JSON",
    "https://chirpng-prod-cms.chirpradio.org/api/tracks-played?sort=-playedAt&limit=1&page=1",
    "docs.0.artistName", "docs.0.trackName", "docs.0.albumName", "docs.0.albumArtUrl",
    "docs.0.playedAt", 30, 180,
]

root = d.ET.fromstring(d.read_prefs())

def put(name, value, kind="string"):
    for child in list(root):
        if child.get("name") == name:
            root.remove(child)
    if kind == "boolean":
        d.ET.SubElement(root, "boolean", name=name, value="true" if value else "false")
    elif kind == "int":
        d.ET.SubElement(root, "int", name=name, value=str(value))
    else:
        d.ET.SubElement(root, "string", name=name).text = str(value)

put("favourites", json.dumps(stations))
for key in list(root):
    if key.get("name") == "history":
        root.remove(key)
put("station_metadata_config_qa-custom", json.dumps(custom))
put("metadata_discovery_mode", "automatic")
put("metadata_discovery_manual_id", "")
put("xmplaylist_enabled", False, "boolean")
put("stellartuner_enabled", False, "boolean")
put("settings_srm_enabled", False, "boolean")
put("lastfm_enabled", False, "boolean")
put("listenbrainz_enabled", False, "boolean")
put("theme_name", "light")
put("settings_dynamic_colors", False, "boolean")
put("load_icons", True, "boolean")
put("show_broken", True, "boolean")
put("auto_favourite_station", False, "boolean")
put("settings_metadata_separators", " - ; | ; :: ; _ ")

payload = (b'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n' +
           d.ET.tostring(root, encoding="utf-8"))
d.write_prefs(payload)
print("seeded", len(stations), "stations")
