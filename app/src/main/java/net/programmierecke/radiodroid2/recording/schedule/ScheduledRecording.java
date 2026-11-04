package net.programmierecke.radiodroid2.recording.schedule;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * A recording that the app makes by itself, at a time that the user names.
 *
 * <p>The table is in the database of the app, so that the schedules survive
 * a restart of the app and of the phone.</p>
 *
 * <p>The station is named by its uuid and by its address, so that a
 * schedule keeps working when the list of the stations is rebuilt - the
 * radio browser is a directory that changes, and the favourites of the user
 * are not.</p>
 */
@Entity(tableName = "scheduled_recordings")
public class ScheduledRecording {

    @PrimaryKey(autoGenerate = true)
    public int uid;

    /** The uuid of the station that is recorded. */
    @ColumnInfo(name = "stationUuid")
    public String stationUuid = "";

    /** The name of the station, for the screen and for the name of the file. */
    @ColumnInfo(name = "stationName")
    public String stationName = "";

    /** The address of the stream of the station. */
    @ColumnInfo(name = "streamUrl")
    public String streamUrl = "";

    /** The name of the programme that the user gave. */
    @ColumnInfo(name = "title")
    public String title = "";

    /** How the schedule repeats itself: the number of a {@link ScheduleKind}. */
    @ColumnInfo(name = "kind")
    public int kind = ScheduleKind.DAILY.getCode();

    /** The time of the day at which the recording starts, in minutes. */
    @ColumnInfo(name = "startMinuteOfDay")
    public int startMinuteOfDay = 0;

    /** How long the recording runs, in minutes. */
    @ColumnInfo(name = "durationMinutes")
    public int durationMinutes = 60;

    /** The days of the week of a weekly schedule, as a bit mask. */
    @ColumnInfo(name = "daysOfWeek")
    public int daysOfWeek = ScheduleOccurrence.EVERY_DAY;

    /** The moment of a schedule that happens only once. */
    @ColumnInfo(name = "oneTimeAt")
    public long oneTimeAt = 0L;

    /** Whether the schedule is armed. */
    @ColumnInfo(name = "enabled")
    public boolean enabled = true;

    /** The seconds that are recorded before the show begins. */
    @ColumnInfo(name = "paddingBeforeSeconds")
    public int paddingBeforeSeconds = 0;

    /** The seconds that are recorded after the show ended. */
    @ColumnInfo(name = "paddingAfterSeconds")
    public int paddingAfterSeconds = 0;

    /** When the schedule was made. */
    @ColumnInfo(name = "createdAt")
    public long createdAt = 0L;

    /** What happened the last time the schedule fired. */
    @ColumnInfo(name = "lastResult")
    public int lastResult = ScheduleResult.NONE.getCode();

    /** When the schedule fired the last time. */
    @ColumnInfo(name = "lastStartedAt")
    public long lastStartedAt = 0L;

    /** The name of the file of the last recording of this schedule. */
    @ColumnInfo(name = "lastRecordingName")
    public String lastRecordingName = "";

    /**
     * Whether a recording of this schedule runs at the moment.
     *
     * <p>The flag is written when the recording begins and cleared when it
     * ends. A service that the system starts again after it was killed
     * finds the recording that way, and the screen can show that a
     * recording runs.</p>
     */
    @ColumnInfo(name = "inProgress")
    public boolean inProgress = false;

    /** The kind of the schedule. */
    @NonNull
    public ScheduleKind getKind() {
        return ScheduleKind.of(kind);
    }

    /** The kind of the schedule. */
    public void setKind(@NonNull ScheduleKind value) {
        this.kind = value.getCode();
    }

    /** What happened the last time the schedule fired. */
    @NonNull
    public ScheduleResult getLastResult() {
        return ScheduleResult.of(lastResult);
    }

    /** What happened the last time the schedule fired. */
    public void setLastResult(@NonNull ScheduleResult value) {
        this.lastResult = value.getCode();
    }

    /** Whether the schedule can fire at all. */
    public boolean isUsable() {
        if (streamUrl == null || streamUrl.isEmpty()) {
            return false;
        }
        if (durationMinutes <= 0) {
            return false;
        }
        if (getKind() == ScheduleKind.WEEKLY && daysOfWeek == 0) {
            return false;
        }
        if (getKind() == ScheduleKind.ONE_TIME && oneTimeAt <= 0L) {
            return false;
        }
        return true;
    }
}
