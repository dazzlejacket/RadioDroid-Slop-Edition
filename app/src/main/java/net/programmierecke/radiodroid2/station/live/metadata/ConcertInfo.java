package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The concert information that some SiriusXM stations put into the field of
 * the artist.
 *
 * <p>A station of an artist plays the songs of that artist, and the stations
 * of SiriusXM announce the concert of the artist in the field of the artist,
 * for example {@code 10.22.03 Seattle, WA}. The text is a date, optionally
 * followed by the venue and the place of the concert.</p>
 *
 * <p>The detection is strict on purpose. A text that does not start with a
 * date that really exists is not concert information, so that the artists
 * with a number in their name, such as {@code Blink 182}, are not touched.</p>
 */
public final class ConcertInfo {

    /**
     * A date of the form {@code YYYY-MM-DD}.
     */
    private static final Pattern DATE_YEAR_FIRST =
            Pattern.compile("^(\\d{4})-(\\d{1,2})-(\\d{1,2})(?![\\d-])");

    /**
     * A date of the form {@code MM.DD.YY}, {@code MM/DD/YYYY} or
     * {@code MM-DD-YY}.
     */
    private static final Pattern DATE_MONTH_FIRST =
            Pattern.compile("^(\\d{1,2})[./-](\\d{1,2})[./-](\\d{2,4})(?![\\d./-])");

    /**
     * The length of the date at the beginning of the text.
     *
     * <p>Some streams of the SiriusXM channels write the concert of the
     * artist in front of the name of the song, for example
     * {@code 1992-12-16 Not Fade Away}. The text behind the date is then the
     * name of the song and not the venue of the concert, so the date has to
     * be found on its own.</p>
     *
     * @param text the text of the station
     * @return the number of characters of the date, 0 when the text does not
     *         begin with a date that really exists
     */
    public static int datePrefixLength(@Nullable String text) {
        if (text == null) {
            return 0;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }

        Matcher monthFirst = DATE_MONTH_FIRST.matcher(trimmed);
        if (monthFirst.find()) {
            int month = Integer.parseInt(monthFirst.group(1));
            int day = Integer.parseInt(monthFirst.group(2));
            int year = parseYear(monthFirst.group(3));
            if (isValidDate(year, month, day)) {
                return monthFirst.end();
            }
            return 0;
        }

        Matcher yearFirst = DATE_YEAR_FIRST.matcher(trimmed);
        if (yearFirst.find()) {
            int year = Integer.parseInt(yearFirst.group(1));
            int month = Integer.parseInt(yearFirst.group(2));
            int day = Integer.parseInt(yearFirst.group(3));
            if (isValidDate(year, month, day)) {
                return yearFirst.end();
            }
        }
        return 0;
    }

    private final String dateText;
    private final String venueText;

    private ConcertInfo(@NonNull String dateText, @NonNull String venueText) {
        this.dateText = dateText;
        this.venueText = venueText;
    }

    /**
     * Reads the concert information out of the field of the artist.
     *
     * @param artistField the text that the station sent as the artist
     * @return the concert information, or {@code null} when the text is not
     *         concert information
     */
    @Nullable
    public static ConcertInfo parse(@Nullable String artistField) {
        if (artistField == null) {
            return null;
        }
        String text = artistField.trim();
        if (text.isEmpty()) {
            return null;
        }

        Matcher monthFirst = DATE_MONTH_FIRST.matcher(text);
        if (monthFirst.find()) {
            int month = Integer.parseInt(monthFirst.group(1));
            int day = Integer.parseInt(monthFirst.group(2));
            int year = parseYear(monthFirst.group(3));
            if (isValidDate(year, month, day)) {
                String date = monthFirst.group();
                String venue = text.substring(date.length()).trim();
                return new ConcertInfo(date, venue);
            }
            return null;
        }

        Matcher yearFirst = DATE_YEAR_FIRST.matcher(text);
        if (yearFirst.find()) {
            int year = Integer.parseInt(yearFirst.group(1));
            int month = Integer.parseInt(yearFirst.group(2));
            int day = Integer.parseInt(yearFirst.group(3));
            if (isValidDate(year, month, day)) {
                String date = yearFirst.group();
                String venue = text.substring(date.length()).trim();
                return new ConcertInfo(date, venue);
            }
            return null;
        }

        return null;
    }

    /**
     * The date of the concert, for example {@code 10.22.03}.
     */
    @NonNull
    public String getDateText() {
        return dateText;
    }

    /**
     * The venue and the place of the concert, for example
     * {@code Seattle, WA}. Empty when the station did not name a place.
     */
    @NonNull
    public String getVenueText() {
        return venueText;
    }

    /**
     * The complete text of the concert, the date and the venue together. This
     * is the text that is put into the title of the song.
     */
    @NonNull
    public String getFullText() {
        return venueText.isEmpty() ? dateText : dateText + " " + venueText;
    }

    /**
     * A year of two digits is a year of the past century or of this one. The
     * concerts of the stations are in the past, so a year of 70 or more is in
     * the last century.
     */
    private static int parseYear(@NonNull String text) {
        int value = Integer.parseInt(text);
        if (text.length() == 2) {
            return value >= 70 ? 1900 + value : 2000 + value;
        }
        return value;
    }

    private static boolean isValidDate(int year, int month, int day) {
        if (year < 1900 || year > 2099) {
            return false;
        }
        if (month < 1 || month > 12) {
            return false;
        }
        if (day < 1) {
            return false;
        }
        return day <= daysInMonth(year, month);
    }

    private static int daysInMonth(int year, int month) {
        switch (month) {
            case 2:
                return isLeapYear(year) ? 29 : 28;
            case 4:
            case 6:
            case 9:
            case 11:
                return 30;
            default:
                return 31;
        }
    }

    private static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }
}
