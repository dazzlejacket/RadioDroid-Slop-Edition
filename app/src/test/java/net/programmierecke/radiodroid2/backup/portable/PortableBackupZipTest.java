package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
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

}
