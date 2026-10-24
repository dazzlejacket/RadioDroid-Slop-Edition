package net.programmierecke.radiodroid2.database.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.sqlite.db.SupportSQLiteProgram;
import androidx.sqlite.db.SupportSQLiteQuery;

/**
 * A query with its bind arguments.
 *
 * <p>Room needs a {@link SupportSQLiteQuery} for the raw queries. The class
 * {@code androidx.sqlite.db.SimpleSQLiteQuery} would do the same job, but the
 * module that carries it is published in two variants that both end up on the
 * compile classpath, and which of them wins is not something that the app
 * should depend on. This class is small enough to own.</p>
 *
 * <p>The interface only knows three methods, and the arguments are bound
 * with the typed methods of the program, so that the class compiles against
 * every variant of the library.</p>
 */
public class BindArgumentQuery implements SupportSQLiteQuery {

    private final String sql;
    private final Object[] bindArgs;

    public BindArgumentQuery(@NonNull String sql, @Nullable Object[] bindArgs) {
        this.sql = sql;
        this.bindArgs = bindArgs == null ? new Object[0] : bindArgs;
    }

    @Nullable
    @Override
    public String getSql() {
        return sql;
    }

    @Override
    public void bindTo(@NonNull SupportSQLiteProgram program) {
        for (int i = 0; i < bindArgs.length; i++) {
            // The indexes of the arguments of SQLite start at 1.
            bind(program, i + 1, bindArgs[i]);
        }
    }

    /**
     * Binds a single value with the typed method that fits it.
     */
    private static void bind(@NonNull SupportSQLiteProgram program, int index, @Nullable Object value) {
        if (value == null) {
            program.bindNull(index);
        } else if (value instanceof byte[]) {
            program.bindBlob(index, (byte[]) value);
        } else if (value instanceof Boolean) {
            program.bindLong(index, ((Boolean) value) ? 1L : 0L);
        } else if (value instanceof Integer) {
            program.bindLong(index, (Integer) value);
        } else if (value instanceof Long) {
            program.bindLong(index, (Long) value);
        } else if (value instanceof Number) {
            program.bindDouble(index, ((Number) value).doubleValue());
        } else {
            program.bindString(index, value.toString());
        }
    }

    @Override
    public int getArgCount() {
        return bindArgs.length;
    }
}
