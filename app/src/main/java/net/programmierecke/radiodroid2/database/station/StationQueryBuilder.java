package net.programmierecke.radiodroid2.database.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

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
     * @return the match expression, or {@code null} when the term is empty.
     */
    @Nullable
    public static String buildMatchExpression(@Nullable String searchTerm) {
        if (searchTerm == null) {
            return null;
        }
        String[] words = searchTerm.trim().split("\\s+");
        StringBuilder builder = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(" AND ");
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
            builder.append('"').append(cleaned).append('"');
            if (prefix) {
                builder.append('*');
            }
        }
        return builder.length() == 0 ? null : builder.toString();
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
}
