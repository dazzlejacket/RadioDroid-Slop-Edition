package net.programmierecke.radiodroid2.players;

import java.util.Locale;

/** URL hints select the existing HLS or progressive player; no network or Android dependency. */
public final class StreamFormat {
    private StreamFormat() { }

    public static boolean isHls(String streamUrl) {
        if (streamUrl == null) {
            return false;
        }

        String lower = streamUrl.trim().toLowerCase(Locale.US);

        // The part behind the "#" is only for the browser, so it is not part
        // of the address.
        int hash = lower.indexOf('#');
        if (hash >= 0) {
            lower = lower.substring(0, hash);
        }

        String path = lower;
        String query = "";
        int question = lower.indexOf('?');
        if (question >= 0) {
            path = lower.substring(0, question);
            query = lower.substring(question + 1);
        }

        path = path.trim();

        if (path.endsWith(".m3u8") || path.endsWith(".m3u8/")) {
            return true;
        }

        // The panels of the IPTV services do not always end the address with
        // the name of the playlist. They ask for the format in the address
        // itself, for example "…/player_api.php?username=…&output=m3u8".
        for (String parameter : query.split("&")) {
            String[] parts = parameter.split("=", 2);
            if (parts.length != 2) {
                continue;
            }

            String key = parts[0].trim();
            String value = parts[1].trim();

            if ((key.equals("output") || key.equals("format")
                    || key.equals("type") || key.equals("playlist"))
                    && (value.equals("m3u8") || value.endsWith(".m3u8"))) {
                return true;
            }
        }

        return false;
    }
}
