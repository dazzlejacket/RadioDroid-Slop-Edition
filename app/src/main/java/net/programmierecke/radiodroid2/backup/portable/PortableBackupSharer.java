package net.programmierecke.radiodroid2.backup.portable;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import net.programmierecke.radiodroid2.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Hands a portable backup to the share menu of Android.
 *
 * <p>The chooser of Android shows every app that can receive a file, including
 * LocalSend when the user has installed it. RadioDroid does not integrate one
 * sharing service specially; the file is offered through the standard menu,
 * so the user chooses the transport.</p>
 */
public final class PortableBackupSharer {

    private static final String FOLDER_NAME = "portable-backup-share";
    private static final String FILE_NAME = "radiodroid-backup.rdbackup";

    private PortableBackupSharer() {
    }

    /**
     * Writes a backup into the cache for sharing.
     *
     * <p>The method does file and database work and has to be called away
     * from the thread of the screen.</p>
     */
    @NonNull
    public static File writeShareFile(@NonNull Context context,
                                      boolean includeCredentials,
                                      @Nullable char[] passphrase,
                                      boolean includeSongHistory)
            throws IOException, PortableBackupException {
        File folder = new File(context.getCacheDir(), FOLDER_NAME);
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IOException("The share directory could not be created.");
        }
        File file = new File(folder, FILE_NAME);
        FileOutputStream output = new FileOutputStream(file);
        try {
            PortableBackupManager.exportBackup(context, output, includeCredentials,
                    passphrase, includeSongHistory);
        } finally {
            output.close();
        }
        return file;
    }

    /** Shows the share menu of Android for a backup file. */
    public static boolean share(@NonNull Context context, @NonNull File file) {
        try {
            Uri uri = FileProvider.getUriForFile(context,
                    context.getPackageName() + ".fileprovider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/zip");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (!(context instanceof Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(Intent.createChooser(intent,
                    context.getString(R.string.portable_backup_share_title)));
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
