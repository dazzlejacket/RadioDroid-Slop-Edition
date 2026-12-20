package net.programmierecke.radiodroid2.backup.portable;

import java.io.File;
import java.io.IOException;

/**
 * Writes a backup file beside its final name first.
 *
 * <p>A copy that is used as the way back from a failed restore must never be
 * half a backup. The writer therefore fills a temporary file, and only the
 * rename publishes it under the final name. The class is plain Java so the
 * rule can be checked without Android.</p>
 */
final class PortableBackupAtomicFile {

    interface Writer {
        void write(File file) throws IOException, PortableBackupException;
    }

    private PortableBackupAtomicFile() {
    }

    static void writeAtomically(File target, Writer writer) throws IOException, PortableBackupException {
        File directory = target.getParentFile();
        if (directory == null) {
            throw new IOException("The backup file has no directory.");
        }
        File temporary = new File(directory,
                "." + target.getName() + ".tmp." + Long.toHexString(System.nanoTime()));
        try {
            writer.write(temporary);
            if (!temporary.renameTo(target)) {
                throw new IOException("The finished backup could not be put in place.");
            }
        } finally {
            if (temporary.exists()) {
                // The file is only a partial copy. A copy that cannot be
                // removed here is ignored because it does not end in the
                // backup extension.
                temporary.delete();
            }
        }
    }
}
