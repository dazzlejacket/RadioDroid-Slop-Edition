package net.programmierecke.radiodroid2.station;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import android.annotation.TargetApi;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.fragment.app.FragmentActivity;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.ItemTouchHelper;

import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewStub;
import android.widget.*;

import com.google.android.material.color.MaterialColors;
import com.mikepenz.iconics.IconicsDrawable;
import com.mikepenz.iconics.IconicsSize;
import com.mikepenz.iconics.typeface.library.community.material.CommunityMaterial;
import com.mikepenz.iconics.view.IconicsImageButton;

import net.programmierecke.radiodroid2.*;
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable;
import net.programmierecke.radiodroid2.players.PlayStationTask;
import net.programmierecke.radiodroid2.players.selector.PlayerType;
import net.programmierecke.radiodroid2.utils.RecyclerItemMoveAndSwipeHelper;
import net.programmierecke.radiodroid2.service.PlayerService;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.utils.RecyclerItemSwipeHelper;
import net.programmierecke.radiodroid2.utils.SwipeableViewHolder;
import net.programmierecke.radiodroid2.views.TagsView;

public class ItemAdapterStation
        extends RecyclerView.Adapter<ItemAdapterStation.StationViewHolder>
        implements RecyclerItemMoveAndSwipeHelper.MoveAndSwipeCallback<ItemAdapterStation.StationViewHolder> {

    public interface StationActionsListener {
        void onStationClick(DataRadioStation station, int pos);

        void onStationMoved(int from, int to);

        void onStationSwiped(DataRadioStation station);

        void onStationMoveFinished();
    }

    public interface FilterListener {
        void onSearchCompleted(StationsFilter.SearchStatus searchStatus);
    }

    private final String TAG = "AdapterStations";

    List<DataRadioStation> stationsList;
    List<DataRadioStation> filteredStationsList = new ArrayList<>();

    int resourceId;

    public interface StationDragStateListener {
        void onStationDragStateChanged(boolean dragging);
    }

    StationActionsListener stationActionsListener;
    private StationDragStateListener dragStateListener;
    private FilterListener filterListener;
    private boolean supportsStationRemoval = false;
    boolean itemMoveEnabled = false;
    ItemTouchHelper itemTouchHelper;
    private StationsFilter.FilterType filterType = StationsFilter.FilterType.LOCAL;

    private boolean shouldLoadIcons;
    private java.util.Map<String, String> recommendationReasons = null;

    private IAdapterRefreshable refreshable;
    FragmentActivity activity;

    private final BroadcastReceiver updateUIReceiver;

    private int expandedPosition = -1;
    public int playingStationPosition = -1;

    Drawable stationImagePlaceholder;

    private final FavouriteManager favouriteManager;

    private StationsFilter filter;

    private final TagsView.TagSelectionCallback tagSelectionCallback = new TagsView.TagSelectionCallback() {
        @Override
        public void onTagSelected(String tag) {
            Intent i = new Intent(getContext(), ActivityMain.class);
            i.putExtra(ActivityMain.EXTRA_SEARCH_TAG, tag);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        }
    };

    class StationViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener, SwipeableViewHolder {
        View viewForeground;
        LinearLayout layoutMain;
        FrameLayout frameLayout;

        ImageView imageViewIcon;
        ImageView transparentImageView;
        ImageView starredStatusIcon;
        TextView textViewTitle;
        TextView textViewQualityBadge;
        TextView textViewShortDescription;
        TextView textViewTags;
        ImageButton buttonDragHandle;
        ImageButton buttonMore;

        View viewDetails;
        ViewStub stubDetails;
        IconicsImageButton buttonVisitWebsite;
        ImageButton buttonBookmark;
        ImageButton buttonMoveToFolder;
        ImageButton buttonShare;
        ImageView imageTrend;
        ImageButton buttonAddAlarm;
        TagsView viewTags;
        ImageButton buttonCreateShortcut;
        ImageButton buttonPlayInternalOrExternal;

        StationViewHolder(View itemView) {
            super(itemView);

            viewForeground = itemView.findViewById(R.id.station_foreground);
            layoutMain = itemView.findViewById(R.id.layoutMain);
            frameLayout = itemView.findViewById(R.id.frameLayout);

            imageViewIcon = itemView.findViewById(R.id.imageViewIcon);
            imageTrend = itemView.findViewById(R.id.trendStatusIcon);
            transparentImageView = itemView.findViewById(R.id.transparentCircle);
            starredStatusIcon = itemView.findViewById(R.id.starredStatusIcon);
            textViewTitle = itemView.findViewById(R.id.textViewTitle);
            textViewQualityBadge = itemView.findViewById(R.id.textViewQualityBadge);
            textViewShortDescription = itemView.findViewById(R.id.textViewShortDescription);
            textViewTags = itemView.findViewById(R.id.textViewTags);
            buttonDragHandle = itemView.findViewById(R.id.buttonDragHandle);
            buttonMore = itemView.findViewById(R.id.buttonMore);
            stubDetails = itemView.findViewById(R.id.stubDetails);

            itemView.setOnClickListener(this);

            // A long press opens the actions of the station, so that the
            // actions can be reached without hunting for the small button.
            itemView.setOnLongClickListener(v -> {
                toggleExpanded(this);
                return true;
            });
        }

        @Override
        public void onClick(View view) {
            if (stationActionsListener != null) {
                int pos = getBindingAdapterPosition();
                // The row may be gone already: a list that changed under the
                // finger of the user takes the row away.
                if (pos == RecyclerView.NO_POSITION || pos >= filteredStationsList.size()) {
                    return;
                }
                stationActionsListener.onStationClick(filteredStationsList.get(pos), pos);
            }
        }

        @Override
        public View getForegroundView() {
            return viewForeground;
        }
    }

    public ItemAdapterStation(FragmentActivity fragmentActivity, int resourceId, StationsFilter.FilterType filterType) {
        this.activity = fragmentActivity;
        this.resourceId = resourceId;
        this.filterType = filterType;

        stationImagePlaceholder = AppCompatResources.getDrawable(fragmentActivity, R.drawable.artwork_radio_fallback);

        RadioDroidApp radioDroidApp = (RadioDroidApp) fragmentActivity.getApplication();
        favouriteManager = radioDroidApp.getFavouriteManager();
        IntentFilter filter = new IntentFilter();
        filter.addAction(PlayerService.PLAYER_SERVICE_META_UPDATE);
        filter.addAction(DataRadioStation.RADIO_STATION_LOCAL_INFO_CHAGED);

        this.updateUIReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null) {
                    return;
                }

                switch (intent.getAction()) {
                    case PlayerService.PLAYER_SERVICE_META_UPDATE:
                        highlightCurrentStation();
                        break;
                    case DataRadioStation.RADIO_STATION_LOCAL_INFO_CHAGED:
                        String uuid = intent.getStringExtra(DataRadioStation.RADIO_STATION_UUID);
                        notifyChangedByStationUuid(uuid);
                        break;
                }

            }
        };

        LocalBroadcastManager.getInstance(getContext()).registerReceiver(this.updateUIReceiver, filter);
    }

    /**
     * The genres of the station.
     *
     * <p>A station that was made without genres has none of them. The list
     * is never empty, so that the row of the station can always be drawn.</p>
     */
    @NonNull
    private static String tagsOf(@NonNull DataRadioStation station) {
        return station.TagsAll == null ? "" : station.TagsAll;
    }

    public void setStationActionsListener(StationActionsListener stationActionsListener) {
        this.stationActionsListener = stationActionsListener;
    }

    public void setRecommendationReasons(@androidx.annotation.Nullable java.util.Map<String, String> reasons) {
        this.recommendationReasons = reasons;
    }

    public void setFilterListener(FilterListener filterListener) {
        this.filterListener = filterListener;
    }

    public void enableItemRemoval(RecyclerView recyclerView) {
        if (!supportsStationRemoval) {
            supportsStationRemoval = true;

            RecyclerItemSwipeHelper<StationViewHolder> swipeHelper = new RecyclerItemSwipeHelper<>(getContext(), 0, ItemTouchHelper.LEFT + ItemTouchHelper.RIGHT, this);
            new ItemTouchHelper(swipeHelper).attachToRecyclerView(recyclerView);
        }
    }

    public void setStationDragStateListener(StationDragStateListener listener) {
        dragStateListener = listener;
    }

    public void enableItemMoveAndRemoval(RecyclerView recyclerView) {
        itemMoveEnabled = true;
        if (!supportsStationRemoval) {
            supportsStationRemoval = true;

            RecyclerItemMoveAndSwipeHelper<StationViewHolder> swipeAndMoveHelper = new RecyclerItemMoveAndSwipeHelper<>(getContext(), ItemTouchHelper.UP | ItemTouchHelper.DOWN, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, this);
            itemTouchHelper = new ItemTouchHelper(swipeAndMoveHelper);
            itemTouchHelper.attachToRecyclerView(recyclerView);
        }
    }

    public void updateList(FragmentStarred refreshableList, List<DataRadioStation> stationsList) {
        this.refreshable = refreshableList;
        // The adapter keeps a copy of the list. The list of the manager is
        // changed in place when a station is added or removed, and a list
        // that is changed behind the back of the recycler is a crash of the
        // app: "Inconsistency detected. Invalid view holder adapter
        // position". The copy is made here, in the one place where the list
        // of the screen is put in place.
        this.stationsList = StationListLookup.copyForTheScreen(stationsList);
        this.filteredStationsList = StationListLookup.copyForTheScreen(stationsList);

        notifyStationsChanged();
    }

    private void notifyStationsChanged() {
        expandedPosition = -1;
        playingStationPosition = -1;

        shouldLoadIcons = Utils.shouldLoadIcons(getContext());

        highlightCurrentStation();

        notifyDataSetChanged();
    }

    @Override
    public StationViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        View v = inflater.inflate(resourceId, parent, false);

        return new StationViewHolder(v);
    }

    @Override
    public void onBindViewHolder(final StationViewHolder holder, int position) {
        final DataRadioStation station = filteredStationsList.get(position);

        SharedPreferences prefs = AppPreferences.of(getContext().getApplicationContext());
        boolean useCircularIcons = Utils.useCircularIcons(getContext());

        // The density of the row does not depend on the picture: a row without
        // a picture can be as compact as a row with one.
        if (prefs.getBoolean("compact_style", false)) {
            setupCompactStyle(holder);
        } else {
            setupRegularStyle(holder);
        }

        // Directory/broken state is supporting information, never an alarm
        // colour over the whole row. The expanded details and the text keep
        // the station readable in both themes.
        holder.itemView.setBackgroundColor(0x00000000);

        if (!shouldLoadIcons) {
            holder.imageViewIcon.setVisibility(View.GONE);
        } else {
            if (station.hasIcon()) {
                setupIcon(useCircularIcons, holder.imageViewIcon, holder.transparentImageView);
                PlayerServiceUtil.getStationIcon(holder.imageViewIcon, station.IconUrl);
            } else {
                com.bumptech.glide.Glide.with(holder.imageViewIcon).clear(holder.imageViewIcon);
                holder.transparentImageView.setVisibility(View.GONE);
                holder.imageViewIcon.setBackgroundColor(0x00000000);
                holder.imageViewIcon.setImageDrawable(stationImagePlaceholder);
            }

            if (prefs.getBoolean("icon_click_toggles_favorite", true)) {

                final boolean isInFavorites = favouriteManager.has(station.StationUuid);
                holder.imageViewIcon.setContentDescription(getContext().getApplicationContext().getString(isInFavorites ? R.string.detail_unstar : R.string.detail_star));
                holder.imageViewIcon.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        if (favouriteManager.has(station.StationUuid)) {
                            StationActions.removeFromFavourites(getContext(), view, station);
                        } else {
                            StationActions.markAsFavourite(getContext(), station);
                        }

                        int position = holder.getBindingAdapterPosition();
                        if (StationListLookup.mayBeNotified(position, getItemCount())) {
                            notifyItemChanged(position);
                        }
                    }
                });
            }
        }

        final int adapterPosition = holder.getBindingAdapterPosition();
        final boolean isExpanded = expandedPosition >= 0 && adapterPosition == expandedPosition;
        holder.textViewTags.setVisibility(isExpanded ? View.GONE : View.VISIBLE);

        setupDragHandle(holder);

        holder.buttonMore.setImageResource(isExpanded ? R.drawable.ic_expand_less_black_24dp : R.drawable.ic_expand_more_black_24dp);
        holder.buttonMore.setContentDescription(getContext().getApplicationContext().getString(isExpanded ? R.string.image_button_less : R.string.image_button_more));
        holder.buttonMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                toggleExpanded(holder);
            }
        });

        TypedValue tv = new TypedValue();
        if (playingStationPosition >= 0 && playingStationPosition == adapterPosition) {
            getContext().getTheme().resolveAttribute(R.attr.colorAccentMy, tv, true);
            holder.textViewTitle.setTextColor(tv.data);
                    
            // Add background highlight for Android TV
            if (Utils.isRunningOnTV(getContext())) {
                holder.itemView.setBackground(AppCompatResources.getDrawable(getContext(), R.drawable.selected_state));
            }
        } else {
            getContext().getTheme().resolveAttribute(R.attr.iconsInItemBackgroundColor, tv, true);
            holder.textViewTitle.setTextColor(tv.data);
            
            // Reset background for Android TV
            if (Utils.isRunningOnTV(getContext())) {
                getContext().getTheme().resolveAttribute(R.attr.selectableItemBackground, tv, true);
                holder.itemView.setBackgroundResource(tv.resourceId);
            }
        }

        holder.textViewTitle.setText(station.Name);
        if (holder.textViewQualityBadge != null) {
            StreamQuality verified = StreamQuality.getVerified(station.StationUuid);
            StreamQuality q = verified != null ? verified
                    : StreamQuality.reported(station.Codec, station.Bitrate, station.Hls);
            String badge = q.conciseLabel();
            if (badge.isEmpty()) {
                holder.textViewQualityBadge.setVisibility(View.GONE);
            } else {
                holder.textViewQualityBadge.setText(badge);
                holder.textViewQualityBadge.setContentDescription(badge);
                holder.textViewQualityBadge.setVisibility(View.VISIBLE);
            }
        }
        String reason = recommendationReasons != null ? recommendationReasons.get(station.StationUuid) : null;
        if (reason != null && !reason.isEmpty()) {
            holder.textViewShortDescription.setText(reason);
        } else {
            holder.textViewShortDescription.setText(station.getShortDetails(getContext()));
        }
        holder.textViewTags.setText(tagsOf(station).replace(",", ", "));

        boolean inFavourites = favouriteManager.has(station.StationUuid);
        holder.starredStatusIcon.setVisibility(inFavourites ? View.VISIBLE : View.GONE);
        holder.starredStatusIcon.setContentDescription(inFavourites ? getContext().getString(R.string.action_favorite) : "");

        boolean hasTrend = prefs.getBoolean("click_trend_icon_visible", true) && station.ClickTrend != 0;
        holder.imageTrend.setVisibility(hasTrend ? View.VISIBLE : View.GONE);
        if (hasTrend) {
            if (station.ClickTrend < 0) {
                holder.imageTrend.setImageResource(R.drawable.ic_trending_down_black_24dp);
                holder.imageTrend.setContentDescription(getContext().getString(R.string.icon_click_trend_decreasing));
            } else {
                holder.imageTrend.setImageResource(R.drawable.ic_trending_up_black_24dp);
                holder.imageTrend.setContentDescription(getContext().getString(R.string.icon_click_trend_increasing));
            }
        }

        Drawable flag = CountryFlagsLoader.getInstance().getFlag(activity, station.CountryCode);

        if (flag != null) {
            float k = flag.getMinimumWidth() / (float) flag.getMinimumHeight();
            float viewHeight = holder.textViewShortDescription.getTextSize();
            flag.setBounds(0, 0, (int) (k * viewHeight), (int) viewHeight);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            holder.textViewShortDescription.setCompoundDrawablesRelative(flag, null, null, null);
        } else {
            holder.textViewShortDescription.setCompoundDrawables(flag, null, null, null);
        }

        if (isExpanded) {
            holder.viewDetails = holder.stubDetails == null ? holder.viewDetails : holder.stubDetails.inflate();
            holder.stubDetails = null;
            holder.viewTags = holder.viewDetails.findViewById(R.id.viewTags);
            holder.buttonVisitWebsite = holder.viewDetails.findViewById(R.id.buttonVisitWebsite);
            holder.buttonShare = holder.viewDetails.findViewById(R.id.buttonShare);
            holder.buttonBookmark = holder.viewDetails.findViewById(R.id.buttonBookmark);
            holder.buttonMoveToFolder = holder.viewDetails.findViewById(R.id.buttonMoveToFolder);
            holder.buttonAddAlarm = holder.viewDetails.findViewById(R.id.buttonAddAlarm);
            holder.buttonCreateShortcut = holder.viewDetails.findViewById(R.id.buttonCreateShortcut);
            holder.buttonPlayInternalOrExternal = holder.viewDetails.findViewById(R.id.buttonPlayInRadioDroid);

            holder.buttonVisitWebsite.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    StationActions.openStationHomeUrl(activity, station);
                }
            });

            holder.buttonShare.setOnClickListener(view -> StationActions.share(activity, station));
            holder.viewDetails.findViewById(R.id.buttonRepairStreamLink).setOnClickListener(
                    view -> StationActions.editStreamLink(activity, station));
            holder.viewDetails.findViewById(R.id.buttonStationMetadata).setOnClickListener(
                    view -> {
                        collapseExpanded();
                        net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataDialog
                                .show(activity, station.StationUuid);
                    });
            View compareButton = holder.viewDetails.findViewById(R.id.buttonCompareStreams);
            if (compareButton != null) {
                compareButton.setOnClickListener(view -> showCompareStreamsDialog(station));
            }

            if (favouriteManager.has(station.StationUuid)) {
                // favorite stations should only be removed in the favorites view
                holder.buttonBookmark.setVisibility(View.GONE);
                holder.buttonMoveToFolder.setVisibility(View.VISIBLE);
                holder.buttonMoveToFolder.setOnClickListener(
                        view -> StationActions.moveToFolder(activity, station));
            } else {
                holder.buttonBookmark.setVisibility(View.VISIBLE);
                holder.buttonMoveToFolder.setVisibility(View.GONE);
                holder.buttonBookmark.setOnClickListener(view -> {
                    StationActions.markAsFavourite(getContext(), station);
                    int position1 = holder.getBindingAdapterPosition();
                    if (StationListLookup.mayBeNotified(position1, getItemCount())) {
                        notifyItemChanged(position1);
                    }
                });
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1
                    && getContext().getApplicationContext().getSystemService(ShortcutManager.class).isRequestPinShortcutSupported()) {
                holder.buttonCreateShortcut.setVisibility(View.VISIBLE);
                holder.buttonCreateShortcut.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        station.prepareShortcut(getContext(), new CreatePinShortcutListener());
                    }
                });
            } else {
                holder.buttonCreateShortcut.setVisibility(View.INVISIBLE);
            }

            holder.buttonAddAlarm.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    StationActions.setAsAlarm(activity, station);
                }
            });

            if (prefs.getBoolean("play_external", false)) {
                holder.buttonPlayInternalOrExternal.setOnClickListener(v -> {
                    StationActions.playInRadioDroid(getContext(), station);
                });
            } else {
                Context context = getContext();
                holder.buttonPlayInternalOrExternal.setContentDescription(getContext().getString(R.string.detail_play_in_external_player));
                IconicsDrawable drawable = new IconicsDrawable(getContext(), CommunityMaterial.Icon2.cmd_play_box_outline);
                float density = getContext().getResources().getDisplayMetrics().density;
                drawable.setSizeXPx((int)(24 * density));
                drawable.setSizeYPx((int)(24 * density));
                holder.buttonPlayInternalOrExternal.setImageDrawable(drawable);
                holder.buttonPlayInternalOrExternal.setOnClickListener(v -> Utils.playAndWarnIfMetered((RadioDroidApp) context.getApplicationContext(), station,
                        PlayerType.EXTERNAL, () -> PlayStationTask.playExternal(station, context).execute()));
            }
            String[] tags = tagsOf(station).split(",");
            holder.viewTags.setTags(Arrays.asList(tags));
            holder.viewTags.setTagSelectionCallback(tagSelectionCallback);
        }
        if (holder.viewDetails != null)
            holder.viewDetails.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
    }

    @TargetApi(26)
    public class CreatePinShortcutListener implements DataRadioStation.ShortcutReadyListener {
        @Override
        public void onShortcutReadyListener(ShortcutInfo shortcut) {
            ShortcutManager shortcutManager = getContext().getApplicationContext().getSystemService(ShortcutManager.class);
            if (shortcutManager.isRequestPinShortcutSupported()) {
                shortcutManager.requestPinShortcut(shortcut, null);
            }
        }
    }

    @Override
    public int getItemCount() {
        if (filteredStationsList != null) {
            return filteredStationsList.size();
        }
        return 0;
    }

    @Override
    public void onSwiped(StationViewHolder viewHolder, int direction) {
        final int position = viewHolder.getBindingAdapterPosition();
        // The row may be gone already: a list that changed under the finger
        // of the user takes the row away.
        if (position == RecyclerView.NO_POSITION || position >= filteredStationsList.size()) {
            return;
        }
        stationActionsListener.onStationSwiped(filteredStationsList.get(position));
    }

    @Override
    public void onDragged(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, double dX, double dY) {

    }

    @Override
    public void onMoveStarted(StationViewHolder viewHolder) {
        if (dragStateListener != null) {
            dragStateListener.onStationDragStateChanged(true);
        }
    }

    @Override
    public void onMoved(StationViewHolder viewHolder, int from, int to) {
        RecyclerView recyclerView = viewHolder.itemView.getParent() instanceof RecyclerView
                ? (RecyclerView) viewHolder.itemView.getParent() : null;
        int localFrom = positionInThisAdapter(recyclerView, viewHolder, from);
        int localTo = positionInThisAdapter(recyclerView, viewHolder, to);
        if (localFrom == RecyclerView.NO_POSITION || localTo == RecyclerView.NO_POSITION
                || localFrom >= filteredStationsList.size() || localTo >= filteredStationsList.size()) {
            return;
        }
        DataRadioStation moved = filteredStationsList.remove(localFrom);
        filteredStationsList.add(localTo, moved);
        stationActionsListener.onStationMoved(localFrom, localTo);
        notifyItemMoved(localFrom, localTo);
    }

    void setupDragHandle(StationViewHolder holder) {
        if (holder.buttonDragHandle == null) {
            return;
        }
        holder.buttonDragHandle.setVisibility(itemMoveEnabled ? View.VISIBLE : View.GONE);
        holder.buttonDragHandle.setOnTouchListener((view, event) -> {
            if (itemMoveEnabled && itemTouchHelper != null
                    && event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                itemTouchHelper.startDrag(holder);
            }
            return true;
        });
    }

    /**
     * The position of a row inside this adapter. In the favourites root the
     * station adapter stands behind the folder adapter inside a ConcatAdapter,
     * so the position of the RecyclerView is not the position of the station.
     */
    private int positionInThisAdapter(RecyclerView recyclerView, StationViewHolder viewHolder, int position) {
        if (recyclerView != null && recyclerView.getAdapter() instanceof ConcatAdapter) {
            return ((ConcatAdapter) recyclerView.getAdapter())
                    .findRelativeAdapterPositionIn(this, viewHolder, position);
        }
        return position;
    }

    @Override
    public void onMoveEnded(StationViewHolder viewHolder) {
        if (dragStateListener != null) {
            dragStateListener.onStationDragStateChanged(false);
        }
        stationActionsListener.onStationMoveFinished();
    }

    @Override
    public void onDetachedFromRecyclerView(RecyclerView recyclerView) {
        LocalBroadcastManager.getInstance(getContext()).unregisterReceiver(updateUIReceiver);
    }

    public StationsFilter getFilter() {
        if (filter == null) {
            filter = new StationsFilter(getContext(), filterType, new StationsFilter.DataProvider() {
                @Override
                public List<DataRadioStation> getOriginalStationList() {
                    return stationsList;
                }

                @Override
                public void notifyFilteredStationsChanged(StationsFilter.SearchStatus status, List<DataRadioStation> filteredStations) {
                    filteredStationsList = filteredStations;

                    notifyStationsChanged();

                    if (filterListener != null) {
                        filterListener.onSearchCompleted(status);
                    }
                }
            });
        }

        return filter;
    }

    Context getContext() {
        return activity;
    }


    void setupIcon(boolean useCircularIcons, ImageView imageView, ImageView transparentImageView) {
        if (useCircularIcons) {
            transparentImageView.setVisibility(View.VISIBLE);
            imageView.getLayoutParams().height = imageView.getLayoutParams().height = imageView.getLayoutParams().width;
            imageView.setBackgroundColor(getContext().getResources().getColor(android.R.color.black));
        }
    }

    private void setupCompactStyle(final StationViewHolder holder) {
        setRowDensity(holder,
                R.dimen.compact_style_item_minimum_height,
                R.dimen.compact_style_icon_width,
                R.dimen.compact_style_icon_height);

        holder.textViewShortDescription.setVisibility(View.GONE);
    }

    /**
     * Makes the row of a station comfortable: the picture of the station, the
     * line that describes it and its tags are shown.
     *
     * <p>The row of the list is drawn again and again, and a row that was
     * compact before can be comfortable now, so the numbers are set every
     * time and not only when the row is compact.</p>
     *
     * @param holder the row of the station
     */
    private void setupRegularStyle(final StationViewHolder holder) {
        setRowDensity(holder,
                R.dimen.regular_style_item_minimum_height,
                R.dimen.regular_style_icon_width,
                R.dimen.regular_style_icon_height);

        holder.textViewShortDescription.setVisibility(View.VISIBLE);
    }

    /**
     * Sets the size of the parts of a row of a station.
     *
     * <p>The numbers come from the resources, so that the row of the layout
     * and the row of the adapter cannot disagree.</p>
     *
     * @param holder           the row of the station
     * @param minimumHeightId  the smallest height of the row
     * @param iconWidthId      the width of the picture
     * @param iconHeightId     the height of the picture
     */
    private void setRowDensity(@NonNull final StationViewHolder holder,
                               int minimumHeightId,
                               int iconWidthId,
                               int iconHeightId) {
        final Resources resources = getContext().getResources();

        holder.layoutMain.setMinimumHeight(resources.getDimensionPixelSize(minimumHeightId));

        ViewGroup.LayoutParams containerParams = holder.frameLayout.getLayoutParams();
        containerParams.width = resources.getDimensionPixelSize(iconWidthId);
        containerParams.height = resources.getDimensionPixelSize(iconHeightId);
        holder.frameLayout.setLayoutParams(containerParams);

        ViewGroup.LayoutParams iconParams = holder.imageViewIcon.getLayoutParams();
        iconParams.width = resources.getDimensionPixelSize(iconWidthId);
        iconParams.height = resources.getDimensionPixelSize(iconHeightId);
        holder.imageViewIcon.setLayoutParams(iconParams);

        ViewGroup.LayoutParams circleParams = holder.transparentImageView.getLayoutParams();
        circleParams.width = resources.getDimensionPixelSize(iconWidthId);
        circleParams.height = resources.getDimensionPixelSize(iconHeightId);
        holder.transparentImageView.setLayoutParams(circleParams);
    }

    /**
     * Opens the actions of a station, or closes them when they are open.
     *
     * <p>The actions of the station are in the row itself, so that they are
     * reached without a menu that hides them. The row that was open before is
     * closed, so that only one row is open at a time.</p>
     *
     * @param holder the row of the station
     */
    private void collapseExpanded() {
        int prev = expandedPosition;
        if (prev >= 0) {
            expandedPosition = -1;
            if (StationListLookup.mayBeNotified(prev, getItemCount())) {
                notifyItemChanged(prev);
            }
        }
    }

    private void toggleExpanded(@NonNull final StationViewHolder holder) {
        final int position = holder.getBindingAdapterPosition();
        if (position == RecyclerView.NO_POSITION) {
            return;
        }

        // Notify prev item change
        if (StationListLookup.mayBeNotified(expandedPosition, getItemCount())) {
            notifyItemChanged(expandedPosition);
        }

        expandedPosition = expandedPosition == position ? -1 : position;

        // Notify current item changed
        if (StationListLookup.mayBeNotified(expandedPosition, getItemCount())) {
            notifyItemChanged(expandedPosition);
        }
    }

    private void highlightCurrentStation() {
        if (!PlayerServiceUtil.isPlaying()) return;
        if (filteredStationsList == null) return;

        int oldPlayingStationPosition = playingStationPosition;

        String currentStationUuid = PlayerServiceUtil.getStationId();
        playingStationPosition = -1;
        for (int i = 0; i < filteredStationsList.size(); i++) {
            if (filteredStationsList.get(i).StationUuid.equals(currentStationUuid)) {
                playingStationPosition = i;
                break;
            }
        }
        if (playingStationPosition != oldPlayingStationPosition) {
            // The list may have become shorter while the row was open. A row
            // that is not in the list any more may not be told about a
            // change: the recycler would end the app with "Inconsistency
            // detected. Invalid view holder adapter position".
            if (StationListLookup.mayBeNotified(oldPlayingStationPosition, getItemCount()))
                notifyItemChanged(oldPlayingStationPosition);
            if (StationListLookup.mayBeNotified(playingStationPosition, getItemCount()))
                notifyItemChanged(playingStationPosition);
        }
    }

    private void notifyChangedByStationUuid(String uuid) {
        // The list is read into a variable of its own. The field is replaced
        // when the list of the screen is built again, and a field that is
        // read twice can be a list of one length in the check and of
        // another length in the access - which is a crash of the app.
        final List<DataRadioStation> stations = filteredStationsList;
        final int position = StationListLookup.indexOfStationUuid(stations, uuid);
        if (position < 0) {
            return;
        }
        if (position < getItemCount()) {
            notifyItemChanged(position);
        }
    }

    private void showCompareStreamsDialog(@NonNull DataRadioStation target) {
        final String groupKey = StreamQuality.normalizeStationGroupName(target.Name);
        final java.util.LinkedHashMap<String, DataRadioStation> candidates = new java.util.LinkedHashMap<>();
        if (target.StationUuid != null && !target.StationUuid.isEmpty()) {
            candidates.put(target.StationUuid, target);
        }
        List<DataRadioStation> pool = stationsList != null ? stationsList : filteredStationsList;
        if (pool != null && !groupKey.isEmpty()) {
            for (DataRadioStation s : pool) {
                if (s == null || s.Name == null) continue;
                String key = StreamQuality.normalizeStationGroupName(s.Name);
                if (key.equals(groupKey) || key.contains(groupKey) || groupKey.contains(key)) {
                    String id = (s.StationUuid != null && !s.StationUuid.isEmpty()) ? s.StationUuid : s.StreamUrl;
                    if (id != null && !candidates.containsKey(id)) {
                        candidates.put(id, s);
                    }
                }
            }
        }
        String prefKey = AppPreferences.of(getContext()).getString("settings_preferred_quality", "auto");
        final StreamQuality.PreferredQuality preferred = StreamQuality.PreferredQuality.fromKey(prefKey);
        final List<DataRadioStation> ranked = new ArrayList<>(candidates.values());
        java.util.Collections.sort(ranked, (a, b) -> {
            StreamQuality qa = StreamQuality.getVerified(a.StationUuid);
            if (qa == null) qa = StreamQuality.reported(a.Codec, a.Bitrate, a.Hls);
            StreamQuality qb = StreamQuality.getVerified(b.StationUuid);
            if (qb == null) qb = StreamQuality.reported(b.Codec, b.Bitrate, b.Hls);
            return Integer.compare(preferred.score(qb), preferred.score(qa));
        });

        if (ranked.size() <= 1) {
            Toast.makeText(getContext(), R.string.quality_compare_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] items = new CharSequence[ranked.size()];
        for (int i = 0; i < ranked.size(); i++) {
            DataRadioStation s = ranked.get(i);
            StreamQuality verified = StreamQuality.getVerified(s.StationUuid);
            StreamQuality q = verified != null ? verified : StreamQuality.reported(s.Codec, s.Bitrate, s.Hls);
            String label = q.nowPlayingLabel();
            String prefix = (i == 0 ? "\u2605 " : "");
            items[i] = prefix + s.Name + (label.isEmpty() ? "" : "\n" + label);
        }
        new androidx.appcompat.app.AlertDialog.Builder(activity)
                .setTitle(getContext().getString(R.string.quality_compare_title, target.Name))
                .setItems(items, (dialog, which) -> {
                    if (which >= 0 && which < ranked.size()) {
                        DataRadioStation chosen = ranked.get(which);
                        if (stationActionsListener != null) {
                            stationActionsListener.onStationClick(chosen, which);
                        } else {
                            RadioDroidApp app = (RadioDroidApp) activity.getApplication();
                            Utils.showPlaySelection(app, chosen, activity.getSupportFragmentManager());
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
