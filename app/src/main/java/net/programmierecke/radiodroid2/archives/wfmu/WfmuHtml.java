package net.programmierecke.radiodroid2.archives.wfmu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;
import net.programmierecke.radiodroid2.utils.HtmlText;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reading of the pages of WFMU, in one place.
 *
 * <p>WFMU keeps the archive of every show on its own site: a directory of
 * the shows, an RSS feed of the MP3 archives of each show, and a playlist
 * page per broadcast with the songs of that broadcast. The pages are HTML,
 * and they are read here with narrow patterns that take exactly what the
 * app shows — the times of the songs are never invented, and a playlist
 * without timestamps is shown as the list it is.</p>
 */
public final class WfmuHtml {

    private WfmuHtml() {
    }

    /** One show of the station, with the code that its archive is kept under. */
    public static final class Show {
        @NonNull
        public final String code;
        @NonNull
        public final String name;
        @Nullable
        public final String dj;

        Show(@NonNull String code, @NonNull String name, @Nullable String dj) {
            this.code = code;
            this.name = name;
            this.dj = dj;
        }
    }

    /**
     * The pattern of one show in the directory page: the name in bold, the
     * host under it, and the link to the playlists of the show.
     */
    private static final Pattern SHOW_IN_DIRECTORY = Pattern.compile(
            "<b>([^<]{1,120})</b>\\s*(?:with\\s+([^\\n<]{1,80})\\s*)?\\s*-\\s*"
                    + "<a href=\"/playlists/([A-Za-z0-9_-]{1,12})\">");

    /** Reads the directory of the shows of the station. */
    @NonNull
    public static List<Show> parseShowDirectory(@NonNull String html) {
        List<Show> shows = new ArrayList<>();
        Matcher matcher = SHOW_IN_DIRECTORY.matcher(html);
        while (matcher.find()) {
            String name = htmlText(matcher.group(1));
            String dj = matcher.group(2) != null ? htmlText(matcher.group(2)) : null;
            String code = matcher.group(3);
            if (!name.isEmpty() && !code.isEmpty() && !hasShow(shows, code)) {
                shows.add(new Show(code, name, dj));
            }
        }
        return shows;
    }

    private static boolean hasShow(List<Show> shows, String code) {
        for (Show show : shows) {
            if (show.code.equals(code)) {
                return true;
            }
        }
        return false;
    }

    /** The feed of the MP3 archives of one show. */
    private static final Pattern FEED_ITEM = Pattern.compile(
            "<item>([\\s\\S]*?)</item>");

    /** Reads the episodes of a show out of its RSS feed of MP3 archives. */
    @NonNull
    public static List<ArchiveEpisode> parseArchivesFeed(@NonNull String xml,
                                                          @Nullable String dj) {
        List<ArchiveEpisode> episodes = new ArrayList<>();
        Matcher item = FEED_ITEM.matcher(xml);
        while (item.find()) {
            String block = item.group(1);
            String title = tagText(block, "title");
            String link = tagText(block, "link");
            String date = tagText(block, "pubDate");
            String showId = queryParameter(link, "show");
            String archiveId = queryParameter(link, "archive");
            if (showId.isEmpty() || link.isEmpty()) {
                continue;
            }
            String name = title.startsWith("WFMU MP3 Archive: ")
                    ? title.substring("WFMU MP3 Archive: ".length()) : title;
            String id = showId + "@" + (archiveId.isEmpty() ? "0" : archiveId);
            episodes.add(new ArchiveEpisode(id, ArchiveSource.WFMU, "WFMU", name,
                    dj, null, link, null,
                    0L, pubDateMs(date), 0L,
                    "https://wfmu.org/playlists/shows/" + showId, false));
        }
        return episodes;
    }

    /** A resolved WFMU archive audio URL together with its exact pre-roll offset in seconds. */
    public static final class ResolvedAudio {
        @NonNull
        public final String audioUrl;
        public final long offsetSeconds;

        public ResolvedAudio(@NonNull String audioUrl, long offsetSeconds) {
            this.audioUrl = audioUrl;
            this.offsetSeconds = Math.max(0L, offsetSeconds);
        }
    }

