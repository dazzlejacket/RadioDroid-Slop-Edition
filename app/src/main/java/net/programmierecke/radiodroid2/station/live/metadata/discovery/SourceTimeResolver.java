package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Turns the time that a source gave into the moment of the wall clock.
 *
 * <p>A source that names the time of a song usually does not write the zone
 * of that time, and it does not always write the day before the month. A time
 * like "11/01/2026 02:52:21" means the eleventh of January in Mexico and
 * the first of November in the United States, and only the moment of the
 * observation can tell which of the two it is. So the time is read in every
 * way that makes sense, and the reading that lies closest to the moment of
 * the observation is the one that is kept.</p>
 *
 * <p>The zone is found the same way. A source that writes the time in the
 * time of its own studio and a source that writes the time in the time of
 * Greenwich both look like a plain time; the reading that lies closest to the
 * moment of the observation is the one that is kept.</p>
 *
 * <p>Sources do change the way they write their times. One station of Mexico
 * writes the day before the month and another writes the month before the
 * day, and the same station changes between the two from one day to the
 * next. A list of songs is therefore read with the zone of the newest song
 * kept for the whole list, so that the distances between the songs stay
 * right even when the writing changes.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that it can be
 * checked in a unit test. It uses {@link Calendar} and not {@code java.time},
 * because the app runs on platforms that do not know {@code java.time}.</p>
 */
public final class SourceTimeResolver {

    /** The largest distance between the reading and the observation that is still believed. */
    public static final long MAX_DISTANCE_MILLIS = 36 * 60 * 60 * 1000L;

    /** How far a reading may lie in the future of the observation and still be believed. */
    public static final long MAX_FUTURE_MILLIS = 10 * 60 * 1000L;

    /** The zone that means "not known yet". */
    private static final int ZONE_UNKNOWN = Integer.MIN_VALUE;

    /**
     * A time that was read, and how sure the reading is.
     */
    public static final class Resolved {
        /** The moment of the wall clock, 0 when the time could not be read. */
        public final long epochMillis;
        /** The distance to the second best reading, 0 when there is only one. */
        public final long ambiguityMillis;
        /** The distance of the zone of the reading from Greenwich, in minutes. */
        public final int zoneOffsetMinutes;

        Resolved(long epochMillis, long ambiguityMillis, int zoneOffsetMinutes) {
            this.epochMillis = epochMillis;
            this.ambiguityMillis = ambiguityMillis;
            this.zoneOffsetMinutes = zoneOffsetMinutes;
        }

        /**
         * Whether the time was read.
         *
         * @return true when a moment is known.
         */
        public boolean isResolved() {
            return epochMillis > 0;
        }
    }

    private SourceTimeResolver() {
    }

    /**
     * Reads a time of a source.
     *
     * @param raw              the time as the source wrote it
     * @param observedAtMillis the moment at which the source was read
     * @return the moment of the wall clock, and the doubt that is left.
     */
    @NonNull
    public static Resolved resolve(String raw, long observedAtMillis) {
        if (raw == null) {
            return new Resolved(0, 0, 0);
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return new Resolved(0, 0, 0);
        }

        // A time that is only a number of seconds or milliseconds since the
        // beginning of the epoch needs no reading at all.
        if (text.matches("[0-9]{10,14}")) {
            long number = Long.parseLong(text);
            long millis = (text.length() <= 10) ? number * 1000L : number;
            return new Resolved(millis, 0, 0);
        }

        // A time with a zone of its own is read as it is.
        long withZone = readWithZone(text);
        if (withZone > 0) {
            return new Resolved(withZone, 0, zoneOf(text));
        }

        // A time without a day is the time of the day of the observation.
        // A note behind the time, like " (Now)", is not a part of it.
        String timeOfDay = withoutNote(text);
        if (timeOfDay.matches("[0-9]{1,2}:[0-9]{2}(:[0-9]{2})?")) {
            return readTimeOfDay(timeOfDay, observedAtMillis);
        }

        // A time without a zone needs the observation, and is read in every
        // way that makes sense.
        Parts parts = readParts(text);
        if (parts == null) {
            return new Resolved(0, 0, 0);
        }
        return readWithoutZone(parts, observedAtMillis);
    }

    /**
     * A time without the note that a source may write behind it.
     *
     * <p>A page of a station writes the moment of the song that plays now
     * like "20:46:38 (Now)". The note is not a part of the time.</p>
     */
    private static String withoutNote(String text) {
        int bracket = text.indexOf('(');
        if (bracket < 0) {
            return text;
        }
        return text.substring(0, bracket).trim();
    }

