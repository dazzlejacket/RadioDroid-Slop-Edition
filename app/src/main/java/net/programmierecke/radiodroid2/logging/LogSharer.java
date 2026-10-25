package net.programmierecke.radiodroid2.logging;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import net.programmierecke.radiodroid2.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.List;

/**
 * Hands the log over to somebody else.
 *
 * <p>The log is written into a file of the cache of the app and the file is
 * then offered to the other apps of the phone. A file is used instead of a
 * long text, because a long text does not fit into the message of an
 * intent.</p>
 */
public final class LogSharer {

    private static final String FOLDER_NAME = "logs";
    private static final Charset CHARSET = Charset.forName("UTF-8");

    private LogSharer() {
    }

    /**
     * Writes the given lines into a file and lets the user pick an app to
     * send it to.
     *
     * @param context the context of the app
     * @param entries the lines to share
     * @return true when the file was written and the chooser was shown
     */
    public static boolean share(Context context, List<LogEntry> entries) {
        if (context == null || entries == null || entries.isEmpty()) {
            return false;
        }
        File file = writeFile(context, AppLog.exportAsText(entries));
        if (file == null) {
            return false;
        }
        try {
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (!(context instanceof Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.log_share_title)));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Writes the given text into a file of the cache of the app.
     *
     * @param context the context of the app
     * @param text the text of the log
     * @return the file, or null when it could not be written
     */
    public static File writeFile(Context context, String text) {
        if (context == null || text == null) {
            return null;
        }
        try {
            File folder = new File(context.getCacheDir(), FOLDER_NAME);
            if (!folder.exists() && !folder.mkdirs()) {
                return null;
            }
            File file = new File(folder, context.getString(R.string.log_share_file_name));
            Writer writer = new OutputStreamWriter(new FileOutputStream(file, false), CHARSET);
            try {
                writer.write(text);
                writer.flush();
            } finally {
                writer.close();
            }
            return file;
        } catch (IOException e) {
            return null;
        }
    }
}
