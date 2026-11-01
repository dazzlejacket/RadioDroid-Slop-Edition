package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The result of an import.
 *
 * <p>The numbers tell what really happened in the local database. They are
 * counted while the stations are written, so a station that the database
 * already knew is not counted as a new one.</p>
 *
 * <p>The stations that raised an error are kept with the reason of the error,
 * so that the user can see why a station was left out.</p>
 *
 * <p>The class has no Android dependency, so every rule of the counting can be
 * checked in a unit test.</p>
 */
public final class ImportSummary {

    /** The number of stations that the source gave. */
    public final int parsed;

    /** The number of stations that the user picked. */
    public final int selected;

    /** The number of stations that were created in the database. */
    public final int added;

    /** The number of stations that were changed in the database. */
    public final int updated;

    /** The number of stations that the database already knew. */
    public final int existing;

    /** The number of stations that could not be used. */
    public final int skipped;

    /** The number of stations that raised an error. */
    public final int failed;

    /**
     * The stations that raised an error, with the reason of the error.
     *
     * <p>The list is empty when every station was written. It holds one
     * entry for every station that raised an error, so its size is the
     * number {@link #failed}. It says nothing about the numbers, so it is
     * not part of {@link #equals(Object)}.</p>
     */
    public final List<Failure> failures;

    /**
     * True when the user stopped the import.
     *
     * <p>An import that was stopped keeps the stations that were written
     * before, so the summary tells how far the import came.</p>
     */
    public final boolean cancelled;

    /**
     * The name of the import operation.
     *
     * <p>It is written into the log with the numbers of the import, so that
     * the lines of one import can be found and told apart from the lines of
     * another one. It says nothing about the result, so it is not part of
     * {@link #equals(Object)}.</p>
     */
    public final String operationId;

    /**
     * Builds the result of an import.
     *
     * @param parsed   the number of stations that the source gave.
     * @param selected the number of stations that the user picked.
     * @param added    the number of stations that were created.
     * @param updated  the number of stations that were changed.
     * @param existing the number of stations that were already there.
     * @param skipped  the number of stations that could not be used.
     * @param failed   the number of stations that raised an error.
     */
    public ImportSummary(int parsed, int selected, int added, int updated,
                         int existing, int skipped, int failed) {
        this(parsed, selected, added, updated, existing, skipped, failed, "");
    }

    /**
     * Builds the result of an import.
     *
     * @param parsed      the number of stations that the source gave.
     * @param selected    the number of stations that the user picked.
     * @param added       the number of stations that were created.
     * @param updated     the number of stations that were changed.
     * @param existing    the number of stations that were already there.
     * @param skipped     the number of stations that could not be used.
     * @param failed      the number of stations that raised an error.
     * @param operationId the name of the import operation.
     */
    public ImportSummary(int parsed, int selected, int added, int updated,
                         int existing, int skipped, int failed, @NonNull String operationId) {
        this(parsed, selected, added, updated, existing, skipped, failed, operationId,
                Collections.<Failure>emptyList(), false);
    }

    /**
     * Builds the result of an import.
     *
     * @param parsed      the number of stations that the source gave.
     * @param selected    the number of stations that the user picked.
     * @param added       the number of stations that were created.
     * @param updated     the number of stations that were changed.
     * @param existing    the number of stations that were already there.
     * @param skipped     the number of stations that could not be used.
     * @param failed      the number of stations that raised an error.
     * @param operationId the name of the import operation.
     * @param failures    the stations that raised an error, with the reason.
     * @param cancelled   true when the user stopped the import.
     */
    public ImportSummary(int parsed, int selected, int added, int updated,
                         int existing, int skipped, int failed, @NonNull String operationId,
                         @NonNull List<Failure> failures, boolean cancelled) {
        this.parsed = parsed;
        this.selected = selected;
        this.added = added;
        this.updated = updated;
        this.existing = existing;
        this.skipped = skipped;
        this.failed = failed;
        this.operationId = operationId == null ? "" : operationId;
        this.failures = Collections.unmodifiableList(
                new ArrayList<>(failures == null ? Collections.<Failure>emptyList() : failures));
        this.cancelled = cancelled;
    }

    /** The number of stations that the import wrote into the database. */
    public int getImported() {
        return added + updated;
    }

    /** True when the import changed the database. */
    public boolean hasChanges() {
        return added > 0 || updated > 0;
    }

    /**
     * The number of picked stations that were not written.
     *
     * <p>These are the stations that could not be used and the stations that
     * raised an error.</p>
     */
    public int getNotImported() {
        return skipped + failed;
    }

    /**
     * The number of the picked stations that the import has finished with.
     *
     * <p>It is smaller than the number of the picked stations when the user
     * stopped the import, because the stations that were not reached are
     * neither written nor left out.</p>
     */
    public int getProcessed() {
        return added + updated + existing + skipped + failed;
    }

    /**
     * Puts the numbers into a text.
     *
     * <p>The text may hold the placeholders {@code {parsed}},
     * {@code {selected}}, {@code {added}}, {@code {updated}},
     * {@code {existing}}, {@code {skipped}} and {@code {failed}}. Every
     * placeholder is replaced by its number, so the text can be a string
     * resource of the app.</p>
     *
     * @param template the text with the placeholders.
     * @return the text with the numbers in it.
     */
    @NonNull
    public String format(@NonNull String template) {
        String result = template;
        result = replace(result, "parsed", parsed);
        result = replace(result, "selected", selected);
        result = replace(result, "added", added);
        result = replace(result, "updated", updated);
        result = replace(result, "existing", existing);
        result = replace(result, "skipped", skipped);
        result = replace(result, "failed", failed);
        return result;
    }

