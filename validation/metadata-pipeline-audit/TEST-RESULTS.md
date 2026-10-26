# The result of the test run

**Date:** 2026-10-25
**Task:** `:app:testFreeDebugUnitTest`
**Build:** `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-2a2fd2b.apk`

## The result

| | |
|---|---|
| Test classes | 71 |
| Tests | **626** |
| Failures | **0** |
| Errors | **0** |
| Time | 0.845 s |

The whole suite of the app is green.

## The classes that this round added

| Class | Tests | What it holds |
|---|---|---|
| `ExplicitArtistTest` | 12 | the shapes that the field of the artist can have: a name, a concert, an album, a handle, nothing |
| `TrackEventTrackerTest` | 10 | when a name is a new song and when it is the same song again |
| `SiriusXmTrackShapeTest` | 18 | the shapes of the real answers of the xmplaylist service and the real streams of the channels of SiriusXM |

## The classes that this round changed

| Class | What changed |
|---|---|
| `TrackMetadataNormalizerTest` | the new rules `explicit_album`, `explicit_handle`, `concert_title`, `station_artist` and `concert_date_prefix`; the old rules keep their behaviour for the stations that are not the station of an artist |
| `ConcertInfoTest` | the new `datePrefixLength` |

## All classes

| Class | Tests | Failures | Errors |
|---|---|---|---|
| `net.programmierecke.radiodroid2.database.DatabaseHealthTest` | 7 | 0 | 0 |
| `net.programmierecke.radiodroid2.database.station.FolderQuerySqlTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.database.station.StationEntityImportTest` | 3 | 0 | 0 |
| `net.programmierecke.radiodroid2.database.station.StationFtsSqlTest` | 10 | 0 | 0 |
| `net.programmierecke.radiodroid2.database.station.StationQueryBuilderTest` | 17 | 0 | 0 |
| `net.programmierecke.radiodroid2.HlsDetectionTest` | 8 | 0 | 0 |
| `net.programmierecke.radiodroid2.importing.ImportCategoriesTest` | 10 | 0 | 0 |
| `net.programmierecke.radiodroid2.importing.ImportDecisionTest` | 9 | 0 | 0 |
| `net.programmierecke.radiodroid2.importing.ImportSourceTest` | 9 | 0 | 0 |
| `net.programmierecke.radiodroid2.importing.ImportSummaryTest` | 12 | 0 | 0 |
| `net.programmierecke.radiodroid2.importing.M3uImportParserTest` | 23 | 0 | 0 |
| `net.programmierecke.radiodroid2.importing.RadioBrowserCategoriesTest` | 5 | 0 | 0 |
| `net.programmierecke.radiodroid2.importing.XtreamCredentialsTest` | 10 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.AppLogDispatchTest` | 11 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.AppLogInitTest` | 9 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.AppLogRecursionTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.AppLogRedactionTest` | 4 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.DiagnosticsTest` | 7 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.LogEntryTest` | 10 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.LogFileStoreTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.LogQueryTest` | 11 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.LogRedactorTest` | 17 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.LogRingBufferTest` | 8 | 0 | 0 |
| `net.programmierecke.radiodroid2.logging.LogSettingTest` | 8 | 0 | 0 |
| `net.programmierecke.radiodroid2.lyrics.LyricsMatcherTest` | 9 | 0 | 0 |
| `net.programmierecke.radiodroid2.lyrics.LyricsSheetStateTest` | 13 | 0 | 0 |
| `net.programmierecke.radiodroid2.NavigationMenuResourcesTest` | 4 | 0 | 0 |
| `net.programmierecke.radiodroid2.players.exoplayer.IcyDataSourceTest` | 4 | 0 | 0 |
| `net.programmierecke.radiodroid2.players.exoplayer.PlaybackStallDetectorTest` | 9 | 0 | 0 |
| `net.programmierecke.radiodroid2.players.exoplayer.ReconnectControllerTest` | 11 | 0 | 0 |
| `net.programmierecke.radiodroid2.players.exoplayer.RetryPolicyTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.players.exoplayer.RingBufferWindowTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.recording.RecordingFileNamingTest` | 8 | 0 | 0 |
| `net.programmierecke.radiodroid2.recording.RecordingProgressTest` | 7 | 0 | 0 |
| `net.programmierecke.radiodroid2.service.AutoBrowseIdsTest` | 12 | 0 | 0 |
| `net.programmierecke.radiodroid2.service.AutoStationRegistryTest` | 7 | 0 | 0 |
| `net.programmierecke.radiodroid2.service.BrowserItemFactoryTest` | 3 | 0 | 0 |
| `net.programmierecke.radiodroid2.service.MediaMetadataFactoryTest` | 3 | 0 | 0 |
| `net.programmierecke.radiodroid2.service.MediaSessionCallbackTest` | 2 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.DataRadioStationSerializationTest` | 5 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.FolderTreeBuilderTest` | 12 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.ImportedStationTest` | 8 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.ConcertInfoTest` | 10 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.ExplicitArtistTest` | 12 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.IcyMetadataParserTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.Id3MetadataParserTest` | 5 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClientTest` | 5 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmMetadataSearcherTest` | 3 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobblePolicyTest` | 13 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.SiriusXmTrackShapeTest` | 18 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.TrackEventTrackerTest` | 10 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizerTest` | 32 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistChannelResolverTest` | 11 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistClientParsingTest` | 8 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistMatcherTest` | 15 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistNowPlayingTest` | 8 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.live.TrackTitleSplitterTest` | 16 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.SearchFilterControllerTest` | 10 | 0 | 0 |
| `net.programmierecke.radiodroid2.station.StationNameMatcherTest` | 11 | 0 | 0 |
| `net.programmierecke.radiodroid2.updater.UpdateCheckerTest` | 7 | 0 | 0 |
| `net.programmierecke.radiodroid2.updater.UpdateChecksumTest` | 7 | 0 | 0 |
| `net.programmierecke.radiodroid2.utils.AppThemeTest` | 4 | 0 | 0 |
| `net.programmierecke.radiodroid2.utils.AudioFocusHelperTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.utils.EdgeToEdgeHelperTest` | 5 | 0 | 0 |
| `net.programmierecke.radiodroid2.utils.EqualizerBandLevelsTest` | 11 | 0 | 0 |
| `net.programmierecke.radiodroid2.utils.GeoUtilsTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.utils.NotificationPermissionHelperTest` | 3 | 0 | 0 |
| `net.programmierecke.radiodroid2.UtilsTest` | 1 | 0 | 0 |
| `net.programmierecke.radiodroid2.webdav.M3uBackupParserTest` | 6 | 0 | 0 |
| `net.programmierecke.radiodroid2.webdav.WebDavClientTest` | 12 | 0 | 0 |
| `net.programmierecke.radiodroid2.webdav.WebDavSettingsTest` | 10 | 0 | 0 |

