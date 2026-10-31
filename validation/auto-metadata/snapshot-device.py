"""Read-only device data fingerprints. No database or preferences are saved as evidence."""
import hashlib, json, sqlite3, subprocess, tempfile, pathlib, sys
ADB = r"C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe"
PKG = "net.programmierecke.radiodroid2"
def read(path):
    r = subprocess.run([ADB, "exec-out", "run-as", PKG, "cat", path], capture_output=True)
    return r.stdout if r.returncode == 0 else None
def digest(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, default=str).encode()).hexdigest()
result = {}
with tempfile.TemporaryDirectory(prefix="radiodroid-readonly-") as folder:
    database = pathlib.Path(folder) / "copy.sqlite"
    for suffix in ("", "-wal", "-shm"):
        data = read("databases/radio_droid_database" + suffix)
        if data is not None: pathlib.Path(str(database) + suffix).write_bytes(data)
    connection = sqlite3.connect(database)
    tables = [row[0] for row in connection.execute("SELECT name FROM sqlite_master WHERE type='table'")]
    result["tables"] = {table: connection.execute('SELECT COUNT(*) FROM "' + table + '"').fetchone()[0]
                        for table in tables if not table.startswith("stations_fts")}
    rows = connection.execute("SELECT stationUuid, streamUrl, favourite, imported FROM stations ORDER BY stationUuid").fetchall()
    result["station_identity_and_source_digest"] = digest(rows)
    result["station_count"] = len(rows)
    for excluded in ("Exclusively Prince",):
        retained = connection.execute("SELECT stationUuid, streamUrl, favourite, imported FROM stations WHERE name != ? ORDER BY stationUuid", (excluded,)).fetchall()
        result["station_digest_excluding_new_prince"] = digest(retained)
    for table in tables:
        if any(term in table.lower() for term in ("account", "importsource", "trackhistory", "track_history")):
            result[table + "_digest"] = digest(connection.execute('SELECT * FROM "' + table + '" ORDER BY 1').fetchall())
    connection.close()
prefs = read("shared_prefs/net.programmierecke.radiodroid2_preferences.xml")
if prefs:
    import xml.etree.ElementTree as ET
    secret_values = {element.attrib.get("name"): element.text for element in ET.fromstring(prefs)
                     if any(term in element.attrib.get("name", "").lower() for term in ("password", "username", "api_key", "token", "xtream"))}
    result["credential_preference_digest"] = digest(secret_values)
print(json.dumps(result, indent=2))
