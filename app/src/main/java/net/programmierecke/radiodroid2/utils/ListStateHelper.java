package net.programmierecke.radiodroid2.utils;

import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.R;

/**
 * Shows the state of a list of stations.
 *
 * <p>Every list of the app has the same three states: the list itself, the
 * spinner while the list is read and the text that says that there is nothing
 * to show. This class is the one place that decides which of the three is
 * shown, so that the lists of the app cannot disagree.</p>
 *
 * <p>The views are found in the layout of the screen, so the layout has to
 * hold a view with the id {@code progressLoading} and one with the id
 * {@code textViewEmpty}. The layout {@code view_list_state} holds both.</p>
 */
public class ListStateHelper {

    private final ProgressBar progress;
    private final TextView empty;

    public ListStateHelper(View root) {
        progress = root.findViewById(R.id.progressLoading);
        empty = root.findViewById(R.id.textViewEmpty);
    }

    /**
     * The list is read.
     */
    public void showLoading() {
        setVisibility(progress, View.VISIBLE);
        setVisibility(empty, View.GONE);
    }

    /**
     * The list is empty. The text tells the user what to do about it.
     *
     * @param message the text of the state
     */
    public void showEmpty(CharSequence message) {
        setVisibility(progress, View.GONE);
        if (empty == null) {
            return;
        }
        empty.setText(message);
        setVisibility(empty, View.VISIBLE);
    }

    /**
     * The list has stations.
     */
    public void showList() {
        setVisibility(progress, View.GONE);
        setVisibility(empty, View.GONE);
    }

    private static void setVisibility(@Nullable View view, int visibility) {
        if (view != null) {
            view.setVisibility(visibility);
        }
    }
}
