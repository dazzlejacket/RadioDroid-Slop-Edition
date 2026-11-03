package net.programmierecke.radiodroid2.recording;

/**
 * The state of a recording that runs.
 *
 * <p>The bytes of the stream keep coming after the recording has ended: the
 * stream does not know that the app has stopped writing. Those bytes do not
 * belong to the recording any more, and the file of the recording is closed
 * at that moment. A recording that is thrown away because of them would lose
 * the audio that it has already got.</p>
 *
 * <p>The class has no Android dependency, so the rule can be checked in a
 * unit test.</p>
 */
public final class RecordingState {

    /** The recording runs. */
    private boolean ended;

    /** The recording has failed and its file is thrown away. */
    private boolean failed;

    /**
     * The recording has ended. The file is closed, and the bytes that still
     * arrive are not written into it.
     */
    public void end() {
        ended = true;
    }

    /**
     * The recording has failed. Its file is thrown away.
     */
    public void fail() {
        failed = true;
        ended = true;
    }

    /**
     * Whether the recording has ended.
     *
     * @return true when the recording is over.
     */
    public boolean hasEnded() {
        return ended;
    }

    /**
     * Whether the recording has failed.
     *
     * @return true when the recording has failed.
     */
    public boolean hasFailed() {
        return failed;
    }

    /**
     * Whether the bytes of the stream still belong to the recording.
     *
     * @return true when the bytes may be written into the file.
     */
    public boolean acceptsBytes() {
        return !ended;
    }
}
