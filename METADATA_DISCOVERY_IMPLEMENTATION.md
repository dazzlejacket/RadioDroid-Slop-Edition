# Automatic Song Metadata Discovery — Phase 1

Historical Phase 1 record. The [coverage expansion](METADATA_COVERAGE_EXPANSION.md) supersedes the initial external-publication limitation where rendered audio corroboration succeeds.

Date: 2026-10-31. Product: `radiodroid-modern/`. No push or pull request.

## Delivered behavior

The existing metadata pipeline now accepts automatic public-source discoveries. It still normalizes song/artist exactly once in `TrackMetadataNormalizer`; the player, import identities, persisted settings, application ID, database migrations, XMPlaylist and optional keyed StellarTuner integrations remain in place.

* The Media3 ICY callback reparses the original bytes through the shared ICY parser. UTF-8, Latin-1, apostrophes, semicolons within a title, padding and empty titles have regression tests. The exact required Prince text, `Prince - How Come U Don't Love Me`, reaches separate Android session fields in a device contract. The simple apostrophe example already worked in the old standalone parser; its alleged truncation was not reproduced there. This change protects the actual callback from an already truncated decoded title and removes semicolon splitting inside titles.
* Usable embedded ICY/ID3 wins. A missing or empty ICY block does not block discovery indefinitely: discovery starts after a 15-second grace period while playback is requested. HLS/ID3 uses the existing path.
* One publication path handles normalized metadata. Track events deduplicate by station, artist, title and a real source event stamp; acquiring a stamp for the same song does not invent another play. Empty/unverified events reset scrobble state. Paused/buffering playback does not add listening events.
* Repeated song tags and HLS response headers no longer repeatedly broadcast artwork/UI updates. A publication gate also prevents unchanged MediaSession metadata from being set again. Artwork changes remain publishable.
* Song, artist and album/station remain separate. Existing embedded metadata is still offered to Android Auto/Pano Scrobbler with the established fields. New external discoveries are **RECENT**, never VERIFIED solely from a successful HTTP request. They are shown with an audio-timing warning in player Info, but are withheld from song-history, Last.fm scrobbling and MediaSession song fields until audio timing is verified. This intentionally sacrifices new-source car/scrobble coverage rather than manufacture listening history.

## Sources and matching

`app/src/main/assets/metadata_sources.json` is a bundled, versioned registry; it is never downloaded remotely. It contains exact stream URLs for KEXP, the AzuraCast demonstration station, and the explicitly authorized Melodía source. Names and loose host matches never assign a station. Query-bearing streams are eligible only when the **entire URL** matches a registry entry; those queries are never copied into generic probes.

| Mechanism | Implemented behavior | Coverage limit |
|---|---|---|
| Icecast | Public `/status-json.xsl`; exactly one matching host, port, case-sensitive path and query | No neighbouring mount fallback; missing/old song timestamp rejected |
| SHOUTcast | Public `/statistics` XML; exact unique stream path; external entities/DOCTYPE rejected | Standard undated answers are decoded but **not published**. `/currentsong` and `/7.html` lack sufficient mount/timestamp evidence and are not probed |
| AzuraCast | Public `/api/nowplaying`, or registered station API; exact advertised mount URL or registered shortcode; online state, played_at and elapsed checked | A stale or ambiguous payload produces no track |
| Infomaniak | Documented JSON shape, newest source date selected irrespective of array order | Parser ready; **no unverified stream-to-radio-ID mapping is shipped**. Canonical endpoint/identity association must be added to the registry after verification |
| KEXP | Exact registered stream to station-owned play log; source airdate checked | Stale fixture rejected; live API timed out during validation, so live KEXP detection is not claimed |
| Melodía Stereo | Exact measured `api.instant.audio/data/playlist/11/melodia` response shape and two verified LETio stream URLs | Owner explicitly authorized this public but undocumented endpoint in this chat. No neighbouring station IDs or endpoints inferred |
| XMPlaylist / StellarTuner | Existing resolvers, provider priority, key handling and freshness vocabulary reused | No live StellarTuner-key test; no key shipped |

Melodía validates success/result, source timestamps and text types, rejects duplicate conflicting newest timestamps, equal artist/title idents and the observed MX47 ident, and removes weekday programme slots from the artist field. It polls at most once a minute. Newest entries are not silently replaced with older songs when malformed.

## Freshness, delay and safety

`MetadataFreshness` is the shared timestamp authority: no timestamp is UNKNOWN; more than six minutes old or more than 30 seconds in the future is rejected for external selection. Request time never becomes song start time. Six minutes is deliberately conservative and can reject legitimate long songs. A discovery display lease is at most 60 seconds since its last successful poll, and expiration is checked every five seconds. A failed poll clears its candidate.

