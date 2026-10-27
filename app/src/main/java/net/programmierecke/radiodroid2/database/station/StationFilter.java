package net.programmierecke.radiodroid2.database.station;

import androidx.annotation.Nullable;

/**
 * The filters that the station list can be narrowed down with.
 *
 * <p>Every field is optional. A {@code null} field means "do not filter on
 * this". The class holds no Android dependency, so the query building can be
 * unit tested.</p>
 */
public class StationFilter {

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
    @Nullable
    private String folderId;
    private boolean importedOnly;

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
    }

    /** The highest bitrate that is accepted, or 0 when there is no limit. */
    public int getMaxBitrate() {
        return maxBitrate;
    }

    public void setMaxBitrate(int maxBitrate) {
        this.maxBitrate = Math.max(0, maxBitrate);
    }

    /** True when only the favourites are listed. */
    public boolean isFavouritesOnly() {
        return favouritesOnly;
    }

    public void setFavouritesOnly(boolean favouritesOnly) {
        this.favouritesOnly = favouritesOnly;
    }

    /** The folder the stations are taken from, or {@code null} for all of them. */
    @Nullable
    public String getFolderId() {
        return folderId;
    }

    public void setFolderId(@Nullable String folderId) {
        this.folderId = emptyToNull(folderId);
    }

    /**
     * True when only the imported stations are listed.
     *
     * <p>An imported station is a station that came from a playlist or from a
     * Xtream account. The imported stations are kept in the local database,
     * so that they can be searched and browsed like every other station.</p>
     */
    public boolean isImportedOnly() {
        return importedOnly;
    }

    public void setImportedOnly(boolean importedOnly) {
        this.importedOnly = importedOnly;
    }

    /** True when no filter at all is set. */
    public boolean isEmpty() {
        return genre == null && country == null && language == null && codec == null
                && minBitrate == 0 && maxBitrate == 0 && !favouritesOnly && folderId == null
                && !importedOnly;
    }

    /** A copy of this filter, so a change does not affect the original. */
    public StationFilter copy() {
        StationFilter copy = new StationFilter();
        copy.genre = genre;
        copy.country = country;
        copy.language = language;
        copy.codec = codec;
        copy.minBitrate = minBitrate;
        copy.maxBitrate = maxBitrate;
        copy.favouritesOnly = favouritesOnly;
        copy.folderId = folderId;
        copy.importedOnly = importedOnly;
        return copy;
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
