package net.programmierecke.radiodroid2.archives;

/** Where a historical broadcast came from. */
public enum ArchiveSource {
    /** A recording of a station on archive.org. */
    INTERNET_ARCHIVE("internet-archive"),
    /** The own archive of the station at wfmu.org. */
    WFMU("wfmu"),
    /** The streaming archive of KEXP. */
    KEXP("kexp");

    /** The stable name of the source, used in saved rows. */
    public final String key;

    ArchiveSource(String key) {
        this.key = key;
    }

    /** The source that goes by that stable name, or {@code null}. */
    public static ArchiveSource byKey(String key) {
        for (ArchiveSource source : values()) {
            if (source.key.equals(key)) {
                return source;
            }
        }
        return null;
    }
}
