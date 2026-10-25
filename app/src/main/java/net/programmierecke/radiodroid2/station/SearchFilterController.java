package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.database.station.StationFilter;
import net.programmierecke.radiodroid2.database.station.StationSort;

/**
 * The state of the search screen: the filters the user has set and the order
 * the results are shown in.
 *
 * <p>The class is pure: it neither touches Android nor the database. That
 * makes the rules of the screen - an empty text means "no filter", a text that
 * is no number is ignored and a minimum that is bigger than the maximum swaps
 * the two - testable without a device.</p>
 *
 * <p>The order is not a filter, so {@link #clearFilters()} keeps it. The
 * filters are the way the result is narrowed down, the order is only the way
 * it is presented.</p>
 */
public class SearchFilterController {

    /** The value that a bitrate text has when it is no number at all. */
    private static final int NOT_A_NUMBER = -1;

    @Nullable
    private String genre;
    @Nullable
    private String country;
    @Nullable
    private String language;
    @Nullable
    private String codec;
    private int minBitrate;
    private int maxBitrate;
    private boolean favouritesOnly;

    @NonNull
    private StationSort sort = StationSort.NAME;

    public SearchFilterController() {
    }

    @Nullable
    public String getGenre() {
        return genre;
    }

    public void setGenre(@Nullable String genre) {
        this.genre = emptyToNull(genre);
    }

    @Nullable
    public String getCountry() {
        return country;
    }

    public void setCountry(@Nullable String country) {
        this.country = emptyToNull(country);
    }

    @Nullable
    public String getLanguage() {
        return language;
    }

    public void setLanguage(@Nullable String language) {
        this.language = emptyToNull(language);
    }

    @Nullable
    public String getCodec() {
        return codec;
    }

    public void setCodec(@Nullable String codec) {
        this.codec = emptyToNull(codec);
    }

    /** The lowest bitrate that is accepted, or 0 when there is no limit. */
    public int getMinBitrate() {
        return minBitrate;
    }

    public void setMinBitrate(int minBitrate) {
        this.minBitrate = Math.max(0, minBitrate);
        normalizeBitrates();
    }

    /** The highest bitrate that is accepted, or 0 when there is no limit. */
    public int getMaxBitrate() {
        return maxBitrate;
    }

    public void setMaxBitrate(int maxBitrate) {
        this.maxBitrate = Math.max(0, maxBitrate);
        normalizeBitrates();
    }

    /**
     * Takes over the text of the minimum bitrate field.
     *
     * <p>An empty text means "no limit". A text that is no number is ignored,
     * so that the value the user has set before stays in place.</p>
     */
    public void setMinBitrateText(@Nullable String text) {
        int value = parseBitrate(text);
        if (value == NOT_A_NUMBER) {
            return;
        }
        setMinBitrate(value);
    }

    /**
     * Takes over the text of the maximum bitrate field.
     *
     * <p>An empty text means "no limit". A text that is no number is ignored,
     * so that the value the user has set before stays in place.</p>
     */
    public void setMaxBitrateText(@Nullable String text) {
        int value = parseBitrate(text);
        if (value == NOT_A_NUMBER) {
            return;
        }
        setMaxBitrate(value);
    }

    /**
     * Takes over the texts of both bitrate fields at once.
     *
     * <p>Both texts are read before they are applied, so that a minimum that
     * is bigger than the maximum swaps the two instead of being corrected
     * twice.</p>
     */
    public void setBitrateRange(@Nullable String minText, @Nullable String maxText) {
        int newMin = parseBitrate(minText);
        int newMax = parseBitrate(maxText);
        if (newMin != NOT_A_NUMBER) {
            minBitrate = newMin;
        }
        if (newMax != NOT_A_NUMBER) {
            maxBitrate = newMax;
        }
        normalizeBitrates();
    }

    /** True when only the favourites are listed. */
    public boolean isFavouritesOnly() {
        return favouritesOnly;
    }

    public void setFavouritesOnly(boolean favouritesOnly) {
        this.favouritesOnly = favouritesOnly;
    }

    /** The order the results are shown in. */
    @NonNull
    public StationSort getSort() {
        return sort;
    }

    public void setSort(@Nullable StationSort sort) {
        this.sort = sort == null ? StationSort.NAME : sort;
    }

    /**
     * Forgets every filter. The order the results are shown in is kept.
     */
    public void clearFilters() {
        genre = null;
        country = null;
        language = null;
        codec = null;
        minBitrate = 0;
        maxBitrate = 0;
        favouritesOnly = false;
    }

    /** True when no filter at all is set. */
    public boolean isEmpty() {
        return genre == null && country == null && language == null && codec == null
                && minBitrate == 0 && maxBitrate == 0 && !favouritesOnly;
    }

    /** The number of filters that are set, for the button that opens them. */
    public int getActiveFilterCount() {
        int count = 0;
        if (genre != null) {
            count++;
        }
        if (country != null) {
            count++;
        }
        if (language != null) {
            count++;
        }
        if (codec != null) {
            count++;
        }
        if (minBitrate > 0 || maxBitrate > 0) {
            count++;
        }
        if (favouritesOnly) {
            count++;
        }
        return count;
    }

    /**
     * The filter that the state of the screen stands for.
     *
     * @return a new filter, so that a change of it does not affect the state
     */
    @NonNull
    public StationFilter buildFilter() {
        StationFilter filter = new StationFilter();
        filter.setGenre(genre);
        filter.setCountry(country);
        filter.setLanguage(language);
        filter.setCodec(codec);
        filter.setMinBitrate(minBitrate);
        filter.setMaxBitrate(maxBitrate);
        filter.setFavouritesOnly(favouritesOnly);
        return filter;
    }

    /**
     * Makes sure that the minimum is not bigger than the maximum.
     *
     * <p>A limit of 0 means "no limit", so it is never swapped with the other
     * one.</p>
     */
    private void normalizeBitrates() {
        if (minBitrate > 0 && maxBitrate > 0 && minBitrate > maxBitrate) {
            int temp = minBitrate;
            minBitrate = maxBitrate;
            maxBitrate = temp;
        }
    }

    /**
     * Reads a bitrate out of the text of a field.
     *
     * @return the bitrate, 0 when there is no limit or {@link #NOT_A_NUMBER}
     *         when the text is no bitrate at all
     */
    private static int parseBitrate(@Nullable String text) {
        if (text == null) {
            return NOT_A_NUMBER;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }
        try {
            int value = Integer.parseInt(trimmed);
            return value < 0 ? NOT_A_NUMBER : value;
        } catch (NumberFormatException e) {
            return NOT_A_NUMBER;
        }
    }

    @Nullable
    private static String emptyToNull(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
