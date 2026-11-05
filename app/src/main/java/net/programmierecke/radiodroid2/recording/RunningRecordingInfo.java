package net.programmierecke.radiodroid2.recording;

import android.net.Uri;

import androidx.annotation.Nullable;

import java.io.OutputStream;

public class RunningRecordingInfo {
    private Recordable recordable;
    private String title;
    private String fileName;
    private OutputStream outputStream;
    private volatile long bytesWritten;
    private long startTimeMillis;
    private Uri mediaStoreUri;
    private RecordingStorage.Target target;
    private AudioContainer container;
    private String failure;
    private final AudioFrameTiming timing = new AudioFrameTiming();
    private long droppedBytes;
    private long bytesBeforeTheAudio;
    private String stationName = "";
    private String programName = "";

    public Recordable getRecordable() {
        return recordable;
    }

    protected void setRecordable(Recordable recordable) {
        this.recordable = recordable;
    }

    public String getTitle() {
        return title;
    }

    protected void setTitle(String title) {
        this.title = title;
    }

    public String getFileName() {
        return fileName;
    }

    protected void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public OutputStream getOutputStream() {
        return outputStream;
    }

    protected void setOutputStream(OutputStream outputStream) {
        this.outputStream = outputStream;
    }

    public long getBytesWritten() {
        return bytesWritten;
    }

    protected void setBytesWritten(long bytesWritten) {
        this.bytesWritten = bytesWritten;
    }

    /**
     * The time when the recording was started.
     */
    public long getStartTimeMillis() {
        return startTimeMillis;
    }

    protected void setStartTimeMillis(long startTimeMillis) {
        this.startTimeMillis = startTimeMillis;
    }

    /**
     * How long the recording runs, in milliseconds.
     */
    public long getElapsedMillis() {
        return getElapsedMillis(System.currentTimeMillis());
    }

    /**
     * How long the recording runs at the given time, in milliseconds.
     */
    public long getElapsedMillis(long nowMillis) {
        if (startTimeMillis <= 0L) {
            return 0L;
        }

        return Math.max(0L, nowMillis - startTimeMillis);
    }

    public Uri getMediaStoreUri() {
        return mediaStoreUri;
    }

    protected void setMediaStoreUri(Uri mediaStoreUri) {
        this.mediaStoreUri = mediaStoreUri;
    }

    /**
     * The place the recording is written to.
     */
    public RecordingStorage.Target getTarget() {
        return target;
    }

    protected void setTarget(RecordingStorage.Target target) {
        this.target = target;
        if (target != null && target.uri != null) {
            this.mediaStoreUri = target.uri;
        }
    }

    /**
     * The container the file of the recording has.
     */
    public AudioContainer getContainer() {
        return container;
    }

    protected void setContainer(AudioContainer container) {
        this.container = container;
    }

    /**
     * Why the recording failed, when it failed.
     */
    @Nullable
    public String getFailure() {
        return failure;
    }

    protected void setFailure(@Nullable String failure) {
        this.failure = failure;
    }

    /**
     * The time of the places of the file of the recording.
     *
     * <p>The time of a recording is the time of the frames of the file, and
     * not the time of the clock. The frames are read while the recording
     * runs, and this class holds the time of every one of them.</p>
     */
    public AudioFrameTiming getTiming() {
        return timing;
    }

    /**
     * The number of the bytes of the stream that were left out at the
     * beginning of the file.
     *
     * <p>A recording can begin in the middle of a frame, and the file begins
     * at the beginning of a frame, so that a player reads it without a noise
     * at the start. The bytes in front of the first frame are left out, and
     * the places of the songs of the stream have to be moved by that many
     * bytes to become the places of the songs of the file.</p>
     */
    public long getDroppedBytes() {
        return droppedBytes;
    }

    protected void setDroppedBytes(long droppedBytes) {
        this.droppedBytes = droppedBytes;
    }

    /**
     * The number of the bytes that stand in front of the audio in the file.
     *
     * <p>The file can begin with a tag that names the recording, and the
     * recording can begin in the middle of a frame, so that a player reads it
     * without a noise at the start. The bytes in front of the audio are the
     * bytes of the tag and the bytes that were left out, and the places of
     * the songs of the stream have to be moved by them to become the places
     * of the songs of the file.</p>
     */
    public long getBytesBeforeTheAudio() {
        return bytesBeforeTheAudio;
    }

    protected void setBytesBeforeTheAudio(long bytesBeforeTheAudio) {
        this.bytesBeforeTheAudio = bytesBeforeTheAudio;
    }

    /**
     * The name of the station that is recorded.
     */
    public String getStationName() {
        return stationName;
    }

    protected void setStationName(String stationName) {
        this.stationName = (stationName == null) ? "" : stationName;
    }

    /**
     * The name of the programme that the user gave to the recording.
     */
    public String getProgramName() {
        return programName;
    }

    protected void setProgramName(String programName) {
        this.programName = (programName == null) ? "" : programName;
    }
}
