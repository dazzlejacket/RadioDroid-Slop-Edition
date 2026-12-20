"""Rehearse a signed release upgrade with synthetic data on the disposable emulator."""
from contextlib import closing
import json
from pathlib import Path
import sqlite3
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

ADB = r"C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe"
SERIAL = "emulator-5586"
PACKAGE = "net.programmierecke.radiodroid2"
APP_DIR = f"/data/user/0/{PACKAGE}"
DATABASE = APP_DIR + "/databases/radio_droid_database"
PREFS = APP_DIR + f"/shared_prefs/{PACKAGE}_preferences.xml"
COMPONENT = PACKAGE + "/" + PACKAGE + ".ActivityMain"
STATION = {
    "stationuuid": "upgrade-fixture", "name": "CHIRP Radio (upgrade fixture)",
    "url": "https://chirpradio.org/stream", "homepage": "https://chirpradio.org",
    "country": "United States", "countrycode": "US", "state": "Illinois",
    "tags": "public radio", "language": "english", "codec": "MP3", "bitrate": "128",
    "lastcheckok": "1", "hls": "0", "favicon": "", "votes": 0, "clickcount": 0,
}
APK_DIR = Path(tempfile.gettempdir())
stage = sys.argv[1]

def adb(*args, payload=None, check=True):
    result = subprocess.run([ADB, "-s", SERIAL, *args], input=payload,
                            capture_output=True, timeout=120, check=check)
    return result.stdout

def stop():
    adb("shell", "am", "force-stop", PACKAGE)

def read(path, optional=False):
    return adb("exec-out", "cat", path, check=not optional)

def write(path, data):
    with tempfile.TemporaryDirectory(prefix="radiodroid-push-") as scratch:
        local = Path(scratch) / "fixture"
        local.write_bytes(data)
        remote = "/data/local/tmp/radiodroid-acceptance-fixture"
        adb("push", str(local), remote)
        try:
            adb("shell", "cp", remote, path)
        finally:
            adb("shell", "rm", "-f", remote)

def copy_database(path):
    path.write_bytes(read(DATABASE))
    wal = read(DATABASE + "-wal", optional=True)
    if wal[:4] in (bytes.fromhex("377f0682"), bytes.fromhex("377f0683")):
        path.with_name(path.name + "-wal").write_bytes(wal)

def snapshot():
    with tempfile.TemporaryDirectory(prefix="radiodroid-snapshot-") as scratch:
        path = Path(scratch) / "fixture.db"
        copy_database(path)
        with closing(sqlite3.connect(path)) as db:
            assert db.execute("PRAGMA integrity_check").fetchone() == ("ok",)
            prefs = ET.fromstring(read(PREFS))
            lists = {name: json.loads(prefs.find(f"./string[@name='{name}']").text)
                     for name in ("favourites", "history")}
            return {
                "schema": db.execute("PRAGMA user_version").fetchone()[0],
                "integrity": "ok",
                "track": db.execute("SELECT * FROM track_history WHERE station_uuid='upgrade-fixture'").fetchall(),
                "folder": db.execute("SELECT * FROM station_folders WHERE id='upgrade-folder'").fetchall(),
                "schedule": db.execute("SELECT * FROM scheduled_recordings WHERE stationUuid='upgrade-fixture'").fetchall(),
                "recording_run": db.execute("SELECT * FROM scheduled_recording_runs WHERE recordingName='Upgrade fixture.mp3'").fetchall(),
                "stations": db.execute("SELECT stationUuid, name, imported, folderId FROM stations WHERE stationUuid='upgrade-fixture'").fetchall(),
                "lists": lists,
                "theme": prefs.find("./string[@name='theme_name']").text,
                "metadata_config": prefs.find("./string[@name='station_metadata_config_upgrade-fixture']").text,
            }

assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1"
assert adb("shell", "id", "-u").strip() == b"0"
fixture_snapshot = APK_DIR / "radiodroid-upgrade-fixture.json"
if stage == "seed":
    stop()
    with tempfile.TemporaryDirectory(prefix="radiodroid-fixture-") as scratch:
        path = Path(scratch) / "fixture.db"
        copy_database(path)
        db = sqlite3.connect(path)
        with db:
            db.execute("""INSERT INTO station_folders VALUES ('upgrade-folder', 'Upgrade folder', NULL, 0, 1)""")
            db.execute("""INSERT INTO stations (stationUuid,name,streamUrl,homePageUrl,
                iconUrl,country,countryCode,state,tags,language,codec,bitrate,clickCount,votes,
                working,hls,latitude,longitude,hasGeoInfo,lastPlayedAt,addedAt,favourite,folderId,sortOrder,imported)
                VALUES (?, ?, ?, ?, '', 'United States','US','Illinois','public radio','english','MP3',
                128,0,0,1,0,0,0,0,0,1,1,'upgrade-folder',0,1)""",
                (STATION["stationuuid"], STATION["name"], STATION["url"], STATION["homepage"]))
            db.execute("""INSERT INTO track_history
                (station_uuid,station_icon_url,track,artist,title,art_url,start_time,end_time)
                VALUES ('upgrade-fixture','','Fixture track','Fixture artist','Fixture artist - Fixture track',NULL,1,2)""")
            schedule = db.execute("""INSERT INTO scheduled_recordings
                (stationUuid,stationName,streamUrl,title,kind,startMinuteOfDay,durationMinutes,daysOfWeek,
                oneTimeAt,enabled,paddingBeforeSeconds,paddingAfterSeconds,createdAt,lastResult,lastStartedAt,inProgress)
                VALUES ('upgrade-fixture','Fixture station',?,'Upgrade fixture',0,0,1,0,0,0,0,0,1,0,0,0)""",
                (STATION["url"],)).lastrowid
            db.execute("""INSERT INTO scheduled_recording_runs
                (scheduleUid,stationName,title,kind,result,startedAt,endedAt,recordingName)
                VALUES (?,'Fixture station','Upgrade fixture',0,0,1,2,'Upgrade fixture.mp3')""", (schedule,))
        db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
        db.close()
        adb("shell", "rm", "-f", DATABASE + "-wal", DATABASE + "-shm")
        write(DATABASE, path.read_bytes())
    preferences = ET.fromstring(read(PREFS))
    for name, value in {"favourites": json.dumps([STATION]), "history": json.dumps([STATION]),
                        "theme_name": "dark",
                        "station_metadata_config_upgrade-fixture":
                            json.dumps(["STREAM_ONLY", "JSON", "", "", "", "", "", "", 30, 180])}.items():
        saved = preferences.find(f"./*[@name='{name}']")
        if saved is not None:
            preferences.remove(saved)
        ET.SubElement(preferences, "string", name=name).text = value
    write(PREFS, ET.tostring(preferences, encoding="utf-8"))
    print(adb("shell", "am", "start", "-W", "-n", COMPONENT).decode().strip())
    time.sleep(4)
    stop()
    data = snapshot()
    assert data["lists"]["favourites"] and data["lists"]["history"]
    fixture_snapshot.write_text(json.dumps(data, indent=2), encoding="utf-8")
    print("Seeded isolated database schema and seven persisted fixture categories")
elif stage == "compare":
    before = json.loads(fixture_snapshot.read_text(encoding="utf-8"))
    after = json.loads(json.dumps(snapshot()))
    for key in before:
        if before[key] != after[key]:
            print(f"{key}: baseline={before[key]!r}, installed={after[key]!r}")
elif stage == "snapshot":
    data = snapshot()
    assert all(data[key] for key in ("track", "folder", "schedule", "recording_run", "stations"))
    fixture_snapshot.write_text(json.dumps(data, indent=2), encoding="utf-8")
    print("Saved baseline database and preferences with integrity_check=ok")
elif stage == "upgrade":
    apk = Path(sys.argv[2]).resolve(strict=True)
    stop()
    print(adb("install", "-r", str(apk)).decode().strip())
    print(adb("shell", "am", "start", "-W", "-n", COMPONENT).decode().strip())
    time.sleep(4)
    stop()
    before = json.loads(fixture_snapshot.read_text(encoding="utf-8"))
    after = json.loads(json.dumps(snapshot()))
    if before != after:
        for key in before:
            if before[key] != after[key]:
                print(f"{key}: baseline={before[key]!r}, post-upgrade={after[key]!r}")
        raise AssertionError(f"Changed fixture fields: {[key for key in before if before[key] != after[key]]}")
    print("All synthetic fixture fields preserved after release launch, schema", after["schema"])
    pkg = adb("shell", "dumpsys", "package", PACKAGE).decode()
    for line in pkg.splitlines():
        if any(field in line for field in ("versionCode=", "versionName=", "pkgFlags=")):
            print(line.strip())
else:
    raise SystemExit("Expected seed or upgrade")
