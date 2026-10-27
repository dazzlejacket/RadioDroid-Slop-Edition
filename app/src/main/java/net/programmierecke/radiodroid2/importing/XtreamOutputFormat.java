package net.programmierecke.radiodroid2.importing;

import java.util.List;
import java.util.Locale;

/** Honors channel formats; otherwise uses an advertised format supported by Media3. */
public final class XtreamOutputFormat {
    private XtreamOutputFormat() {}

    public static String choose(String explicit, List<String> allowed) {
        String format = explicit == null ? "" : explicit.trim().toLowerCase(Locale.US);
        if (format.startsWith(".")) format = format.substring(1);
        if (supported(format)) return format;
        // HLS is explicitly advertised by some providers whose TS endpoints return 404.
        for (String candidate : allowed) if ("m3u8".equalsIgnoreCase(candidate)) return "m3u8";
        for (String candidate : allowed) {
            if (supported(candidate.toLowerCase(Locale.US))) return candidate.toLowerCase(Locale.US);
        }
        return "ts";
    }

    private static boolean supported(String value) {
        return "ts".equals(value) || "m3u8".equals(value) || "mp3".equals(value)
                || "aac".equals(value) || "ogg".equals(value) || "flac".equals(value);
    }
}