    private static final Pattern SHOWLIST_SECTION = Pattern.compile(
            "<div\\s+class=\"showlist\"[^>]*>([\\s\\S]*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHOW_DATE = Pattern.compile(
            "(January|February|March|April|May|June|July|August|September|October|November|December)\\s+(\\d{1,2}),\\s+(\\d{4})\\s*:");
    private static final Pattern SHOW_BOLD_TITLE = Pattern.compile("<b>([\\s\\S]*?)</b>", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHOW_PLAYLIST_LINK = Pattern.compile("/playlists/shows/(\\d+)");
    private static final Pattern SHOW_FLASHPLAYER_LINK = Pattern.compile(
            "href=\"(/flashplayer\\.php\\?[^\"]*?show=(\\d+)&(?:amp;)?archive=(\\d+)[^\"]*)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SHOW_LISTEN_M3U_LINK = Pattern.compile(
            "href=\"(/listen\\.m3u\\?[^\"]*?show=(\\d+)&(?:amp;)?archive=(\\d+)[^\"]*)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_IMAGE = Pattern.compile(
            "<meta[^>]*property=\"og:image\"[^>]*content=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOP_IMAGE = Pattern.compile(
            "class=\"playlist_top_image\"[^>]*>\\s*<img[^>]*src=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);

    /**
     * Reads all publicly listed broadcasts from a WFMU show page ({@code /playlists/<CODE>}).
     *
     * <p>Unlike WFMU's MP3 RSS feed (which only exposes 3–4 recent items), the
     * show page lists the complete historical catalog with episode titles,
     * broadcast dates, and official {@code flashplayer.php} / {@code listen.m3u}
     * audio links. Entries without an audio link are preserved with an empty
     * {@code audioUrl} so the UI can distinguish playlist-only broadcasts from
     * playable recordings without inventing audio.</p>
     */
    @NonNull
    public static List<ArchiveEpisode> parseShowPage(@NonNull String html,
                                                     @NonNull String showCode,
                                                     @NonNull String showName,
                                                     @Nullable String dj) {
        List<ArchiveEpisode> episodes = new ArrayList<>();
        String artwork = extractShowArtwork(html);
        String body = html;
        Matcher section = SHOWLIST_SECTION.matcher(html);
        if (section.find()) {
            body = section.group(1);
        }
        String[] items = body.split("(?i)<li\\b[^>]*>");
        for (int i = 1; i < items.length; i++) {
            String block = items[i];
            int endList = block.indexOf("</ul>");
            if (endList >= 0) {
                block = block.substring(0, endList);
            }
            Matcher showLink = SHOW_PLAYLIST_LINK.matcher(block);
            if (!showLink.find()) {
                continue;
            }
            String showId = showLink.group(1);
            long dateMs = parseShowDateMs(block);
            String episodeTitle = extractEpisodeTitle(block, showName, dateMs);
            String audioUrl = "";
            String archiveId = "0";
            Matcher flash = SHOW_FLASHPLAYER_LINK.matcher(block);
            if (flash.find()) {
                audioUrl = "https://wfmu.org" + HtmlText.text(flash.group(1));
                archiveId = flash.group(3);
            } else {
                Matcher m3u = SHOW_LISTEN_M3U_LINK.matcher(block);
                if (m3u.find()) {
                    audioUrl = "https://wfmu.org" + HtmlText.text(m3u.group(1));
                    archiveId = m3u.group(3);
                }
            }
            String stationLabel = showName.isEmpty() ? "WFMU" : "WFMU · " + showName;
            String id = showId + "@" + archiveId;
            episodes.add(new ArchiveEpisode(
                    id,
                    ArchiveSource.WFMU,
                    stationLabel,
                    episodeTitle,
                    dj,
                    null,
                    audioUrl,
                    artwork,
                    0L,
                    dateMs,
                    0L,
                    "https://wfmu.org/playlists/shows/" + showId,
                    false));
        }
        return episodes;
    }

    @Nullable
    private static String extractShowArtwork(@NonNull String html) {
        Matcher top = TOP_IMAGE.matcher(html);
        if (top.find()) {
            return absoluteWfmuUrl(HtmlText.text(top.group(1)));
        }
        Matcher og = OG_IMAGE.matcher(html);
        if (og.find()) {
            return absoluteWfmuUrl(HtmlText.text(og.group(1)));
        }
        return null;
    }

    @Nullable
    private static String absoluteWfmuUrl(@NonNull String url) {
        if (url.isEmpty()) return null;
        if (url.startsWith("http://") || url.startsWith("https://")) return url;
        if (url.startsWith("//")) return "https:" + url;
        if (url.startsWith("/")) return "https://wfmu.org" + url;
        return "https://wfmu.org/" + url;
    }

    @NonNull
    private static String extractEpisodeTitle(@NonNull String block,
                                              @NonNull String showName,
                                              long dateMs) {
        Matcher bold = SHOW_BOLD_TITLE.matcher(block);
        if (bold.find()) {
            String candidate = htmlText(bold.group(1));
            if (!candidate.isEmpty() && !candidate.equalsIgnoreCase("Listen here")) {
                return candidate;
            }
        }
        if (dateMs > 0L) {
            SimpleDateFormat fmt = new SimpleDateFormat("MMM d, yyyy", Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("America/New_York"));
            return fmt.format(new Date(dateMs));
        }
        return showName.isEmpty() ? "WFMU Broadcast" : showName;
    }

    /**
     * Parses a WFMU show date such as {@code December 28, 2026:} at noon
     * {@code America/New_York} so the calendar day never shifts across timezones.
     */
    static long parseShowDateMs(@NonNull String block) {
        Matcher m = SHOW_DATE.matcher(block);
        if (!m.find()) {
            return 0L;
        }
        String text = m.group(1) + " " + m.group(2) + ", " + m.group(3) + " 12:00:00";
        try {
            SimpleDateFormat parser = new SimpleDateFormat("MMMM d, yyyy HH:mm:ss", Locale.US);
            parser.setLenient(false);
            parser.setTimeZone(TimeZone.getTimeZone("America/New_York"));
            Date parsed = parser.parse(text, new ParsePosition(0));
            return parsed != null ? parsed.getTime() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    private static final Pattern FLASHPLAYER_AUDIO_SRC = Pattern.compile(
            "<(?:video|audio)[^>]*id=\"audio-player\"[^>]*src=\"(https?://[^\"]+)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FLASHPLAYER_DATA_OFFSET = Pattern.compile(
            "data-offset=\"(\\d+)\"", Pattern.CASE_INSENSITIVE);

    /**
     * Parses WFMU's official AccuPlayer ({@code flashplayer.php}) page to extract
     * the direct audio file URL and its exact pre-roll {@code data-offset} in seconds.
     */
    @Nullable
    public static ResolvedAudio parseFlashPlayer(@NonNull String html) {
        Matcher src = FLASHPLAYER_AUDIO_SRC.matcher(html);
        if (!src.find()) {
            return null;
        }
        String audioUrl = HtmlText.text(src.group(1));
        if (audioUrl.isEmpty()) {
            return null;
        }
        long offsetSeconds = 0L;
        Matcher off = FLASHPLAYER_DATA_OFFSET.matcher(html);
        if (off.find()) {
            try {
                offsetSeconds = Long.parseLong(off.group(1));
            } catch (NumberFormatException ignored) {
                offsetSeconds = 0L;
            }
        }
        return new ResolvedAudio(audioUrl, offsetSeconds);
    }

    /** The tracklist of one broadcast. */
    public static final class Playlist {
        @NonNull
        public final String title;
        @NonNull
        public final List<ArchiveTrack> tracks;

        Playlist(@NonNull String title, @NonNull List<ArchiveTrack> tracks) {
            this.title = title;
            this.tracks = tracks;
        }
    }

    /** One row of a song of a playlist page. */
    private static final Pattern TRACK_ROW = Pattern.compile(
            "<tr id=\"drop_(\\d+)\"[^>]*>([\\s\\S]*?)</tr>");

    /** Reads the songs of a broadcast out of its playlist page. */
    @NonNull
    public static Playlist parsePlaylistPage(@NonNull String html) {
        String title = htmlText(tagText(htmlTitleBlock(html), "title"));
        List<ArchiveTrack> tracks = new ArrayList<>();
        Matcher row = TRACK_ROW.matcher(html);
        while (row.find()) {
            String cells = row.group(2);
            String artist = cellText(cells, "col_artist");
            String songTitle = cellText(cells, "col_song_title");
            if (artist.isEmpty() && songTitle.isEmpty()) {
                continue;
            }
            tracks.add(new ArchiveTrack(startTimeSeconds(cells), artist, songTitle,
                    emptyToNull(cellText(cells, "col_album_title")),
                    emptyToNull(cellText(cells, "col_record_label")),
                    emptyToNull(cellText(cells, "col_year")),
                    null));
        }
        return new Playlist(title, tracks);
    }

    /** The pattern of a start time in the cell of the song. */
    private static final Pattern START_TIME = Pattern.compile("(\\d{1,2}):(\\d{2}):(\\d{2})");

    /**
     * The moment at which the song begins in the archive, in seconds, as
     * the station logs it in the column "Approx. start time". The station
     * writes the time next to a jump link into the same archive, so the
     * number is the place in the audio that the player plays - it is never
     * guessed here. A song without a time stays without one, and the row
     * of it cannot be jumped to.
     */
    @Nullable
    private static Long startTimeSeconds(@NonNull String cells) {
        String time = cellText(cells, "col_live_timestamps_flag");
        Matcher matcher = START_TIME.matcher(time);
        if (!matcher.find()) {
            return null;
        }
        try {
            long seconds = Long.parseLong(matcher.group(1)) * 3600L
                    + Long.parseLong(matcher.group(2)) * 60L
                    + Long.parseLong(matcher.group(3));
            return seconds;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The first visible text run of a playlist cell. */
    private static final Pattern FIRST_FONT_TEXT = Pattern.compile(
            "<font[^>]*>([\\s\\S]*?)</font>", Pattern.CASE_INSENSITIVE);

    /** The cell of a class of a row of the playlist table. */
    @NonNull
    private static String cellText(@NonNull String cells, @NonNull String columnClass) {
        Pattern cell = Pattern.compile(
                "<td[^>]*class=\"[^\"]*" + columnClass + "\"[^>]*>([\\s\\S]*?)</td>");
        Matcher matcher = cell.matcher(cells);
        if (!matcher.find()) {
            return "";
        }
        String cellHtml = matcher.group(1);
        // WFMU appends hidden comment/favorite buttons (e.g. &#x2192; and
        // hidden "\"Title\" by \"Artist\"" summary spans) to song cells.
        // The visible metadata is always inside the first <font> element.
        Matcher visible = FIRST_FONT_TEXT.matcher(cellHtml);
        if (visible.find()) {
            return htmlText(visible.group(1));
        }
        return htmlText(cellHtml);
    }

    /** The head of the page, where the title stands. */
    private static String htmlTitleBlock(@NonNull String html) {
        int end = html.indexOf("</head>");
        return end > 0 ? html.substring(0, end) : html.substring(0, Math.min(html.length(), 4000));
    }

    /** The named zones that the feed uses, as offsets. */
    private static final Map<String, String> ZONES = new HashMap<>();

    static {
        ZONES.put("EST", "-0500");
        ZONES.put("EDT", "-0400");
        ZONES.put("CST", "-0600");
        ZONES.put("CDT", "-0500");
        ZONES.put("MST", "-0700");
        ZONES.put("MDT", "-0600");
        ZONES.put("PST", "-0800");
        ZONES.put("PDT", "-0700");
        ZONES.put("UT", "+0000");
        ZONES.put("GMT", "+0000");
    }

    /**
     * The moment of a publication of the feed, or {@code 0}. The feed writes
     * the zone as a word ({@code EST}), which the date classes of the device
     * do not read, so the word is turned into the offset that it names.
     */
    public static long pubDateMs(@NonNull String pubDate) {
        String text = pubDate.trim();
        if (text.isEmpty()) {
            return 0L;
        }
        String[] parts = text.split(" ");
        if (parts.length > 0) {
            String last = parts[parts.length - 1];
            String offset = ZONES.get(last);
            if (offset != null) {
                text = text.substring(0, text.length() - last.length()) + offset;
                return parseWith("EEE, dd MMM yyyy HH:mm:ss Z", text);
            }
        }
        long withZone = parseWith("EEE, dd MMM yyyy HH:mm:ss Z", text);
        if (withZone > 0L) {
            return withZone;
        }
        return parseWith("EEE, dd MMM yyyy HH:mm:ss zzz", text);
    }

    private static long parseWith(@NonNull String pattern, @NonNull String text) {
        try {
            SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
            parser.setLenient(false);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date parsed = parser.parse(text, new ParsePosition(0));
            return parsed != null ? parsed.getTime() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    /** The text of one XML tag. */
    @NonNull
    private static String tagText(@NonNull String xml, @NonNull String tag) {
        Pattern pattern = Pattern.compile("<" + tag + ">([\\s\\S]*?)</" + tag + ">");
        Matcher matcher = pattern.matcher(xml);
        return matcher.find() ? htmlText(matcher.group(1)) : "";
    }

    /** The value of a parameter of a URL, or {@code ""}. */
    @NonNull
    private static String queryParameter(@NonNull String url, @NonNull String name) {
        for (String pair : url.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).endsWith(name)) {
                return pair.substring(eq + 1);
            }
        }
        return "";
    }

    @Nullable
    private static String emptyToNull(@Nullable String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    /** Clears the entities and the tags out of a piece of HTML. */
    @NonNull
    static String htmlText(@Nullable String html) {
        return HtmlText.text(html);
    }
}
