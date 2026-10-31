# Automatic metadata coverage expansion

Date: 2026-10-31. Follow-up to [Phase 1](METADATA_DISCOVERY_IMPLEMENTATION.md).

Generic platform discovery now works beyond the three registry entries. Four additional named stations and one unbranded Icecast mount supplied external records that agreed with rendered audio tags and reached an Android MediaSession controller callback. This is measured component integration coverage, not a claim that every station on those platforms works or that metadata-free audio can now be identified.

## Actual device coverage

Moto G Power 5G (2024), Android 15; approximately 22 seconds per stream. The test supplied an **empty registry**, used the production ExoPlayerWrapper, HTTP discovery, normalizer, timing verifier and MediaMetadataFactory, and checked a real Android MediaSessionCompat controller callback. Its separate inactive test session did not write listening history or send scrobbles. No production station entries were added for these addresses.

| Station / exact tested stream | External result | Audio / session evidence |
|---|---|---|
| Viqui Radio — `https://www.viquiradio.cat/listen/viquiradio/viquiradio.mp3` | AzuraCast exact advertised mount, fresh elapsed/current interval | Joan Dausà / La vida és més que això; external fields reached controller; 20,704 ms played |
| ViPS Radio — `https://azuracast.streams.gr/listen/vipsradio/radio.mp3` | AzuraCast exact advertised mount | julian heart / chanson and a secret; external fields reached controller; 16,782 ms |
| MansionNET Radio — `https://radio.inthemansion.com/listen/mansionnet/radio.mp3` | AzuraCast exact advertised mount | Pendulum / Watercolour; external fields reached controller; 20,184 ms |
| Arabesk FM — `http://yayin.arabeskfm.biz:8042/stream` | SHOUTcast statistics bound exact path to SID; undated fallback in this device round | Devran Caglar / Yalan Olan Sensin; external fields reached controller only after native agreement; 21,374 ms |
| Caster shared-host AutoDJ — `https://noasrv.caster.fm:10182/autodj` | Icecast exact host/port/mount and source timestamp | King Krule / Czech One; external fields reached controller; 20,717 ms. Mount is not claimed as a separate named station |
| Sillylaird Radio — `https://radio.sillylaird.ca/stream` | Icecast advertises different port; candidate requires further identity evidence | API said Mr. M - She's a Devil while audio tags said Atrium / Supersonic Fire. External candidate withheld; native playback 21,062 ms |
| LFM — `https://lausannefm.ice.infomaniak.ch/lausannefm-high.mp3` | No verified public API numeric ID discovered | Native ICY CHRIS REA / THE ROAD TO HELL; 20,326 ms; **not new external coverage** |
| One FM — `https://onefm.ice.infomaniak.ch/onefm-high.mp3` | No verified public API numeric ID discovered | Native ICY KLAAN / CAFE CON RON; 19,926 ms; **not new external coverage** |
| Ibero 90.9 — `http://noasrv.caster.fm:10182/live` | Own mount empty | No song invented and no `/autodj` title taken; 21,601 ms audio |

All nine endpoints rendered audio with zero player errors in these short samples. Five endpoint records reached the test session; four have station names. Availability and current titles are observations at test time, not permanent coverage guarantees. [Raw results](validation/metadata-coverage/device-coverage.json), [instrumentation output](validation/metadata-coverage/device-live-coverage.txt).

Other public probes are retained, including failures: Starseed's current Azura jingle record was stale and rejected; CityFM had no usable record. Timeouts/403/DNS failures are not successful station detections. Desktop Arabesk history returned real `playedat` records; the device round used the safe undated fallback, so no timestamped-history device claim is made.

## Identification without a growing station catalogue

`PlatformEndpointResolver` implements platform routes, not station names. A `/listen/<shortcode>/...` or `/hls/<shortcode>/...` URL proposes its public Azura API route; generic status/API routes and an HTTPS API on the same public domain cover other layouts. The response must advertise the exact input mount or HLS URL. Shortcode, host name and human station name alone do not authorize a match.

SHOUTcast public statistics binds a unique exact stream path to an explicit SID. The optional public history endpoint uses that SID, and its newest title must equal the current statistics title. Duplicate paths, conflicting SID, wrong mount, inactive streams and history disagreement fail closed. A single numeric `sid` query is allowed; arbitrary token queries and authenticated streams remain excluded from automatic probing.

Icecast still requires exact host, port, case-sensitive path and query. A unique same-host/path record advertising a different port is only an internal proxy candidate: it cannot appear as song metadata until three distinct native audio transitions corroborate that same source binding, followed by agreement with the current audio tag. A shared host is never permission to take another mount's song.

The original three versioned registry entries remain fallbacks/manual choices. No new per-station production registry entry was needed. The cache remembers a successful endpoint for up to 12 hours, always refetches the record, and does not cache a song as current.

