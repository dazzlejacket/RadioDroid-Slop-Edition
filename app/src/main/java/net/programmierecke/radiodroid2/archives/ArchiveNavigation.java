package net.programmierecke.radiodroid2.archives;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.archives.ui.ActivityArchiveShow;

/**
 * The ways from one screen of the archives to the next.
 *
 * <p>The browse screens are destinations of the drawer, so they keep the
 * button of the drawer and go on the stack of the back key, and the screen
 * that plays a broadcast is an activity of its own, like the screen of the
 * songs of a recording.</p>
 */
public final class ArchiveNavigation {

    private ArchiveNavigation() {
    }

    /** Opens a screen of the archives on top of the current one. */
    public static void open(@NonNull Fragment from, @NonNull Fragment next) {
        FragmentTransaction transaction = from.requireActivity().getSupportFragmentManager()
                .beginTransaction();
        transaction.replace(R.id.containerView, next)
                .addToBackStack(String.valueOf(ActivityMain.FRAGMENT_FROM_BACKSTACK))
                .commit();
    }

    /** Writes the title of a screen of the archives on the toolbar. */
    public static void title(@NonNull Fragment fragment, @Nullable CharSequence title) {
        if (fragment.requireActivity() instanceof ActivityMain) {
            androidx.appcompat.widget.Toolbar toolbar = ((ActivityMain) fragment.requireActivity()).getToolbar();
            if (toolbar != null && title != null) {
                toolbar.setTitle(title);
            }
        }
    }

    /** Opens the screen that plays a broadcast. */
    public static void show(@NonNull Context context, @NonNull ArchiveEpisode episode,
                            long positionMs) {
        Intent intent = new Intent(context, ActivityArchiveShow.class);
        intent.putExtra(ActivityArchiveShow.EXTRA_EPISODE, ArchiveEpisodeJson.pack(episode));
        if (positionMs > 0L) {
            intent.putExtra(ActivityArchiveShow.EXTRA_POSITION, positionMs);
        }
        context.startActivity(intent);
    }
}
