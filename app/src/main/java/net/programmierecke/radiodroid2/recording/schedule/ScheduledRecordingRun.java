package net.programmierecke.radiodroid2.recording.schedule;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * One time that a schedule of the recording fired, and what came of it.
 *
 * <p>The table is the history of the schedules. The schedule itself keeps
 * only what happened the last time - that is what the screen of the
 * schedules shows - and this table keeps every firing, so that the user can
 * see that a show was missed on Tuesday and that the recording of the week
 * before was only a part.</p>
 *
 * <p>The table is in the database of the app, so that the history survives a
 * restart of the app and of the phone.</p>
 */
@Entity(tableName = "scheduled_recording_runs")
public class ScheduledRecordingRun {

    @PrimaryKey(autoGenerate = true)
    public int uid;

    /** The number of the schedule that fired. */
    @ColumnInfo(name = "scheduleUid")
    public int scheduleUid = 0;

    /** The name of the station that was to be recorded. */
    @ColumnInfo(name = "stationName")
    public String stationName = "";

    /** The name of the programme that the user gave. */
    @ColumnInfo(name = "title")
    public String title = "";

    /** The kind of the schedule: the number of a {@link ScheduleKind}. */
    @ColumnInfo(name = "kind")
    public int kind = ScheduleKind.DAILY.getCode();

    /** What came of the firing: the number of a {@link ScheduleResult}. */
    @ColumnInfo(name = "result")
    public int result = ScheduleResult.NONE.getCode();

    /** When the schedule fired. */
    @ColumnInfo(name = "startedAt")
    public long startedAt = 0L;

    /** When the recording ended. */
    @ColumnInfo(name = "endedAt")
    public long endedAt = 0L;

    /** The name of the file of the recording, when there is one. */
    @ColumnInfo(name = "recordingName")
    public String recordingName = "";

    /** The kind of the schedule. */
    @NonNull
    public ScheduleKind getKind() {
        return ScheduleKind.of(kind);
    }

    /** The kind of the schedule. */
    public void setKind(@NonNull ScheduleKind value) {
        this.kind = value.getCode();
    }

    /** What came of the firing. */
    @NonNull
    public ScheduleResult getResult() {
        return ScheduleResult.of(result);
    }

    /** What came of the firing. */
    public void setResult(@NonNull ScheduleResult value) {
        this.result = value.getCode();
    }
}
