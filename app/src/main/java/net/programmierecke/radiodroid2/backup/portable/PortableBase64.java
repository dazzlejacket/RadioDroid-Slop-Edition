package net.programmierecke.radiodroid2.backup.portable;

/**
 * A small RFC 4648 Base64 codec.
 *
 * <p>{@code java.util.Base64} is only available from API 26 while the app
 * still runs on API 23, and {@code android.util.Base64} cannot be used in a
 * plain unit test. The codec is therefore written once here and checked by
 * tests.</p>
 */
public final class PortableBase64 {

    private static final char[] ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    private PortableBase64() {
    }

    /** Encodes bytes in standard Base64 with padding. */
    public static String encode(byte[] data) {
        if (data == null || data.length == 0) {
            return "";
        }
        StringBuilder out = new StringBuilder((data.length + 2) / 3 * 4);
        for (int i = 0; i < data.length; i += 3) {
            int b0 = data[i] & 0xff;
            int b1 = i + 1 < data.length ? data[i + 1] & 0xff : 0;
            int b2 = i + 2 < data.length ? data[i + 2] & 0xff : 0;

            out.append(ALPHABET[b0 >>> 2]);
            out.append(ALPHABET[((b0 & 0x03) << 4) | (b1 >>> 4)]);
            out.append(i + 1 < data.length ? ALPHABET[((b1 & 0x0f) << 2) | (b2 >>> 6)] : '=');
            out.append(i + 2 < data.length ? ALPHABET[b2 & 0x3f] : '=');
        }
        return out.toString();
    }

    /** Decodes standard Base64. Whitespace is ignored. */
    public static byte[] decode(String text) throws PortableBackupException {
        if (text == null) {
            throw new PortableBackupException("The backup holds no Base64 data.");
        }
        StringBuilder compact = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') {
                continue;
            }
            compact.append(c);
        }
        String input = compact.toString();
        if (input.length() % 4 != 0) {
            throw new PortableBackupException("The Base64 data of the backup is broken.");
        }

        int padding = 0;
        if (input.endsWith("==")) {
            padding = 2;
        } else if (input.endsWith("=")) {
            padding = 1;
        }
        byte[] out = new byte[input.length() / 4 * 3 - padding];
        int outIndex = 0;
        for (int i = 0; i < input.length(); i += 4) {
            int v0 = valueOf(input.charAt(i));
            int v1 = valueOf(input.charAt(i + 1));
            char c2 = input.charAt(i + 2);
            char c3 = input.charAt(i + 3);
            int v2 = c2 == '=' ? 0 : valueOf(c2);
            int v3 = c3 == '=' ? 0 : valueOf(c3);
            if ((c2 == '=' && c3 != '=') || (c2 == '=' && i + 4 != input.length())
                    || (c3 == '=' && i + 4 != input.length())) {
                throw new PortableBackupException("The padding of the Base64 data is broken.");
            }
            int triple = (v0 << 18) | (v1 << 12) | (v2 << 6) | v3;
            if (outIndex < out.length) {
                out[outIndex++] = (byte) (triple >>> 16);
            }
            if (outIndex < out.length) {
                out[outIndex++] = (byte) (triple >>> 8);
            }
            if (outIndex < out.length) {
                out[outIndex++] = (byte) triple;
            }
        }
        return out;
    }

    private static int valueOf(char c) throws PortableBackupException {
        if (c >= 'A' && c <= 'Z') return c - 'A';
        if (c >= 'a' && c <= 'z') return c - 'a' + 26;
        if (c >= '0' && c <= '9') return c - '0' + 52;
        if (c == '+') return 62;
        if (c == '/') return 63;
        throw new PortableBackupException("The Base64 data of the backup is broken.");
    }
}
