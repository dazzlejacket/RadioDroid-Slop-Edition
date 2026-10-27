package net.programmierecke.radiodroid2.database.station;

/**
 * The field of a station that a search of the global station list looks at.
 *
 * <p>The radio browser offers a search by the name of a station, by its
 * country code, by its language and by one of its genres. The stations that
 * the user imported live in the local database only, so they have to be
 * searched for there - with the same field, so that both kinds of stations
 * are found by the same word.</p>
 */
public enum ImportedSearchField {

    /** The name of the station holds the term. */
    NAME,

    /** The country code of the station is the term. */
    COUNTRY_CODE,

    /** The language of the station is the term. */
    LANGUAGE,

    /** The list of the genres of the station holds the term. */
    TAGS
}
