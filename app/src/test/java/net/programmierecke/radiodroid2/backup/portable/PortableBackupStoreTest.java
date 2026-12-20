package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileWriter;
import java.util.List;

class PortableBackupStoreTest {

    @TempDir
    File directory;

    @Test
    void fileNamesAreOrderedByTheTimeTheyName() {
        String first = PortableBackupStore.fileNameFor(1000L);
        String second = PortableBackupStore.fileNameFor(2000L);

        assertTrue(first.compareTo(second) < 0);
        assertTrue(first.endsWith(PortableBackupStore.EXTENSION));
    }

    @Test
    void pruningKeepsTheNewestBackups() throws Exception {
        write("radiodroid-20240101-000000-000.rdbackup");
        write("radiodroid-20240102-000000-000.rdbackup");
        write("radiodroid-20240103-000000-000.rdbackup");
        write("not-a-backup.txt");

        int removed = PortableBackupStore.prune(directory, 2);
        List<File> left = PortableBackupStore.backups(directory);

        assertEquals(1, removed);
        assertEquals(2, left.size());
        assertEquals("radiodroid-20240102-000000-000.rdbackup", left.get(0).getName());
        assertEquals("radiodroid-20240103-000000-000.rdbackup", left.get(1).getName());
        assertTrue(new File(directory, "not-a-backup.txt").exists());
    }

    @Test
    void theRetentionCountIsClamped() {
        assertEquals(1, PortableBackupStore.clampKeep(0));
        assertEquals(5, PortableBackupStore.clampKeep(5));
        assertEquals(PortableBackupStore.MAX_KEEP, PortableBackupStore.clampKeep(1000));
        assertEquals(3, PortableBackupSettings.retentionOf("3"));
        assertEquals(PortableBackupStore.DEFAULT_KEEP, PortableBackupSettings.retentionOf("broken"));
    }

    private void write(String name) throws Exception {
        FileWriter writer = new FileWriter(new File(directory, name));
        writer.write("x");
        writer.close();
    }
}
