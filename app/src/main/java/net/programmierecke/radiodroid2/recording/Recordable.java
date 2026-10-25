package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;

import java.util.Map;

public interface Recordable {

    boolean canRecord();

    void startRecording(@NonNull RecordableListener recordableListener);

    void stopRecording();

    boolean isRecording();

    Map<String, String> getRecordNameFormattingArgs();
    String getExtension();

    /**
     * The live information of the stream, with the artist and the title of the
     * track that is played.
     *
     * <p>The name of a recording file carries the artist and the title of the
     * track, so that the recording of a song can be found again by its name.
     * A player that does not know the live information returns {@code null},
     * and the name of the file is then built from the name format of the
     * settings.</p>
     *
     * @return the live information, or {@code null} when it is not known.
     */
    @Nullable
    default StreamLiveInfo getRecordLiveInfo() {
        return null;
    }
}
