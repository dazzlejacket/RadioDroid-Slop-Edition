package net.programmierecke.radiodroid2.recording.schedule;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

/**
 * The history of the schedules of the recording.
 */
@Dao
public interface ScheduledRecordingRunDao {

    /** Every firing of every schedule, the newest first. */
    @Query("SELECT * FROM scheduled_recording_runs ORDER BY startedAt DESC, uid DESC")
    List<ScheduledRecordingRun> getAll();

    /** The firings of one schedule, the newest first. */
    @Query("SELECT * FROM scheduled_recording_runs WHERE scheduleUid = :scheduleUid "
            + "ORDER BY startedAt DESC, uid DESC")
    List<ScheduledRecordingRun> getBySchedule(int scheduleUid);

    /** The number of the firings that are in the table. */
    @Query("SELECT COUNT(*) FROM scheduled_recording_runs")
    int count();

    /** Writes a firing into the table. */
    @Insert
    long insert(@NonNull ScheduledRecordingRun run);
}