    /**
     * Replaces one placeholder by its number.
     */
    @NonNull
    private static String replace(@NonNull String text, @NonNull String name, int value) {
        return text.replace("{" + name + "}", String.valueOf(value));
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ImportSummary)) {
            return false;
        }
        ImportSummary summary = (ImportSummary) other;
        return parsed == summary.parsed
                && selected == summary.selected
                && added == summary.added
                && updated == summary.updated
                && existing == summary.existing
                && skipped == summary.skipped
                && failed == summary.failed
                && cancelled == summary.cancelled;
    }

    @Override
    public int hashCode() {
        int result = parsed;
        result = 31 * result + selected;
        result = 31 * result + added;
        result = 31 * result + updated;
        result = 31 * result + existing;
        result = 31 * result + skipped;
        result = 31 * result + failed;
        result = 31 * result + (cancelled ? 1 : 0);
        return result;
    }

    @NonNull
    @Override
    public String toString() {
        return "ImportSummary{parsed=" + parsed
                + ", selected=" + selected
                + ", added=" + added
                + ", updated=" + updated
                + ", existing=" + existing
                + ", skipped=" + skipped
                + ", failed=" + failed
                + ", cancelled=" + cancelled
                + "}";
    }

    /**
     * The numbers of a running import.
     *
     * <p>The builder counts what happens while the stations are written. The
     * summary that it builds does not change afterwards.</p>
     */
    public static final class Builder {

        private int parsed;
        private int selected;
        private int added;
        private int updated;
        private int existing;
        private int skipped;
        private int failed;
        private String operationId = "";
        private final List<Failure> failures = new ArrayList<>();
        private boolean cancelled;

        /** The source gave this many stations. */
        @NonNull
        public Builder parsed(int count) {
            parsed = count;
            return this;
        }

        /** The user picked this many stations. */
        @NonNull
        public Builder selected(int count) {
            selected = count;
            return this;
        }

        /** A station was created in the database. */
        @NonNull
        public Builder added() {
            added++;
            return this;
        }

        /** A station of the database was changed. */
        @NonNull
        public Builder updated() {
            updated++;
            return this;
        }

        /** A station of the database was already there. */
        @NonNull
        public Builder existing() {
            existing++;
            return this;
        }

        /** A station could not be used. */
        @NonNull
        public Builder skipped() {
            skipped++;
            return this;
        }

        /** A station raised an error. */
        @NonNull
        public Builder failed() {
            failed++;
            return this;
        }

        /**
         * A station raised an error, and the reason of the error is known.
         *
         * <p>The reason is kept, so that the user can see why the station was
         * left out. The counter of the failed stations grows as it always
         * does.</p>
         *
         * @param name   the name of the station, as it is shown to the user.
         * @param reason the reason why the station could not be imported.
         */
        @NonNull
        public Builder failed(@NonNull String name, @NonNull String reason) {
            failed++;
            failures.add(new Failure(name, reason));
            return this;
        }

        /**
         * The user stopped the import.
         *
         * <p>The stations that were written before stay in the database, so
         * that the work that was done is not lost.</p>
         */
        @NonNull
        public Builder cancelled() {
            cancelled = true;
            return this;
        }

        /**
         * The name of the import operation.
         *
         * @param id the name of the operation, it is written into the log
         */
        @NonNull
        public Builder operationId(@NonNull String id) {
            operationId = id == null ? "" : id;
            return this;
        }

        /** The result of the import so far. */
        @NonNull
        public ImportSummary build() {
            return new ImportSummary(parsed, selected, added, updated, existing, skipped, failed,
                    operationId, failures, cancelled);
        }
    }

    /**
     * A station that raised an error, with the reason of the error.
     *
     * <p>The user wants to know why a station was left out, so the name of
     * the station and the reason are kept together.</p>
     */
    public static final class Failure {

        /** The name of the station, as it is shown to the user. */
        public final String name;

        /** The reason why the station could not be imported. */
        public final String reason;

        /**
         * Builds the failure of a station.
         *
         * @param name   the name of the station, as it is shown to the user.
         * @param reason the reason why the station could not be imported.
         */
        public Failure(@NonNull String name, @NonNull String reason) {
            this.name = name == null ? "" : name;
            this.reason = reason == null ? "" : reason;
        }

        /** The name of the station, as it is shown to the user. */
        @NonNull
        public String getName() {
            return name;
        }

        /** The reason why the station could not be imported. */
        @NonNull
        public String getReason() {
            return reason;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Failure)) {
                return false;
            }
            Failure failure = (Failure) other;
            return name.equals(failure.name) && reason.equals(failure.reason);
        }

        @Override
        public int hashCode() {
            return 31 * name.hashCode() + reason.hashCode();
        }

        @NonNull
        @Override
        public String toString() {
            return "ImportSummary.Failure{name=" + name + ", reason=" + reason + "}";
        }
    }

    /**
     * A name for an import operation.
     *
     * <p>The name has the time of the import in it and a number, so that two
     * imports that run in the same millisecond can still be told apart.</p>
     *
     * @return the name of the operation
     */
    @NonNull
    public static String newOperationId() {
        return "i" + Long.toHexString(System.currentTimeMillis())
                + "-" + Long.toHexString(OPERATION_COUNTER.incrementAndGet());
    }

    /** The number of the imports of this process. */
    private static final java.util.concurrent.atomic.AtomicLong OPERATION_COUNTER =
            new java.util.concurrent.atomic.AtomicLong();
}