Infomaniak's [official public metadata instructions](https://www.infomaniak.com/en/support/faq/admin2/audio-streaming?page=2) require a numeric station ID obtained from its account API/dashboard. Neither tested stream advertised that ID in its public headers. Matching a song to an arbitrary numeric API response is not station identity. No ID enumeration or guessed LFM/One FM mapping was shipped. Automatic external Infomaniak binding remains open; their existing native tags work.

## Timing verification and publication

External HTTP arrival time and source song age do not prove what is being heard. `ExternalTimingVerifier` uses native artist/title observations while this player's audio output is advancing. Normalization stays exclusively in `TrackMetadataNormalizer`. Exact normalized artist and title must agree; there is no fuzzy matching or invented artist.

The existing Media3 audio-advancing callback and existing position sampler expose a small observational callback through the current player interfaces. They do not add a recovery policy or replace playback. Recent progress has a four-second lease, current native tag agreement a fifteen-second lease, and a tag received just before first output may be anchored only within five seconds. Pausing, buffering, rewinding, changing station or source binding invalidates the relevant proof. An unproven port alias needs three distinct song transitions, not three polls of one title.

Only corroborated external records become VERIFIED in the existing confidence model. They use the existing MediaSession, notification, history and scrobble publication path; title stays SONG, artist stays ARTIST, and album retains station identity. Unverified recent/undated candidates remain withheld from song fields and scrobbling. Embedded tags retain preference unless the external record agrees with the current audio evidence. This does not independently recognize missing native song tags from PCM audio.

The verifier also collects diagnostic source-to-audio offsets from distinct timestamped transitions. Three offsets within five seconds can indicate a stable delay; variable offsets remain uncalibrated. Learned offsets **never predict or authorize a later song**. Every short real-stream sample returned `stable_delay_ms=-1`; no real long-duration delay calibration is claimed.

The sampled Melodía master and child HLS manifests contain no `EXT-X-PROGRAM-DATE-TIME`. Their provider-specific `elp` URL parameter is not a documented UTC audio clock. [Captured manifests](validation/metadata-coverage/hls-timing.json) therefore do not justify promoting Melodía's external feed to synchronized song fields. The previously authorized exact feed remains available under the existing freshness safeguards.

Azura duration plus fresh elapsed can prove a current interval even for a song longer than six minutes; the proof expires within 60 seconds or at interval end, whichever is earlier. Undated records keep timestamp zero/UNKNOWN and have a bounded freeze lease; receipt time is never substituted for source song time.

## Request and compatibility safeguards

Discovery retains private-address DNS exclusion, no credential/cookie propagation, no automatic redirects, a 256 KiB body limit, validated JSON/XML content type and payload shape, four requests per polling attempt, a ten-second total budget, three-second per-request timeout, cancellation on switching, bounded caches and backoff. History requests share the same budget. Successful polling is normally 30 seconds (authorized Melodía feed 60 seconds); failures back off to a maximum 15 minutes.

Automatic/manual/disabled keys remain intact. Automatic can corroborate available native tags as well as find missing display text. No database schema/application-ID change, playback rewrite, dependency or paid service. XMPlaylist, StellarTuner and existing normalization continue through their established paths and full JVM regression suite; no new live XM or StellarTuner verification was performed in this follow-up.

Protocol sources: [AzuraCast now-playing documentation](https://www.azuracast.com/docs/developers/now-playing-data/), [official AzuraCast APIs](https://www.azuracast.com/docs/developers/apis/), SHOUTcast distributed [public endpoint documentation](https://sc-mirror.shoutca.st/docs/DNAS_Server.html) and [JSON response definitions](https://sc-mirror.shoutca.st/docs/DNAS_Server_JSON_Responses.html). The latter are the vendor's distributed DNAS documents hosted on a server mirror.

## Validation and limits

950 JVM tests / 115 suites pass. Lint: zero Error/Fatal issues, 900 warnings. Free and Play debug APKs build. Three selected non-clearing Android contracts pass on the final installed free APK; nine-stream coverage instrumentation passes on the same Java implementation before the final settings-summary wording change. The final installed APK SHA-256 equals the delivered free APK. [Commands/results and artifacts](validation/metadata-coverage/RESULTS.md).

The 188 saved station identity/source/favorite/import tuples, all 115 history rows, table counts and credential-preference fingerprint are unchanged after the tests. No real scrobbles were sent. The Android integration observes a real controller callback using the production metadata factory, but does not exercise PlayerService UI selection end to end, an Android Auto head unit, Panoscrobbler itself or a Last.fm account. Those remain unverified. Existing Phase 1 screenshots remain historical; new evidence is logs/JSON rather than a staged UI screenshot.

The APK filename contains the pre-commit build revision; hashes identify these tested binaries. No push or PR.
