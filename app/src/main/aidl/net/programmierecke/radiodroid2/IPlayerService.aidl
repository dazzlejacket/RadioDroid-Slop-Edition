package net.programmierecke.radiodroid2;

import net.programmierecke.radiodroid2.service.PauseReason;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.players.PlayState;
import net.programmierecke.radiodroid2.players.selector.PlayerType;
import android.support.v4.media.session.MediaSessionCompat;

interface IPlayerService
{
void SetStation(in DataRadioStation station);
void Play(boolean isAlarm);
void Pause(in PauseReason pauseReason);
void Resume();
void Reconnect();
boolean isReconnectPossible();
void Stop();
void SkipToNext();
void SkipToPrevious();
void SeekBackward(long ms);
boolean canSeekBackward();
void SeekToLive();
boolean isBehindLive();
void addTimer(int secondsAdd);
void clearTimer();
long getTimerSeconds();
String getCurrentStationID();
DataRadioStation getCurrentStation();
StreamLiveInfo getMetadataLive();
ShoutcastInfo getShoutcastInfo();
MediaSessionCompat.Token getMediaSessionToken();
boolean isPlaying();
PlayState getPlayerState();
void startRecording();
void stopRecording();
boolean isRecording();
String getCurrentRecordFileName();
long getTransferredBytes();
long getBufferedSeconds();
long getLastPlayStartTime();
boolean getIsHls();
PauseReason getPauseReason();
boolean isNotificationActive();

void enableMPD(String hostname, int port);
void disableMPD();

void warnAboutMeteredConnection(in PlayerType playerType);

void playArchive(String episodeJson, long resumePositionMs);
void seekArchive(long positionMs);
void seekArchiveBy(long deltaMs);
void seekArchiveTrack(int index);
void restartArchive();
boolean isArchivePlayback();
String getArchiveEpisodeJson();
long getArchivePositionMs();
long getArchiveDurationMs();
long getArchiveOffsetMs();
String getArchiveTracksJson();
int getArchiveActiveTrackIndex();
String getArchiveActiveSongText();
}
