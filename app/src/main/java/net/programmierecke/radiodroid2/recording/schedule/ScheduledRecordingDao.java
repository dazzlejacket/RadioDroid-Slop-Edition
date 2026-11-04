package net.programmierecke.radiodroid2.recording.schedule;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

/**
 * The schedules of the recording in the database of the app.
 */
@Dao
public interface ScheduledRecordingDao {

    @Query("SELECT * FROM scheduled_recordings ORDER BY startMinuteOfDay, uid")
    List<ScheduledRecording> getAll();

    @Query("SELECT * FROM scheduled_recordings WHERE uid = :uid")
    ScheduledRecording getById(int uid);

    @Query("SELECT * FROM scheduled_recordings WHERE enabled = 1")
    List<ScheduledRecording> getEnabled();

    @Insert
    long insert(@NonNull ScheduledRecording recording);

    @Update
    void update(@NonNull ScheduledRecording recording);

    @Delete
    void delete(@NonNull ScheduledRecording recording);
}
