package net.programmierecke.radiodroid2.backup.portable;

/**
 * A backup that could not be read or written.
 *
 * <p>The exception carries a message that can be shown to the user. It never
 * carries the content of the backup itself, so a stream address or a token of
 * the user cannot end up in the log through the message.</p>
 */
public class PortableBackupException extends Exception {

    public PortableBackupException(String message) {
        super(message);
    }

    public PortableBackupException(String message, Throwable cause) {
        super(message, cause);
    }
}
