package net.programmierecke.radiodroid2.utils;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Applies the system window insets to the views of the main activity.
 *
 * <p>The app targets SDK 37, so the window is laid out edge to edge. Every
 * view that used to rely on {@code android:fitsSystemWindows} now gets its
 * padding from here instead, which keeps the layout identical on every API
 * level and lets the system bar icon appearance be chosen per navigation mode.
 *
 * <p>The padding decisions are computed by {@link #computePadding} so they can
 * be unit tested without an Android runtime.
 */
public final class EdgeToEdgeHelper {

    private EdgeToEdgeHelper() {
    }

    /**
     * Describes where the bottom system bar inset has to be applied.
     */
    public static final class Padding {
        public final int appBarTop;
        public final int contentLeft;
        public final int contentRight;
        public final int bottomNavigationBottom;
        public final int contentBottom;

        Padding(int appBarTop, int contentLeft, int contentRight,
                int bottomNavigationBottom, int contentBottom) {
            this.appBarTop = appBarTop;
            this.contentLeft = contentLeft;
            this.contentRight = contentRight;
            this.bottomNavigationBottom = bottomNavigationBottom;
            this.contentBottom = contentBottom;
        }
    }

    /**
     * Computes the padding that has to be applied to the different views.
     *
     * @param systemBarTop      height of the status bar (and of a display cutout in the top edge)
     * @param systemBarBottom   height of the navigation bar (and of a display cutout in the bottom edge)
     * @param systemBarLeft     width of the left system bar / cutout
     * @param systemBarRight    width of the right system bar / cutout
     * @param bottomNavigationVisible whether the bottom navigation bar is used
     */
    public static Padding computePadding(int systemBarTop, int systemBarBottom,
                                         int systemBarLeft, int systemBarRight,
                                         boolean bottomNavigationVisible) {
        // The app bar is padded at the top so the toolbar is not covered by the
        // status bar. Its background is the primary colour, so the status bar
        // area keeps the same colour it had when the status bar was opaque.
        int appBarTop = Math.max(systemBarTop, 0);

        // The content is inset horizontally in landscape, where a cutout or the
        // gesture handle can sit on the left or the right edge.
        int contentLeft = Math.max(systemBarLeft, 0);
        int contentRight = Math.max(systemBarRight, 0);

        // The bottom inset belongs to the bottom navigation bar when it is
        // visible. Otherwise the content itself has to end above the navigation
        // bar, otherwise the last list item would be hidden behind it.
        int bottomNavigationBottom = bottomNavigationVisible ? Math.max(systemBarBottom, 0) : 0;
        int contentBottom = bottomNavigationVisible ? 0 : Math.max(systemBarBottom, 0);

        return new Padding(appBarTop, contentLeft, contentRight,
                bottomNavigationBottom, contentBottom);
    }

    /**
     * Installs the insets of a simple secondary screen: the app bar goes below
     * the status bar, and the content ends above the navigation bar.
     */
    public static void installSimple(@NonNull View root,
                                     @NonNull View appBar,
                                     @NonNull View contentView) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Padding padding = computePadding(insets.top, insets.bottom, insets.left, insets.right, false);
            appBar.setPadding(appBar.getPaddingLeft(), padding.appBarTop,
                    appBar.getPaddingRight(), appBar.getPaddingBottom());
            contentView.setPadding(padding.contentLeft, contentView.getPaddingTop(),
                    padding.contentRight, padding.contentBottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    /**
     * Installs the window inset listener on the given root view.
     *
     * @param root                  the root view of the activity
     * @param appBarLayout          the app bar, padded at the top
     * @param drawerLayout          the drawer, padded horizontally
     * @param bottomNavigationView  the bottom navigation bar, padded at the bottom
     * @param contentView           the scrolling content, padded at the bottom when the
     *                              bottom navigation bar is not used
     */
    public static void install(@NonNull View root,
                               @NonNull AppBarLayout appBarLayout,
                               @NonNull DrawerLayout drawerLayout,
                               @NonNull BottomNavigationView bottomNavigationView,
                               @NonNull View contentView) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            applyInsets(windowInsets, appBarLayout, drawerLayout, bottomNavigationView, contentView);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private static void applyInsets(@NonNull WindowInsetsCompat windowInsets,
                                    @NonNull AppBarLayout appBarLayout,
                                    @NonNull DrawerLayout drawerLayout,
                                    @NonNull BottomNavigationView bottomNavigationView,
                                    @NonNull View contentView) {
        Insets insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

        boolean bottomNavigationVisible = bottomNavigationView.getVisibility() == View.VISIBLE;

        Padding padding = computePadding(insets.top, insets.bottom, insets.left, insets.right,
                bottomNavigationVisible);

        appBarLayout.setPadding(appBarLayout.getPaddingLeft(), padding.appBarTop,
                appBarLayout.getPaddingRight(), appBarLayout.getPaddingBottom());

        drawerLayout.setPadding(padding.contentLeft, drawerLayout.getPaddingTop(),
                padding.contentRight, drawerLayout.getPaddingBottom());

        bottomNavigationView.setPadding(bottomNavigationView.getPaddingLeft(),
                bottomNavigationView.getPaddingTop(), bottomNavigationView.getPaddingRight(),
                padding.bottomNavigationBottom);

        contentView.setPadding(contentView.getPaddingLeft(), contentView.getPaddingTop(),
                contentView.getPaddingRight(), padding.contentBottom);
    }
}
