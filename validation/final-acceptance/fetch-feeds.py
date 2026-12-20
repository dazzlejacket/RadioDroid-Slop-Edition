import concurrent.futures, json, tempfile, time, urllib.error, urllib.request
from pathlib import Path

root = Path("radiodroid-modern")
sources = json.loads((root / "app/src/main/assets/metadata_sources.json").read_text(encoding="utf-8"))["sources"]
sources = [source for source in sources if source["id"].startswith("scrobbleradio-")]
payload_dir = Path(tempfile.gettempdir()) / "radiodroid-acceptance-feeds"
payload_dir.mkdir(exist_ok=True)

def download(source):
    url = source["endpoint"]
    for extension in (".body", ".headers"):
        (payload_dir / (source["id"] + extension)).unlink(missing_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": "RadioDroid/0.86", "Accept": "*/*"})
    try:
        with urllib.request.urlopen(request, timeout=12) as reply:
            data = reply.read(1048577)
            if len(data) > 1048576:
                return source["id"], "response exceeded 1 MiB"
            (payload_dir / (source["id"] + ".body")).write_bytes(data)
            mime = reply.headers.get("Content-Type", "")
            (payload_dir / (source["id"] + ".headers")).write_text(
                f"{mime}\n{int(time.time() * 1000)}\n", encoding="utf-8")
            return source["id"], f"HTTP {reply.status}, {len(data)} bytes, {mime}"
    except urllib.error.HTTPError as error:
        return source["id"], f"HTTP {error.code}"
    except Exception as error:
        return source["id"], type(error).__name__ + ": " + str(error)

with concurrent.futures.ThreadPoolExecutor(max_workers=8) as worker:
    results = list(worker.map(download, sources))
print(payload_dir)
for source, status in results:
    print(source, status, sep="\t")