    /**
     * Reads a time of the day, without a day.
     *
     * <p>Many stations write the time of the day and nothing else. The day
     * is the day of the observation, or the day before, when the time of the
     * day has not been reached yet.</p>
     */
    private static Resolved readTimeOfDay(String text, long observedAtMillis) {
        String[] parts = text.split(":");
        int hour = numberOf(parts[0]);
        int minute = parts.length > 1 ? numberOf(parts[1]) : 0;
        int second = parts.length > 2 ? numberOf(parts[2]) : 0;
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59 || second < 0 || second > 59) {
            return new Resolved(0, 0, 0);
        }
        Calendar calendar = new GregorianCalendar(TimeZone.getDefault());
        calendar.setTimeInMillis(observedAtMillis);
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, second);
        calendar.set(Calendar.MILLISECOND, 0);
        long millis = calendar.getTimeInMillis();
        if (millis > observedAtMillis + MAX_FUTURE_MILLIS) {
            millis -= 24 * 60 * 60 * 1000L;
        }
        return new Resolved(millis, 0, 0);
    }

    /**
     * Reads the times of a list of a source.
     *
     * <p>A list of songs is written from the newest song to the oldest one.
     * That order is a second clue besides the moment of the observation, and
     * it is needed because a single time does not always tell the day from
     * the month: "11/01/2026 02:58:56" is the eleventh of January in one
     * reading and the first of November in the other. The newest time is
     * read with the moment of the observation, and every other time is read
     * with the zone of the newest time, so that the distances between the
     * songs stay right.</p>
     *
     * @param raws              the times as the source wrote them
     * @param observedAtMillis  the moment at which the source was read
     * @return the moments of the wall clock, in the order of the list.
     */
    @NonNull
    public static long[] resolveSequence(@NonNull List<String> raws, long observedAtMillis) {
        long[] result = new long[raws.size()];
        long previous = 0;
        int zoneMinutes = ZONE_UNKNOWN;
        for (int i = 0; i < raws.size(); i++) {
            Resolved resolved = resolve(raws.get(i), previous > 0 ? previous : observedAtMillis);
            if (!resolved.isResolved()) {
                result[i] = 0;
                continue;
            }
            long best = resolved.epochMillis;
            if (zoneMinutes == ZONE_UNKNOWN) {
                zoneMinutes = resolved.zoneOffsetMinutes;
            } else {
                long inZone = readInZone(raws.get(i), zoneMinutes, previous > 0 ? previous : observedAtMillis);
                if (inZone > 0) {
                    best = inZone;
                }
            }
            if (previous > 0 && best > previous) {
                // The list is written from the newest song to the oldest one,
                // so a song may not lie after the song before it.
                long earlier = readInZone(raws.get(i), zoneMinutes, previous);
                if (earlier > 0) {
                    best = earlier;
                }
            }
            result[i] = best;
            previous = best;
        }
        return result;
    }

    /**
     * The reading of a time in a known zone.
     *
     * @param raw         the time as the source wrote it
     * @param zoneMinutes the zone of the reading
     * @param reference   the moment the reading should lie close to
     * @return the moment of the wall clock, 0 when the time cannot be read.
     */
    private static long readInZone(String raw, int zoneMinutes, long reference) {
        Parts parts = readParts(raw == null ? "" : raw.trim());
        if (parts == null) {
            return 0;
        }
        long best = 0;
        long bestDistance = Long.MAX_VALUE;
        long fallback = 0;
        long fallbackDistance = Long.MAX_VALUE;
        for (int order = 0; order < 2; order++) {
            Parts variant = new Parts();
            variant.year = parts.year;
            variant.hour = parts.hour;
            variant.minute = parts.minute;
            variant.second = parts.second;
            if (order == 0) {
                variant.day = parts.day;
                variant.month = parts.month;
            } else {
                variant.day = parts.month;
                variant.month = parts.day;
            }
            if (!variant.isPlausible()) {
                continue;
            }
            long millis = build(variant, zoneMinutes);
            if (millis <= 0) {
                continue;
            }
            long distance = Math.abs(millis - reference);
            if (millis <= reference) {
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = millis;
                }
            } else if (distance < fallbackDistance) {
                fallbackDistance = distance;
                fallback = millis;
            }
        }
        return best > 0 ? best : fallback;
    }

    /**
     * The pieces of a time that a source wrote.
     */
    private static final class Parts {
        int year, month, day, hour, minute, second;

        boolean isPlausible() {
            if (month < 1 || month > 12 || day < 1 || day > 31) {
                return false;
            }
            if (year < 2000 || year > 2100) {
                return false;
            }
            return hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59 && second >= 0 && second <= 60;
        }
    }

    private static Parts readParts(String text) {
        Parts parts = new Parts();
        String work = text.replace('T', ' ').replace('t', ' ').trim();
        // A zone that is written in brackets, like " (UTC-6)", is not a part
        // of the time.
        int bracket = work.indexOf('(');
        if (bracket > 0) {
            work = work.substring(0, bracket).trim();
        }
        String[] split = work.split("\\s+");
        if (split.length == 0) {
            return null;
        }
        String date = split[0];
        if (split.length > 1) {
            parts.hour = numberOf(split[1]);
            int colon = split[1].indexOf(':');
            if (colon >= 0) {
                parts.minute = numberOf(split[1].substring(colon + 1));
                int secondColon = split[1].indexOf(':', colon + 1);
                if (secondColon >= 0) {
                    parts.second = numberOf(split[1].substring(secondColon + 1));
                }
            }
        }
        if (parts.hour < 0) {
            return null;
        }
        if (!readDate(date, parts)) {
            return null;
        }
        return parts;
    }

    private static boolean readDate(String date, Parts parts) {
        // A date with dashes or dots: the year comes first.
        if (date.matches("[0-9]{4}[-./][0-9]{1,2}[-./][0-9]{1,2}")) {
            parts.year = numberOf(date.substring(0, 4));
            parts.month = numberOf(date.substring(5, 7));
            parts.day = numberOf(date.substring(8, 10));
            return true;
        }
        // A date with slashes: the order of the day and the month is not
        // sure. Both orders are tried later, with the moment of the
        // observation.
        if (date.matches("[0-9]{1,2}/[0-9]{1,2}/[0-9]{4}")) {
            parts.day = numberOf(date.substring(0, date.indexOf('/')));
            parts.month = numberOf(date, date.indexOf('/') + 1, date.indexOf('/', date.indexOf('/') + 1));
            parts.year = numberOf(date.substring(date.lastIndexOf('/') + 1));
            return true;
        }
        // A date with dashes or dots where the year comes last.
        if (date.matches("[0-9]{1,2}[-./][0-9]{1,2}[-./][0-9]{4}")) {
            parts.day = numberOf(date.substring(0, date.indexOf('-')));
            parts.month = numberOf(date, date.indexOf('-') + 1, date.indexOf('-', date.indexOf('-') + 1));
            parts.year = numberOf(date.substring(date.lastIndexOf('-') + 1));
            return true;
        }
        return false;
    }

    private static int numberOf(String text) {
        int value = 0;
        int length = 0;
        for (int i = 0; i < text.length() && length < 4; i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                break;
            }
            value = value * 10 + (c - '0');
            length++;
        }
        return length == 0 ? -1 : value;
    }

    /**
     * The number between two places of a text.
     */
    private static int numberOf(String text, int from, int until) {
        if (text == null || from < 0 || until > text.length() || until <= from) {
            return -1;
        }
        return numberOf(text.substring(from, until));
    }

    /**
     * Reads a time that names its own zone.
     *
     * @return the moment of the wall clock, 0 when the text has no zone.
     */
    private static long readWithZone(String text) {
        int zoneStart = -1;
        char sign = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == 'Z' || c == 'z') && i == text.length() - 1) {
                zoneStart = i;
                sign = 'Z';
                break;
            }
            if ((c == '+' || c == '-') && i > 8) {
                zoneStart = i;
                sign = c;
                break;
            }
        }
        if (zoneStart < 0) {
            return 0;
        }
        String head = text.substring(0, zoneStart).trim();
        String zone = text.substring(zoneStart + 1).trim();
        int offsetMinutes = 0;
        if (sign != 'Z') {
            String cleaned = zone.replace(":", "");
            if (cleaned.length() < 2 || !cleaned.matches("[0-9]{2,4}")) {
                return 0;
            }
            int hours = numberOf(cleaned.substring(0, 2));
            int minutes = cleaned.length() >= 4 ? numberOf(cleaned.substring(2, 4)) : 0;
            if (hours < 0 || minutes < 0) {
                return 0;
            }
            offsetMinutes = hours * 60 + minutes;
            if (sign == '-') {
                offsetMinutes = -offsetMinutes;
            }
        }
        Parts parts = readParts(head);
        if (parts == null || !parts.isPlausible()) {
            return 0;
        }
        Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute, parts.second);
        return calendar.getTimeInMillis() - offsetMinutes * 60_000L;
    }

    /**
     * The zone that a text with a zone of its own names.
     */
    private static int zoneOf(String text) {
        int zoneStart = -1;
        char sign = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == 'Z' || c == 'z') && i == text.length() - 1) {
                zoneStart = i;
                sign = 'Z';
                break;
            }
            if ((c == '+' || c == '-') && i > 8) {
                zoneStart = i;
                sign = c;
                break;
            }
        }
        if (zoneStart < 0) {
            return 0;
        }
        String zone = text.substring(zoneStart + 1).trim().replace(":", "");
        if (sign == 'Z' || zone.length() < 2) {
            return 0;
        }
        int hours = numberOf(zone.substring(0, 2));
        int minutes = zone.length() >= 4 ? numberOf(zone.substring(2, 4)) : 0;
        if (hours < 0 || minutes < 0) {
            return 0;
        }
        return (sign == '-' ? -1 : 1) * (hours * 60 + minutes);
    }

    /**
     * Reads a time without a zone, in every way that makes sense, and keeps
     * the reading that lies closest to the observation.
     *
     * <p>A song cannot have started long after the moment in which it was
     * seen, and a reading that lies days away is not a reading of this song at
     * all. Such readings are therefore kept apart, and they lose against every
     * reading that is plausible. Without that rule the source of Ibero 90.9,
     * whose time is written in the time of Greenwich, could be read in a zone
     * one hour behind Greenwich, and the song would get an age of minus ten
     * minutes.</p>
     */
    private static Resolved readWithoutZone(Parts parts, long observedAtMillis) {
        long best = 0;
        long bestDistance = Long.MAX_VALUE;
        long secondBest = Long.MAX_VALUE;
        int bestZone = 0;
        long apart = 0;
        long apartDistance = Long.MAX_VALUE;
        long apartClosest = Long.MAX_VALUE;
        int apartZone = 0;
        // The day and the month may be the other way round.
        for (int order = 0; order < 2; order++) {
            Parts variant = new Parts();
            variant.year = parts.year;
            variant.hour = parts.hour;
            variant.minute = parts.minute;
            variant.second = parts.second;
            if (order == 0) {
                variant.day = parts.day;
                variant.month = parts.month;
            } else {
                variant.day = parts.month;
                variant.month = parts.day;
            }
            if (!variant.isPlausible()) {
                continue;
            }
            // The zone may be any of the zones of the world.
            for (int offsetHours = -12; offsetHours <= 14; offsetHours++) {
                long millis = build(variant, offsetHours * 60);
                if (millis <= 0) {
                    continue;
                }
                long distance = Math.abs(millis - observedAtMillis);
                boolean plausible = millis <= observedAtMillis + MAX_FUTURE_MILLIS
                        && distance <= MAX_DISTANCE_MILLIS;
                if (plausible) {
                    if (distance < bestDistance) {
                        secondBest = bestDistance;
                        bestDistance = distance;
                        best = millis;
                        bestZone = offsetHours * 60;
                    } else if (millis != best && distance < secondBest) {
                        secondBest = distance;
                    }
                    continue;
                }
                // The reading is kept apart: it lies far in the future, or it
                // lies days away from the observation.
                if (distance < apartClosest) {
                    apartClosest = distance;
                }
                long weighed = distance;
                if (millis > observedAtMillis + MAX_FUTURE_MILLIS) {
                    weighed += MAX_FUTURE_MILLIS * 2;
                }
                if (distance > MAX_DISTANCE_MILLIS) {
                    weighed += MAX_DISTANCE_MILLIS;
                }
                if (weighed < apartDistance) {
                    apartDistance = weighed;
                    apart = millis;
                    apartZone = offsetHours * 60;
                }
            }
        }
        if (best == 0) {
            if (apart == 0) {
                return new Resolved(0, 0, 0);
            }
            long doubt = (apartClosest == Long.MAX_VALUE) ? 0 : apartClosest;
            return new Resolved(apart, doubt, apartZone);
        }
        // The doubt that is left is the distance to the next reading, whether
        // that one lies in the future or not.
        long doubt = (secondBest == Long.MAX_VALUE) ? Long.MAX_VALUE : secondBest;
        if (apartClosest < doubt) {
            doubt = apartClosest;
        }
        return new Resolved(best, doubt, bestZone);
    }

    private static long build(Parts parts, int offsetMinutes) {
        int sign = offsetMinutes < 0 ? -1 : 1;
        int absolute = Math.abs(offsetMinutes);
        TimeZone zone = TimeZone.getTimeZone(String.format(Locale.ROOT, "GMT%c%02d:%02d",
                sign == -1 ? '-' : '+', absolute / 60, absolute % 60));
        Calendar calendar = new GregorianCalendar(zone);
        calendar.clear();
        calendar.setLenient(false);
        calendar.set(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute, parts.second);
        try {
            return calendar.getTimeInMillis();
        } catch (IllegalArgumentException impossible) {
            return 0;
        }
    }

    /**
     * The name of a time for the log.
     *
     * @param epochMillis the moment of the wall clock
     * @return a short name in English.
     */
    @NonNull
    public static String describe(long epochMillis) {
        if (epochMillis <= 0) {
            return "none";
        }
        Calendar calendar = new GregorianCalendar(TimeZone.getDefault());
        calendar.setTimeInMillis(epochMillis);
        return String.format(Locale.ROOT, "%04d-%02d-%02d %02d:%02d:%02d",
                calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH), calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE), calendar.get(Calendar.SECOND));
    }
}
