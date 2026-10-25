package net.programmierecke.radiodroid2.recording;

import android.net.Uri;

import java.io.OutputStream;

public class RunningRecordingInfo {
    private Recordable recordable;
    private String title;
    private String fileName;
    private OutputStream outputStream;
    private volatile long bytesWritten;
    private long startTimeMillis;
    private Uri mediaStoreUri;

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
}
