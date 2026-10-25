package net.programmierecke.radiodroid2.importing;

/**
 * The events of the import that the other screens of the app listen to.
 */
public final class ImportEvents {

    /**
     * The action of the broadcast that tells the app that an import has
     * finished.
     *
     * <p>The screen with the folders listens to it and reads the folders
     * again, so that the imported stations are shown without a restart of the
     * app.</p>
     */
    public static final String ACTION_IMPORT_FINISHED =
            "net.programmierecke.radiodroid2.importing.finished";

    private ImportEvents() {
    }
}
