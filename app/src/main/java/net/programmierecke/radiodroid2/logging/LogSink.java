package net.programmierecke.radiodroid2.logging;

/**
 * The place where a line of the log finally goes.
 *
 * <p>A sink is the end of the road of a line: the logger hands the line over
 * and does not call the sink again for the same line. A sink must therefore
 * not call the logger itself - that would make the app run out of stack.</p>
 *
 * <p>The interface is plain Java without any Android dependency, so the rules
 * around it can be checked in a unit test.</p>
 */
public interface LogSink {

    /**
     * Writes the line into the place the sink stands for.
     *
     * @param level the severity of the line
     * @param tag the tag of the line
     * @param message the text of the line, may be null
     * @param error the error of the line, may be null
     */
    void write(LogLevel level, String tag, String message, Throwable error);
}
