package net.programmierecke.radiodroid2.database.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the SQL of a station query from a filter and an order.
 *
 * <p>The class is pure: it neither touches Android nor the database. That
 * makes the SQL that ends up in the database testable, which matters because
 * a mistake in a WHERE clause is a crash or an empty list at runtime, and
 * neither is visible in a unit test of the UI.</p>
 *
 * <p>The values of the filter are never put into the SQL as text. They are
 * returned as bind arguments, so a station name that contains a quote cannot
 * break the statement.</p>
 */
public final class StationQueryBuilder {

    private StationQueryBuilder() {
    }

    /**
     * The WHERE clause of a station query.
     *
     * @return the clause without the "WHERE" keyword, or an empty string
     *         when no filter is set.
     */
    @NonNull
    public static String buildWhereClause(@NonNull StationFilter filter) {
        List<String> conditions = new ArrayList<>();

        if (filter.getGenre() != null) {
            // The tags of a station are a comma separated list, so the genre
            // has to be matched against the whole list.
            conditions.add("(',' || tags || ',') LIKE ?");
        }
        if (filter.getCountry() != null) {
            conditions.add("country = ?");
        }
        if (filter.getLanguage() != null) {
            conditions.add("language = ?");
        }
        if (filter.getCodec() != null) {
            conditions.add("codec = ?");
        }
        if (filter.getMinBitrate() > 0) {
            conditions.add("bitrate >= ?");
        }
        if (filter.getMaxBitrate() > 0) {
            conditions.add("bitrate <= ?");
        }
        if (filter.isFavouritesOnly()) {
            conditions.add("favourite = 1");
        }
        if (filter.getFolderId() != null) {
            conditions.add("folderId = ?");
        }
        if (filter.isImportedOnly()) {
            // The imported stations are kept in the local database, so they
            // can be listed like every other station.
            conditions.add("imported = 1");
        }

        return String.join(" AND ", conditions);
    }

    /**
     * The bind arguments of a station query, in the order in which the
     * conditions of {@link #buildWhereClause} expect them.
     */
    @NonNull
    public static List<Object> buildArguments(@NonNull StationFilter filter) {
        List<Object> args = new ArrayList<>();

        if (filter.getGenre() != null) {
            args.add("%," + filter.getGenre() + ",%");
        }
        if (filter.getCountry() != null) {
            args.add(filter.getCountry());
        }
        if (filter.getLanguage() != null) {
            args.add(filter.getLanguage());
        }
        if (filter.getCodec() != null) {
            args.add(filter.getCodec());
        }
        if (filter.getMinBitrate() > 0) {
            args.add(filter.getMinBitrate());
        }
        if (filter.getMaxBitrate() > 0) {
            args.add(filter.getMaxBitrate());
        }
        if (filter.getFolderId() != null) {
            args.add(filter.getFolderId());
        }

        return args;
    }

    /**
     * The full statement of a station query.
     *
     * @param limit  the maximum number of rows, or 0 for no limit.
     */
    @NonNull
    public static String buildQuery(@NonNull StationFilter filter, @NonNull StationSort sort, int limit) {
        StringBuilder builder = new StringBuilder("SELECT * FROM stations");
        String where = buildWhereClause(filter);
        if (!where.isEmpty()) {
            builder.append(" WHERE ").append(where);
        }
        builder.append(" ORDER BY ").append(sort.getOrderBy());
        if (limit > 0) {
            builder.append(" LIMIT ").append(limit);
        }
        return builder.toString();
    }

