package net.programmierecke.radiodroid2.backup.portable;

import androidx.annotation.NonNull;

import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * The zip container of a portable backup.
 *
 * <p>The JSON document is the only mandatory entry. The reader validates the
 * names of every entry before it looks at one, so a hand written archive
 * cannot use a path traversal entry later when payload files are added. The
 * reader also caps the size of the JSON document; a compressed bomb is never
 * expanded without a limit.</p>
 */
public final class PortableBackupZip {

    public static final String BACKUP_ENTRY = "backup.json";
    public static final int MAX_BACKUP_JSON_BYTES = 64 * 1024 * 1024;
    public static final int MAX_ENTRIES = 1024;

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private PortableBackupZip() {
    }

    /**
     * Writes a backup JSON document into a zip stream without closing the
     * caller's underlying stream, so callers can flush or fsync before closing.
     */
    public static void writeBackupJson(@NonNull OutputStream output, @NonNull String json)
            throws IOException {
        OutputStream nonClosing = new FilterOutputStream(output) {
            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                out.write(b, off, len);
            }

            @Override
            public void close() throws IOException {
                out.flush();
            }
        };
        ZipOutputStream zip = new ZipOutputStream(nonClosing);
        try {
            zip.putNextEntry(new ZipEntry(BACKUP_ENTRY));
            zip.write(json.getBytes(UTF8));
            zip.closeEntry();
        } finally {
            zip.close();
        }
    }

    /** Reads the backup JSON document out of a zip stream. */
    @NonNull
    public static byte[] readBackupJson(@NonNull InputStream input)
            throws IOException, PortableBackupException {
        ZipInputStream zip = new ZipInputStream(input);
        try {
            byte[] backup = null;
            int entries = 0;
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries++;
                if (entries > MAX_ENTRIES) {
                    throw new PortableBackupException("The backup archive has too many entries.");
                }
                String name = entry.getName();
                if (!isSafeEntryName(name)) {
                    throw new PortableBackupException("The backup archive has an unsafe entry name.");
                }
                if (BACKUP_ENTRY.equals(name)) {
                    if (backup != null) {
                        throw new PortableBackupException("The backup archive has two backup documents.");
                    }
                    backup = readEntryLimited(zip, MAX_BACKUP_JSON_BYTES);
                }
                zip.closeEntry();
            }
            if (backup == null) {
                throw new PortableBackupException("The archive has no RadioDroid backup document.");
            }
            return backup;
        } finally {
            zip.close();
        }
    }

    /** Reads the backup JSON document out of a zip stream as text. */
    @NonNull
    public static String readBackupJsonText(@NonNull InputStream input)
            throws IOException, PortableBackupException {
        return new String(readBackupJson(input), UTF8);
    }

    @NonNull
    private static byte[] readEntryLimited(@NonNull InputStream input, int maximum)
            throws IOException, PortableBackupException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (out.size() + read > maximum) {
                throw new PortableBackupException("The backup document is too large.");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    /** True when an entry cannot escape the archive root when it is extracted. */
    public static boolean isSafeEntryName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        if (name.startsWith("/") || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0) {
            return false;
        }
        String[] parts = name.split("/", -1);
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                return false;
            }
        }
        return true;
    }
}
