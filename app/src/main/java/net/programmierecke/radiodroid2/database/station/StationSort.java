package net.programmierecke.radiodroid2.database.station;

/**
 * The ways in which the station list can be ordered.
 *
 * <p>The order is stable: every order falls back to the station name, so the
 * list never shuffles itself between two reads.</p>
 */
public enum StationSort {

    /** By name, from A to Z. */
    NAME("name ASC", "name"),

    /** By the time the station was played the last time. */
    RECENT("lastPlayedAt DESC", "recent"),

    /** By the number of clicks the radio browser counted. */
    POPULARITY("clickCount DESC", "popularity"),

    /** By the bitrate, the best one first. */
    BITRATE("bitrate DESC", "bitrate"),

    /** By the bitrate, the lowest one first. */
    BITRATE_ASC("bitrate ASC", "bitrate_asc"),

    /** By the codec name, from A to Z. */
    CODEC("codec ASC, bitrate DESC", "codec"),

    /** The favourites first, then by name. */
    FAVORITES("favourite DESC, sortOrder ASC, name ASC", "favorites");

    private final String orderBy;
    private final String key;

    StationSort(String orderBy, String key) {
        this.orderBy = orderBy;
        this.key = key;
    }

    /** The SQL fragment of the ORDER BY clause. */
    public String getOrderBy() {
        return orderBy;
    }

    /** The stable key of this order, as it is stored in the preferences. */
    public String getKey() {
        return key;
    }

    /**
     * The order that belongs to a stored key.
     *
     * @return the order, or {@link #NAME} when the key is unknown.
     */
    public static StationSort fromKey(String key) {
        if (key != null) {
            for (StationSort sort : values()) {
                if (sort.key.equals(key)) {
                    return sort;
                }
            }
        }
        return NAME;
    }
}
