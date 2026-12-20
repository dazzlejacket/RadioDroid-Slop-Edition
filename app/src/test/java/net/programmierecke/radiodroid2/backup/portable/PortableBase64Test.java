package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;

class PortableBase64Test {

    @Test
    void knownVectorsAreEncoded() throws Exception {
        Charset utf8 = Charset.forName("UTF-8");
        assertEquals("", PortableBase64.encode("".getBytes(utf8)));
        assertEquals("Zg==", PortableBase64.encode("f".getBytes(utf8)));
        assertEquals("Zm8=", PortableBase64.encode("fo".getBytes(utf8)));
        assertEquals("Zm9v", PortableBase64.encode("foo".getBytes(utf8)));
        assertEquals("Zm9vYg==", PortableBase64.encode("foob".getBytes(utf8)));
        assertEquals("Zm9vYmE=", PortableBase64.encode("fooba".getBytes(utf8)));
        assertEquals("Zm9vYmFy", PortableBase64.encode("foobar".getBytes(utf8)));

        assertArrayEquals("f".getBytes(utf8), PortableBase64.decode("Zg=="));
        assertArrayEquals("fo".getBytes(utf8), PortableBase64.decode("Zm8="));
        assertArrayEquals("foo".getBytes(utf8), PortableBase64.decode("Zm9v"));
        assertArrayEquals("foobar".getBytes(utf8), PortableBase64.decode("Zm9v YmFy\n"));
    }

    @Test
    void binaryDataSurvivesTheRoundTrip() throws Exception {
        byte[] data = new byte[256];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) i;
        }
        assertArrayEquals(data, PortableBase64.decode(PortableBase64.encode(data)));
    }

    @Test
    void brokenInputIsRejected() {
        assertThrows(PortableBackupException.class, () -> PortableBase64.decode("abc"));
        assertThrows(PortableBackupException.class, () -> PortableBase64.decode("ab$c"));
        assertThrows(PortableBackupException.class, () -> PortableBase64.decode("Zg==Zg=="));
        assertThrows(PortableBackupException.class, () -> PortableBase64.decode("Z==="));
    }
}