The measured 96-second and 617-second Melodía feed ages are reevaluated per response: the former can be displayed as RECENT, the latter is rejected. **Feed age is not audio delay. No fixed offset is subtracted, no variable audio-delay estimator is claimed, and no RECENT record is promoted to VERIFIED.** The older research's LETio segment-label calibration proposal is not implemented. Consequently full audio-aligned external scrobbling remains open.

Discovery uses a derivative of the shared OkHttp client, a guarded DNS resolver and a separate connection pool. Loopback/private/link-local/multicast/CGNAT/non-global IPv6 destinations are rejected before connection. Authenticated stream userinfo and unregistered stream queries are excluded; no stream path/query credentials are forwarded. Cookies and authenticators are disabled. Configured explicit proxy use disables discovery rather than bypassing it. Redirects are rejected, so a public source cannot redirect a request into a private network. The registry uses final endpoints.

A round makes at most four requests within ten seconds; each call/connect/read has a three-second bound. Only expected JSON/XML content types are read, capped at 256 KiB. Successful endpoint discoveries are cached in memory for up to 12 hours, bounded to 64 entries; source records are always refetched. Failed sources back off from 120 seconds to 15 minutes with bounded station/source cooldowns. Successful polling is 30 seconds, or 60 seconds for Melodía. Pausing/stopping cancels discovery; station and source changes cancel the active call and invalidate queued callbacks immediately. Diagnostics log result transitions, never response documents.

## Options

Settings → Other → Song metadata sources:

* **Automatic** (default): registered source and bounded public-origin discovery when audio tags are missing.
* **Manual**: only the supplied registered source ID (`kexp`, `azuratest-radio`, `melodia`); exact stream identity is still required.
* **Disabled**: stop the new discovery layer. Embedded tags and existing XM/StellarTuner settings retain their own behavior.

No existing preference key was renamed. No new screen was added; new strings live in `strings_metadata_discovery.xml`.

## Device-found playback repair

The first Melodía run obtained external metadata but rendered **zero audio**: its `type=master.m3u8` query selected the progressive player, which treated the finite manifest as an ended live stream. The URL-format rule now lives in plain Java `players/StreamFormat`, with `Utils` delegating to it. A filename ending `.m3u8` in the existing recognized format parameters selects the existing HLS source. A `.m3u8.html` value still does not. The player and ring-buffer architecture were not rewritten.

The failed pre-repair playback log and screenshot are retained as `device-runtime-before-hls-fix.txt` and `melodia-player-before-hls-fix.png`. They are **not** evidence of successful audio playback.

## Verification and evidence

Final checks: **935 JVM tests in 112 suites, zero failures/errors; lint zero Error/Fatal issues (900 warnings); both debug APKs built; three selected Android contracts passed on Moto G Power 5G (2024), Android 15**. The final free APK was installed with `adb install -r`.

The final Melodía playback sample recorded 50,014 ms of rendered progress in a 62,243 ms metrics window, first audio at 897 ms, zero playback errors/reconnects/underruns, and an automatic recent match for **Y Volveré — SAXO BELLO**. Only one MediaSession metadata publication was logged during the sample; the unverified song was correctly withheld. This is a short playback check, not proof of long-run reliability or that the feed exactly matched the heard audio.

The 188 saved station UUID/source/favorite/imported tuples have an identical SHA-256 fingerprint before/after. Track history rose from 113 to 115 through two validation plays (Prince and XM); it stayed at 115 through Melodía discovery. No original station/favorite/import was deleted. API-key preference fingerprints are unchanged. No clear-data operation, migration test against user data, account edit, theme change, or destructive device test was run. Playback was paused at the end.


See [validation/auto-metadata/RESULTS.md](validation/auto-metadata/RESULTS.md), build logs, device snapshots, screenshots, live-source validation and APK SHA-256 values in the same folder. Unit tests are deterministic and make no network requests. The manual live validator is separate:

```powershell
python validation/auto-metadata/validate-sources.py
```

The first device live-source assertion required AzuraCast to always return fresh data. One repeat correctly produced no usable record and failed that availability assumption; the failed log is retained. The final contract checks bounded completion and freshness of any accepted result, accepting safe absence. It does not claim every successful contract run detected a song.

Android Auto session fields are tested on Android, but **no head-unit/Android Auto emulator or live Pano Scrobbler app was exercised**. Infomaniak has parser tests rather than a verified mapped station. SHOUTcast without timestamps intentionally has no publication. Full delay calibration and verified external song publication are outstanding acceptance items; this phase is not a claim of universal or perfectly synchronized discovery.