    /**
     * Turns a search term into an FTS match expression.
     *
     * <p>Every word is quoted, so that a term with an FTS operator in it -
     * a colon, a star or a parenthesis - is searched for literally instead of
     * changing the meaning of the query. A trailing star keeps the prefix
     * search that the user expects while typing.</p>
     *
     * <p>The words are joined by a space and not by the word "AND", because
     * FTS4 has no AND operator: two terms that stand next to each other are
     * matched together, while the word "AND" would be searched for like any
     * other word. A search for two words would therefore never find
     * anything.</p>
     *
     * <p>A prefix is only known for a bareword, so a word with a trailing
     * star is written as a bareword with a star. A word that has no such
     * characters is searched for exactly.</p>
     *
     * @return the match expression, or {@code null} when the term is empty.
     */
    @Nullable
    public static String buildMatchExpression(@Nullable String searchTerm) {
        if (searchTerm == null) {
            return null;
        }
        String[] words = searchTerm.trim().split("\\s+");
        List<String> parts = new ArrayList<>();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            boolean prefix = word.endsWith("*");
            String cleaned = word.replace("\"", "");
            if (prefix) {
                // The star belongs outside of the quotes.
                cleaned = cleaned.substring(0, cleaned.length() - 1);
            }
            if (cleaned.isEmpty()) {
                continue;
            }
            if (prefix) {
                String bareword = toBareword(cleaned);
                if (isPrefixOf(bareword, cleaned)) {
                    parts.add(bareword + "*");
                    continue;
                }
            }
            parts.add("\"" + cleaned + "\"");
        }
        return parts.isEmpty() ? null : String.join(" ", parts);
    }

    /**
     * The part of a word that FTS4 accepts in a bareword.
     *
     * <p>Everything that is not a letter, a digit or an underscore is
     * dropped, so that a word can never break the match expression.</p>
     */
    @NonNull
    private static String toBareword(@NonNull String word) {
        StringBuilder builder = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char character = word.charAt(i);
            if (Character.isLetterOrDigit(character) || character == '_') {
                builder.append(character);
            }
        }
        return builder.toString();
    }

    /**
     * True when the bareword is the beginning of the word.
     *
     * <p>Only then may the bareword stand for the word. A word like
     * "a:b" would become "ab", which is not the same word - such a word is
     * searched for exactly instead.</p>
     */
    private static boolean isPrefixOf(@NonNull String bareword, @NonNull String word) {
        if (bareword.isEmpty() || bareword.length() > word.length()) {
            return false;
        }
        return word.regionMatches(true, 0, bareword, 0, bareword.length());
    }

    /**
     * The statement of a full text search over the stations.
     *
     * @param limit the maximum number of rows, or 0 for no limit.
     */
    @NonNull
    public static String buildSearchQuery(@NonNull StationSort sort, int limit) {
        StringBuilder builder = new StringBuilder(
                "SELECT stations.* FROM stations "
                        + "JOIN station_fts ON stations.id = station_fts.rowid "
                        + "WHERE station_fts MATCH ?");
        builder.append(" ORDER BY ").append(sort.getOrderBy());
        if (limit > 0) {
            builder.append(" LIMIT ").append(limit);
        }
        return builder.toString();
    }

    /**
     * The statement that finds the imported stations that match a term.
     *
     * <p>The field that is looked at is the same one that the radio browser
     * looks at for its own stations, so that both kinds of stations are found
     * by the same word. A term that holds a percent sign or an underline is
     * escaped, so that it is searched for literally and not as a wildcard.</p>
     *
     * @param field the field of the station that the term is looked for in.
     * @param limit the maximum number of rows, or 0 for no limit.
     */
    @NonNull
    public static String buildImportedQuery(@NonNull ImportedSearchField field, int limit) {
        StringBuilder builder = new StringBuilder("SELECT * FROM stations WHERE (imported = 1 OR favourite = 1) AND ");
        switch (field) {
            case NAME:
                builder.append("LOWER(name) LIKE ? ESCAPE '\\'");
                break;
            case COUNTRY_CODE:
                builder.append("LOWER(countryCode) = ?");
                break;
            case LANGUAGE:
                builder.append("LOWER(language) = ?");
                break;
            case TAGS:
                // The genres of a station are a comma separated list, so the
                // term has to be matched against the whole list.
                builder.append("(',' || LOWER(tags) || ',') LIKE ? ESCAPE '\\'");
                break;
            default:
                throw new IllegalArgumentException("Unknown search field: " + field);
        }
        if (limit > 0) {
            builder.append(" LIMIT ").append(limit);
        }
        return builder.toString();
    }

    /**
     * The pattern of a search for an imported station.
     *
     * @param field the field of the station that the term is looked for in.
     * @param term  the term that the user typed.
     * @return the pattern for the statement of the search.
     */
    @NonNull
    public static String buildImportedPattern(@NonNull ImportedSearchField field, @Nullable String term) {
        if (term == null) {
            return "";
        }
        String trimmed = term.trim();
        if (trimmed.isEmpty()) {
            // A term that is not there must not match every station.
            return "";
        }
        String escaped = escape(trimmed.toLowerCase(Locale.US));
        switch (field) {
            case NAME:
                return "%" + escaped + "%";
            case TAGS:
                return "%," + escaped + ",%";
            case COUNTRY_CODE:
            case LANGUAGE:
            default:
                return escaped;
        }
    }

    /**
     * Escapes the wildcards of a term, so that it is searched for literally.
     */
    @NonNull
    private static String escape(@NonNull String term) {
        return term.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
