package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

class PortableBackupAtomicFileTest {

    @TempDir
    File directory;

    @Test
    void aSuccessfulWritePublishesOnlyTheFinalFile() throws Exception {
        File target = new File(directory, "radiodroid-test.rdbackup");

        PortableBackupAtomicFile.writeAtomically(target, file -> {
            FileWriter writer = new FileWriter(file);
            writer.write("backup");
            writer.close();
        });

        assertTrue(target.exists());
        assertEquals(1, directory.listFiles().length);
    }

    @Test
    void aFailedWriteLeavesNoFinalOrTemporaryFile() {
        File target = new File(directory, "radiodroid-test.rdbackup");

        assertThrows(IOException.class, () -> PortableBackupAtomicFile.writeAtomically(target, file -> {
            FileWriter writer = new FileWriter(file);
            writer.write("half a backup");
            writer.close();
            throw new IOException("write failed");
        }));

        assertFalse(target.exists());
        File[] files = directory.listFiles();
        assertEquals(0, files == null ? 0 : files.length);
    }
}
