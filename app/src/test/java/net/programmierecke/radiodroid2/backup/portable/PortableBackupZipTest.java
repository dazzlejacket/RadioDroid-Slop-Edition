package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class PortableBackupZipTest {

    @Test
    void theBackupDocumentSurvivesTheZipRoundTrip() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PortableBackupZip.writeBackupJson(bytes, "{\"format\":\"test\"}");

        String read = PortableBackupZip.readBackupJsonText(new ByteArrayInputStream(bytes.toByteArray()));

        assertEquals("{\"format\":\"test\"}", read);
    }

    @Test
    void anArchiveWithoutTheBackupDocumentIsRejected() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ZipOutputStream zip = new ZipOutputStream(bytes);
        zip.putNextEntry(new ZipEntry("other.txt"));
        zip.write('x');
        zip.closeEntry();
        zip.close();

        assertThrows(PortableBackupException.class,
                () -> PortableBackupZip.readBackupJson(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test
    void unsafeEntryNamesAreRejectedBeforeTheyAreRead() throws Exception {
        assertFalse(PortableBackupZip.isSafeEntryName("../evil"));
        assertFalse(PortableBackupZip.isSafeEntryName("/evil"));
        assertFalse(PortableBackupZip.isSafeEntryName("folder/../evil"));
        assertFalse(PortableBackupZip.isSafeEntryName("folder\\evil"));
        assertFalse(PortableBackupZip.isSafeEntryName("C:/evil"));
        assertTrue(PortableBackupZip.isSafeEntryName("backup.json"));
        assertTrue(PortableBackupZip.isSafeEntryName("recordings/song.mp3"));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ZipOutputStream zip = new ZipOutputStream(bytes);
        zip.putNextEntry(new ZipEntry("../evil"));
        zip.write('x');
        zip.closeEntry();
        zip.close();

        assertThrows(PortableBackupException.class,
                () -> PortableBackupZip.readBackupJson(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test
    void writingLeavesTheCallerStreamOpenForFsync(@TempDir Path tempDir) throws Exception {
        File target = tempDir.resolve("backup.rdbackup").toFile();
        try (FileOutputStream output = new FileOutputStream(target)) {
            PortableBackupZip.writeBackupJson(output, "{\"format\":\"fsync-test\"}");
            output.getFD().sync();
        }
        try (FileInputStream input = new FileInputStream(target)) {
            assertEquals("{\"format\":\"fsync-test\"}", PortableBackupZip.readBackupJsonText(input));
        }
    }

}
