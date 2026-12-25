package net.programmierecke.radiodroid2.station;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.importing.ImportEvents;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The folders that group the favourites of the user.
 *
 * <p>The screen shows the folders as a tree, so that a folder can hold other
 * folders. Tapping a folder shows the stations inside it, a long press of a
 * station starts the selection, so that several stations can be moved into a
 * folder at once.</p>
 *
 * <p>The rules of the folders live in the {@link FolderManager}, the rules of
 * the tree live in the {@link FolderTreeBuilder}.</p>
 */
public class FragmentFolders extends Fragment {

    private static final String TAG = "FragmentFolders";
    private static final String ARG_OPEN_FOLDER_ID = "open_folder_id";

    /** The id of the entry that holds the favourites without a folder. */
    static final String ID_UNFILED = "__unfiled__";

    /** Creates the screen, optionally opened directly inside one folder. */
    public static FragmentFolders forFolder(@Nullable String folderId) {
        FragmentFolders fragment = new FragmentFolders();
        if (folderId != null) {
            Bundle arguments = new Bundle();
            arguments.putString(ARG_OPEN_FOLDER_ID, folderId);
            fragment.setArguments(arguments);
        }
        return fragment;
    }

    private static final int MENU_RENAME = 1;
    private static final int MENU_MOVE = 2;
    private static final int MENU_DELETE = 3;
    private static final int MENU_FROM_GENRE = 11;
    private static final int MENU_FROM_LOCATION = 12;
    private static final int MENU_FROM_LANGUAGE = 13;

    private RecyclerView recyclerViewFolders;
    private RecyclerView recyclerViewStations;
    private FolderAdapter folderAdapter;
    private FolderStationAdapter stationAdapter;
    private TextView textViewEmpty;
    private TextView textViewFolderPath;
    private ImageButton buttonBack;
    private MaterialButton buttonNewFolder;
    private MaterialButton buttonCreateFrom;
    private View layoutSelection;
    private TextView textViewSelectionCount;
    private MaterialButton buttonMoveToFolder;
    private ProgressBar progressLoading;

    private FolderManager folderManager;
    private StationRepository stationRepository;
    private FavouriteManager favouriteManager;

    private final FolderTreeBuilder treeBuilder = new FolderTreeBuilder();

    /** The folders of the database, as they were read the last time. */
    private final List<StationFolder> loadedFolders = new ArrayList<>();

    /** The stations that are shown right now. */
    private final List<DataRadioStation> shownStations = new ArrayList<>();

    /** The uuids of the stations that the user has selected. */
    private final List<String> selectedStations = new ArrayList<>();

    /** Tells the screen that an import has brought new folders and stations. */
    private final BroadcastReceiver importReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            reloadFolders();
        }
    };

    /** The folder that is open, or null for the favourites without a folder. */
    @Nullable
    private String openFolderId = null;

    /** The folder that is opened after its tree has been read once. */
    @Nullable
    private String initiallyOpenFolderId = null;

    /** True while a folder is open and the tree is not shown. */
    private boolean folderOpen = false;

    /** The click of a row must not start a playback after a long press. */
    private boolean selecting;
    private MaterialButton buttonSelectStations;

    private boolean suppressNextClick = false;

    private ExecutorService backgroundExecutor;
    private Handler mainHandler;
    private GestureDetector gestureDetector;

    @Nullable
    private OnBackPressedCallback backCallback;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        backgroundExecutor = Executors.newSingleThreadExecutor(
                runnable -> new Thread(runnable, "RadioDroidFolders"));
        mainHandler = new Handler(Looper.getMainLooper());
        if (getArguments() != null) {
            initiallyOpenFolderId = getArguments().getString(ARG_OPEN_FOLDER_ID);
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_folders, container, false);

        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        favouriteManager = radioDroidApp.getFavouriteManager();
        folderManager = new FolderManager(radioDroidApp);
        stationRepository = new StationRepository(radioDroidApp);

        recyclerViewFolders = view.findViewById(R.id.recyclerViewFolders);
        recyclerViewStations = view.findViewById(R.id.recyclerViewStations);
        textViewEmpty = view.findViewById(R.id.textViewEmpty);
        textViewFolderPath = view.findViewById(R.id.textViewFolderPath);
        buttonBack = view.findViewById(R.id.buttonBack);
        buttonNewFolder = view.findViewById(R.id.buttonNewFolder);
        buttonCreateFrom = view.findViewById(R.id.buttonCreateFrom);
        layoutSelection = view.findViewById(R.id.layoutSelection);
        textViewSelectionCount = view.findViewById(R.id.textViewSelectionCount);
        buttonSelectStations = view.findViewById(R.id.buttonSelectStations);
        buttonSelectStations.setOnClickListener(v -> {
            selecting = true;
            updateSelectionBar();
        });
        buttonMoveToFolder = view.findViewById(R.id.buttonMoveToFolder);
        progressLoading = view.findViewById(R.id.progressLoading);

        setupFolderList();
        setupStationList();

        buttonBack.setOnClickListener(v -> closeFolder());
        buttonNewFolder.setOnClickListener(v -> showNameDialog(null));
        buttonCreateFrom.setOnClickListener(this::showCreateFromMenu);
        buttonMoveToFolder.setOnClickListener(v -> showMoveStationsPicker());
        view.findViewById(R.id.buttonClearSelection).setOnClickListener(v -> clearSelection());

        showTree();

        loadTree();

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // the back button leaves the folder that is open
        backCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                closeFolder();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);
    }

    @Override
    public void onResume() {
        super.onResume();

        if (getActivity() instanceof ActivityMain) {
            Toolbar toolbar = ((ActivityMain) getActivity()).getToolbar();
            if (toolbar != null) {
                toolbar.setTitle(R.string.folders_title);
            }
        }
    }

    @Override
    public void onStart() {
        super.onStart();

        // An import can bring new folders and new stations, so the tree is
        // read again when it tells the screen that it is done.
        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(
                importReceiver, new IntentFilter(ImportEvents.ACTION_IMPORT_FINISHED));
    }

    @Override
    public void onStop() {
        super.onStop();

        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(importReceiver);
    }

    /**
     * Reads the folders and the stations of the open folder again.
     */
    public void reloadFolders() {
        if (!isAdded() || getView() == null) {
            return;
        }
        loadTree();
        if (folderOpen) {
            loadStations(openFolderId);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        if (recyclerViewFolders != null) {
            recyclerViewFolders.setAdapter(null);
        }
        if (recyclerViewStations != null) {
            recyclerViewStations.setAdapter(null);
        }

        backCallback = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (backgroundExecutor != null) {
            backgroundExecutor.shutdownNow();
            backgroundExecutor = null;
        }
    }

    /**
     * Fills the list with the folders.
     */
    private void setupFolderList() {
        folderAdapter = new FolderAdapter(requireContext());
        folderAdapter.setFolderActionsListener(new FolderAdapter.FolderActionsListener() {
            @Override
            public void onFolderClick(@NonNull FolderTreeBuilder.Node node, int position) {
                openFolder(node);
            }

            @Override
            public void onFolderToggle(@NonNull FolderTreeBuilder.Node node, int position) {
                treeBuilder.toggleExpanded(node.getId());
                refreshTree();
            }

            @Override
            public void onFolderMore(@NonNull FolderTreeBuilder.Node node, int position, @NonNull View anchor) {
                showFolderMenu(node, anchor);
            }

            @Override
            public void onFolderLongClick(@NonNull FolderTreeBuilder.Node node, int position, @NonNull View anchor) {
                showFolderMenu(node, anchor);
            }
        });

        LinearLayoutManager llm = new LinearLayoutManager(getContext());
        llm.setOrientation(RecyclerView.VERTICAL);

        recyclerViewFolders.setLayoutManager(llm);
        recyclerViewFolders.setAdapter(folderAdapter);
    }

    /**
     * Fills the list with the stations of the open folder.
     */
    private void setupStationList() {
        stationAdapter = new FolderStationAdapter(requireActivity());
        stationAdapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                onStationTapped(station);
            }

            @Override
            public void onStationMoved(int from, int to) {
                // the stations of a folder are not moved around
            }

            @Override
            public void onStationSwiped(DataRadioStation station) {
                // the stations are not removed here
            }

            @Override
            public void onStationMoveFinished() {
                // the stations of a folder are not moved around
            }
        });

        LinearLayoutManager llm = new LinearLayoutManager(getContext());
        llm.setOrientation(RecyclerView.VERTICAL);

        recyclerViewStations.setLayoutManager(llm);
        recyclerViewStations.setAdapter(stationAdapter);

        gestureDetector = new GestureDetector(requireContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(@NonNull MotionEvent e) {
                        return true;
                    }

                    @Override
                    public void onLongPress(@NonNull MotionEvent e) {
                        onStationLongPress(e);
                    }
                });

        // a long press of a station starts the selection of the stations
        recyclerViewStations.addOnItemTouchListener(new RecyclerView.OnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView recyclerView, @NonNull MotionEvent e) {
                gestureDetector.onTouchEvent(e);
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    // the click of the row must not start a playback, when the
                    // row was long pressed before
                    recyclerView.post(() -> suppressNextClick = false);
                }
                return false;
            }

            @Override
            public void onTouchEvent(@NonNull RecyclerView recyclerView, @NonNull MotionEvent e) {
            }

            @Override
            public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            }
        });
    }

    /**
     * Reads the folders of the database and shows them as a tree.
     */
    private void loadTree() {
        final String unfiledName = getString(R.string.folders_unfiled);

        showLoading();

        backgroundExecutor.execute(() -> {
            List<StationFolder> folders;
            Map<String, FolderAdapter.Tile> tiles = new HashMap<>();
            try {
                stationRepository.ensureFavoriteRows(favouriteManager.snapshot());
                folders = folderManager.getFolders();
                tiles.put(ID_UNFILED, readTile(null));
                List<FolderTreeBuilder.FolderItem> tileItems = new ArrayList<>();
                Map<String, List<StationEntity>> stationsByFolder = new HashMap<>();
                for (StationFolder folder : folders) {
                    tileItems.add(new FolderTreeBuilder.FolderItem(folder.id, folder.name,
                            folder.parentId, folder.sortOrder));
                    stationsByFolder.put(folder.id, folderManager.getStations(folder.id));
                }
                for (StationFolder folder : folders) {
                    tiles.put(folder.id, readTile(folder.id, tileItems, stationsByFolder));
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Could not read the folders: " + e);
                folders = new ArrayList<>();
            }

            final List<StationFolder> readFolders = folders;
            final List<FolderTreeBuilder.FolderItem> items = new ArrayList<>();
            items.add(new FolderTreeBuilder.FolderItem(ID_UNFILED, unfiledName, null, Integer.MIN_VALUE));
            for (StationFolder folder : readFolders) {
                items.add(new FolderTreeBuilder.FolderItem(folder.id, folder.name, folder.parentId,
                        folder.sortOrder));
            }

            mainHandler.post(() -> {
                if (!isAdded() || getView() == null) {
                    return;
                }
                loadedFolders.clear();
                loadedFolders.addAll(readFolders);
                folderAdapter.setTiles(tiles);
                treeBuilder.build(items);
                refreshTree();
                openTheInitiallyRequestedFolder();
                hideLoading();
            });
        });
    }

    private FolderAdapter.Tile readTile(@Nullable String folderId) {
        List<StationEntity> stations = folderManager.getStations(folderId);
        for (StationEntity station : stations) {
            if (station.iconUrl != null && !station.iconUrl.isEmpty()) {
                return new FolderAdapter.Tile(stations.size(), station.iconUrl);
            }
        }
        return new FolderAdapter.Tile(stations.size(), null);
    }

    private FolderAdapter.Tile readTile(@NonNull String folderId,
                                        @NonNull List<FolderTreeBuilder.FolderItem> items,
                                        @NonNull Map<String, List<StationEntity>> stationsByFolder) {
        FolderTilePlanner.Summary summary = FolderTilePlanner.summarize(folderId, items, stationsByFolder);
        return new FolderAdapter.Tile(summary.stationCount, summary.artworkUrl);
    }

    /**
     * Shows the rows of the tree.
     */
    private void refreshTree() {
        if (folderAdapter == null) {
            return;
        }
        folderAdapter.updateList(treeBuilder.getVisibleRows());
    }

    /** Opens the folder that brought the user here, when it still exists. */
    private void openTheInitiallyRequestedFolder() {
        if (initiallyOpenFolderId == null) {
            return;
        }
        String requestedId = initiallyOpenFolderId;
        initiallyOpenFolderId = null;
        FolderTreeBuilder.Node node = treeBuilder.getNode(requestedId);
        if (node != null) {
            openFolder(node);
        }
    }

    /**
     * Shows the tree of the folders.
     */
    private void showTree() {
        recyclerViewFolders.setVisibility(View.VISIBLE);
        recyclerViewStations.setVisibility(View.GONE);
        buttonBack.setVisibility(View.GONE);
        viewFolderPath(false);
        textViewEmpty.setVisibility(View.GONE);

        folderOpen = false;
        buttonSelectStations.setVisibility(View.GONE);
        openFolderId = null;
        if (backCallback != null) {
            backCallback.setEnabled(false);
        }
    }

    /**
     * Opens a folder and shows the stations inside it.
     */
    private void openFolder(@NonNull FolderTreeBuilder.Node node) {
        String folderId = ID_UNFILED.equals(node.getId()) ? null : node.getId();

        folderOpen = true;
        openFolderId = folderId;
        clearSelection();

        recyclerViewFolders.setVisibility(View.GONE);
        recyclerViewStations.setVisibility(View.VISIBLE);
        buttonBack.setVisibility(View.VISIBLE);
        viewFolderPath(true);
        textViewFolderPath.setText(node.getName());
        buttonSelectStations.setVisibility(View.GONE);
        if (backCallback != null) {
            backCallback.setEnabled(true);
        }

        loadStations(folderId);
    }

    private void viewFolderPath(boolean visible) {
        textViewFolderPath.setVisibility(visible ? View.VISIBLE : View.GONE);
        buttonCreateFrom.setVisibility(visible ? View.GONE : View.VISIBLE);
    }

    /**
     * Leaves the folder that is open and shows the tree again.
     */
    private void closeFolder() {
        if (!folderOpen) {
            return;
        }
        clearSelection();
        showTree();
    }

    /**
     * Reads the stations of a folder and shows them.
     */
    private void loadStations(@Nullable final String folderId) {
        showLoading();

        backgroundExecutor.execute(() -> {
            List<StationEntity> entities;
            try {
                entities = folderManager.getStations(folderId);
            } catch (Exception e) {
                AppLog.e(TAG, "Could not read the stations of the folder: " + e);
                entities = new ArrayList<>();
            }

            final List<StationEntity> readEntities = entities;

            mainHandler.post(() -> {
                if (!isAdded() || getView() == null) {
                    return;
                }
                showStations(readEntities);
                hideLoading();
            });
        });
    }

    /**
     * Shows the stations of the open folder.
     */
    private void showStations(@NonNull List<StationEntity> entities) {
        List<DataRadioStation> stations = new ArrayList<>();
        for (StationEntity entity : entities) {
            // the favourite of the app knows more about the station than the
            // copy in the database
            DataRadioStation favourite = favouriteManager.getById(entity.stationUuid);
            stations.add(favourite != null ? favourite : entity.toStation());
        }

        shownStations.clear();
        shownStations.addAll(stations);
        updateSelectionBar();

        // the adapter does not use the first parameter, the screen refreshes
        // the list by itself
        stationAdapter.updateList(null, stations);

        if (stations.isEmpty()) {
            textViewEmpty.setVisibility(View.VISIBLE);
            textViewEmpty.setText(R.string.folders_empty);
        } else {
            textViewEmpty.setVisibility(View.GONE);
        }
    }

    /**
     * A station was tapped: it is played, or it is taken out of the selection.
     */
    private void onStationTapped(@NonNull DataRadioStation station) {
        if (suppressNextClick) {
            // the tap ends a long press, it must not start a playback
            suppressNextClick = false;
            return;
        }

        if (selecting) {
            toggleSelection(station.StationUuid);
            return;
        }

        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        Utils.showPlaySelection(radioDroidApp, station, requireActivity().getSupportFragmentManager());
    }

    /**
     * A station was long pressed: the selection of the stations starts.
     */
    private void onStationLongPress(@NonNull MotionEvent e) {
        View child = recyclerViewStations.findChildViewUnder(e.getX(), e.getY());
        if (child == null) {
            return;
        }

        int position = recyclerViewStations.getChildAdapterPosition(child);
        if (position == RecyclerView.NO_POSITION || position >= shownStations.size()) {
            return;
        }

        DataRadioStation station = stationAdapter.getStation(position);
        if (station != null) {
            suppressNextClick = true;
            toggleSelection(station.StationUuid);
        }
    }

    /**
     * Takes a station into the selection or out of it.
     */
    private void toggleSelection(@NonNull String uuid) {
        selecting = true;
        if (selectedStations.contains(uuid)) {
            selectedStations.remove(uuid);
        } else {
            selectedStations.add(uuid);
        }

        stationAdapter.setSelectedStations(selectedStations);
        updateSelectionBar();
    }

    /**
     * Takes all the stations out of the selection.
     */
    private void clearSelection() {
        selecting = false;
        selectedStations.clear();
        if (stationAdapter != null) {
            stationAdapter.setSelectedStations(selectedStations);
        }
        updateSelectionBar();
    }

    /**
     * Shows how many stations are selected.
     */
    private void updateSelectionBar() {
        if (layoutSelection == null) {
            return;
        }

        int count = selectedStations.size();
        buttonSelectStations.setVisibility(folderOpen && !selecting && !shownStations.isEmpty()
                ? View.VISIBLE : View.GONE);
        buttonMoveToFolder.setEnabled(count > 0);
        if (!selecting) {
            layoutSelection.setVisibility(View.GONE);
            return;
        }

        layoutSelection.setVisibility(View.VISIBLE);
        textViewSelectionCount.setText(getString(R.string.folders_selection_count, count));
    }

    /**
     * Shows the menu of a folder.
     */
    private void showFolderMenu(@NonNull final FolderTreeBuilder.Node node, @NonNull View anchor) {
        if (ID_UNFILED.equals(node.getId())) {
            // the favourites without a folder are not a folder of their own
            return;
        }

        PopupMenu popupMenu = new PopupMenu(requireContext(), anchor);
        popupMenu.getMenu().add(0, MENU_RENAME, 0, R.string.folders_rename);
        popupMenu.getMenu().add(0, MENU_MOVE, 1, R.string.folders_move);
        popupMenu.getMenu().add(0, MENU_DELETE, 2, R.string.folders_delete);

        popupMenu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem menuItem) {
                switch (menuItem.getItemId()) {
                    case MENU_RENAME:
                        showNameDialog(node.getId());
                        return true;
                    case MENU_MOVE:
                        showMoveFolderPicker(node.getId());
                        return true;
                    case MENU_DELETE:
                        confirmDeleteFolder(node.getId());
                        return true;
                    default:
                        return false;
                }
            }
        });

        popupMenu.show();
    }

    /**
     * Asks the user for the name of a new folder or for the new name of a
     * folder.
     *
     * @param folderId the folder that is renamed, or null for a new folder
     */
    private void showNameDialog(@Nullable final String folderId) {
        StationFolder folder = folderId == null ? null : findFolder(folderId);
        if (folderId != null && folder == null) {
            return;
        }
        FolderNameDialog.show(requireContext(), folder == null ? null : folder.name, name -> {
            if (folderId == null) {
                createFolder(name);
            } else {
                renameFolder(folderId, name);
            }
        });
    }

    /**
     * Creates a folder inside the folder that is open.
     */
    private void createFolder(@NonNull final String name) {
        final Context context = requireContext().getApplicationContext();
        final String parentId = folderOpen ? openFolderId : null;

        backgroundExecutor.execute(() -> {
            try {
                folderManager.createFolder(name, parentId);
            } catch (Exception e) {
                AppLog.e(TAG, "Could not create the folder: " + e);
            }

            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                Toast.makeText(context, getString(R.string.folders_created, name), Toast.LENGTH_SHORT).show();
                loadTree();
                if (folderOpen) {
                    loadStations(openFolderId);
                }
            });
        });
    }

    /** The menu of the axes the folders can be built from. */
    private void showCreateFromMenu(@NonNull View anchor) {
        PopupMenu popupMenu = new PopupMenu(requireContext(), anchor);
        popupMenu.getMenu().add(0, MENU_FROM_GENRE, 0, R.string.folders_from_genre);
        popupMenu.getMenu().add(0, MENU_FROM_LOCATION, 1, R.string.folders_from_country);
        popupMenu.getMenu().add(0, MENU_FROM_LANGUAGE, 2, R.string.folders_from_language);
        popupMenu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case MENU_FROM_GENRE:
                    createFoldersFrom(AutoFolders.Axis.GENRE);
                    return true;
                case MENU_FROM_LOCATION:
                    createFoldersFrom(AutoFolders.Axis.LOCATION);
                    return true;
                case MENU_FROM_LANGUAGE:
                    createFoldersFrom(AutoFolders.Axis.LANGUAGE);
                    return true;
                default:
                    return false;
            }
        });
        popupMenu.show();
    }

    private void createFoldersFrom(@NonNull AutoFolders.Axis axis) {
        backgroundExecutor.execute(() -> {
            try {
                List<StationEntity> unfiled = folderManager.getStations(null);
                List<AutoFolders.Favourite> favourites = new ArrayList<>(unfiled.size());
                for (StationEntity station : unfiled) {
                    favourites.add(new AutoFolders.Favourite(station.stationUuid,
                            station.tags, station.country, station.language));
                }
                List<AutoFolders.Proposal> proposals = AutoFolders.plan(favourites, axis);
                mainHandler.post(() -> showOrganizationPreview(proposals));
            } catch (RuntimeException error) {
                AppLog.e(TAG, "Could not preview favorite organization: " + error);
                mainHandler.post(this::showFolderError);
            }
        });
    }

    private void showOrganizationPreview(List<AutoFolders.Proposal> proposals) {
        if (!isAdded() || getView() == null) {
            return;
        }
        List<String> rows = new ArrayList<>();
        if (proposals.isEmpty()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.folders_organize)
                    .setMessage(R.string.folders_auto_nothing)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }
        for (AutoFolders.Proposal proposal : proposals) {
            int count = proposal.uuids.size();
            rows.add(getString(R.string.folders_preview_row, proposal.name,
                    getResources().getQuantityString(R.plurals.folders_station_count, count, count)));
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.folders_preview_title)
                .setItems(rows.toArray(new String[0]), null)
                .setNegativeButton(R.string.folders_cancel, null)
                .setPositiveButton(R.string.folders_organize, (dialog, which) -> applyOrganization(proposals))
                .show();
    }

    private void applyOrganization(List<AutoFolders.Proposal> proposals) {
        backgroundExecutor.execute(() -> {
            try {
                FolderManager.Organization organization = folderManager.organizeFavorites(proposals);
                mainHandler.post(() -> {
                    if (!isAdded() || getView() == null) {
                        return;
                    }
                    reloadFolders();
                    String folderCount = getResources().getQuantityString(R.plurals.folders_folder_count,
                            organization.foldersCreated(), organization.foldersCreated());
                    String stationCount = getResources().getQuantityString(R.plurals.folders_station_count,
                            organization.stationsMoved(), organization.stationsMoved());
                    String message = organization.stationsMoved() == 0 ? getString(R.string.folders_auto_nothing)
                            : getString(R.string.folders_auto_result, folderCount, stationCount);
                    Snackbar snackbar = Snackbar.make(requireView(), message, 10_000);
                    if (organization.stationsMoved() > 0) {
                        snackbar.setAction(R.string.folders_undo, v -> undoOrganization(organization));
                    }
                    snackbar.show();
                });
            } catch (RuntimeException error) {
                AppLog.e(TAG, "Could not apply favorite organization: " + error);
                mainHandler.post(this::showFolderError);
            }
        });
    }

    private void undoOrganization(FolderManager.Organization organization) {
        backgroundExecutor.execute(() -> {
            try {
                folderManager.undoOrganization(organization);
                mainHandler.post(this::reloadFolders);
            } catch (RuntimeException error) {
                AppLog.e(TAG, "Could not undo favorite organization: " + error);
                mainHandler.post(this::showFolderError);
            }
        });
    }

    private void showFolderError() {
        if (isAdded() && getView() != null) {
            Snackbar.make(requireView(), R.string.folders_failed, Snackbar.LENGTH_LONG).show();
        }
    }


    /**
     * Gives a folder a new name.
     */
    private void renameFolder(@NonNull final String id, @NonNull final String name) {
        final Context context = requireContext().getApplicationContext();

        backgroundExecutor.execute(() -> {
            boolean result;
            try {
                result = folderManager.renameFolder(id, name);
            } catch (Exception e) {
                AppLog.e(TAG, "Could not rename the folder: " + e);
                result = false;
            }
            final boolean renamed = result;

            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                Toast.makeText(context, getString(renamed ? R.string.folders_renamed : R.string.folders_failed),
                        Toast.LENGTH_SHORT).show();
                loadTree();
            });
        });
    }

    /**
     * Asks the user whether a folder should really be deleted.
     */
    private void confirmDeleteFolder(@NonNull final String id) {
        final Context context = requireContext();

        backgroundExecutor.execute(() -> {
            int children = 0;
            String name = "";
            try {
                children = folderManager.getChildren(id).size();
                StationFolder folder = folderManager.getFolder(id);
                if (folder != null) {
                    name = folder.name;
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Could not read the folder: " + e);
            }

            final int childCount = children;
            final String folderName = name;

            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                String childrenCount = getResources().getQuantityString(R.plurals.folders_child_folder_count,
                        childCount, childCount);
                new AlertDialog.Builder(context)
                        .setTitle(R.string.folders_delete_title)
                        .setMessage(childCount > 0
                                        ? getString(R.string.folders_delete_message_with_children, folderName, childrenCount)
                                        : getString(R.string.folders_delete_message, folderName))
                        .setPositiveButton(R.string.folders_delete, (dialog, which) -> deleteFolder(id))
                        .setNegativeButton(R.string.folders_cancel, null)
                        .show();
            });
        });
    }

    /**
     * Deletes a folder. Its stations and its child folders move to the parent
     * of the folder.
     */
    private void deleteFolder(@NonNull final String id) {
        final Context context = requireContext().getApplicationContext();

        backgroundExecutor.execute(() -> {
            boolean deleted;
            try {
                deleted = folderManager.deleteFolder(id);
            } catch (Exception e) {
                AppLog.e(TAG, "Could not delete the folder: " + e);
                deleted = false;
            }

            final boolean wasDeleted = deleted;

            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                Toast.makeText(context, getString(wasDeleted ? R.string.folders_deleted : R.string.folders_failed),
                        Toast.LENGTH_SHORT).show();
                if (folderOpen && id.equals(openFolderId)) {
                    closeFolder();
                }
                loadTree();
                if (folderOpen) {
                    loadStations(openFolderId);
                }
            });
        });
    }

    /**
     * Asks the user for the folder the selected stations should move to.
     */
    private void showMoveStationsPicker() {
        if (selectedStations.isEmpty()) {
            return;
        }
        int count = selectedStations.size();
        showFolderPicker(getResources().getQuantityString(R.plurals.folders_move_station_count_title,
                count, count), null);
    }

    /**
     * Asks the user for the folder a folder should move to.
     */
    private void showMoveFolderPicker(@NonNull final String folderId) {
        StationFolder folder = findFolder(folderId);
        String name = folder == null ? "" : folder.name;
        showFolderPicker(getString(R.string.folders_move_folder_title, name), folderId);
    }

    /**
     * Shows the list of the folders the user can choose from.
     *
     * @param title the title of the dialog
     * @param excludedFolderId a folder that must not be offered, or null when
     *                         every folder can be chosen
     */
    private void showFolderPicker(@NonNull final String title, @Nullable final String excludedFolderId) {
        final String topLevelLabel = getString(R.string.folders_top_level);

        backgroundExecutor.execute(() -> {
            final List<String> labels = new ArrayList<>();
            final List<String> ids = new ArrayList<>();

            labels.add(topLevelLabel);
            ids.add(null);

            try {
                for (StationFolder folder : folderManager.getFolders()) {
                    if (excludedFolderId != null) {
                        if (folder.id.equals(excludedFolderId)) {
                            // a folder must not move into itself
                            continue;
                        }
                        if (folderManager.isDescendant(folder.id, excludedFolderId)) {
                            // a folder must not move into one of its own children
                            continue;
                        }
                    }
                    labels.add(pathOf(folder.id));
                    ids.add(folder.id);
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Could not read the folders: " + e);
            }

            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                new AlertDialog.Builder(requireContext())
                        .setTitle(title)
                        .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                            String target = ids.get(which);
                            if (excludedFolderId == null) {
                                moveStationsTo(target);
                            } else {
                                moveFolder(excludedFolderId, target);
                            }
                        })
                        .setNegativeButton(R.string.folders_cancel, null)
                        .show();
            });
        });
    }

    /**
     * Moves the selected stations into a folder.
     */
    private void moveStationsTo(@Nullable final String folderId) {
        final Context context = requireContext().getApplicationContext();
        final List<String> uuids = new ArrayList<>(selectedStations);
        // the list of the favourites is copied, because it can change while
        // the stations are moved
        final List<DataRadioStation> favourites = new ArrayList<>(favouriteManager.getList());

        backgroundExecutor.execute(() -> {
            int moved = 0;
            try {
                // the favourites have to be in the database, so that they can
                // be moved into a folder
                stationRepository.ensureFavoriteRows(favourites);
                moved = folderManager.moveStations(uuids, folderId);
            } catch (Exception e) {
                AppLog.e(TAG, "Could not move the stations: " + e);
            }

            final int movedCount = moved;

            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                String message = movedCount > 0
                        ? getResources().getQuantityString(R.plurals.folders_stations_moved, movedCount, movedCount)
                        : getString(R.string.folders_moved_none);
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();

                clearSelection();
                reloadFolders();
            });
        });
    }

    /**
     * Moves a folder into another folder.
     */
    private void moveFolder(@NonNull final String id, @Nullable final String newParentId) {
        final Context context = requireContext().getApplicationContext();

        backgroundExecutor.execute(() -> {
            boolean moved;
            try {
                moved = folderManager.moveFolder(id, newParentId);
            } catch (Exception e) {
                AppLog.e(TAG, "Could not move the folder: " + e);
                moved = false;
            }

            final boolean wasMoved = moved;

            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                Toast.makeText(context, getString(wasMoved ? R.string.folders_folder_moved : R.string.folders_failed),
                        Toast.LENGTH_SHORT).show();
                loadTree();
            });
        });
    }

    /**
     * The path of a folder, from the top level folder down to the folder.
     */
    @NonNull
    private String pathOf(@NonNull String folderId) {
        StringBuilder builder = new StringBuilder();
        try {
            for (StationFolder folder : folderManager.getPath(folderId)) {
                if (builder.length() > 0) {
                    builder.append(" / ");
                }
                builder.append(folder.name);
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Could not read the path of the folder: " + e);
        }
        return builder.toString();
    }

    /**
     * The folder with the given id, as it was read the last time.
     */
    @Nullable
    private StationFolder findFolder(@NonNull String id) {
        for (StationFolder folder : loadedFolders) {
            if (folder.id.equals(id)) {
                return folder;
            }
        }
        return null;
    }

    private void showLoading() {
        if (progressLoading != null) {
            progressLoading.setVisibility(View.VISIBLE);
        }
    }

    private void hideLoading() {
        if (progressLoading != null) {
            progressLoading.setVisibility(View.GONE);
        }
    }

    /**
     * The stations of the open folder.
     *
     * <p>The rows of the selected stations are marked, so that the user sees
     * what is going to be moved.</p>
     */
    private static class FolderStationAdapter extends ItemAdapterStation {

        private final Set<String> selectedStations = new HashSet<>();

        FolderStationAdapter(@NonNull FragmentActivity activity) {
            super(activity, R.layout.list_item_station, StationsFilter.FilterType.LOCAL);
        }

        void setSelectedStations(@NonNull Collection<String> uuids) {
            selectedStations.clear();
            selectedStations.addAll(uuids);
            notifyDataSetChanged();
        }

        @Nullable
        DataRadioStation getStation(int position) {
            if (position < 0 || position >= filteredStationsList.size()) {
                return null;
            }
            return filteredStationsList.get(position);
        }

        @Override
        public void onBindViewHolder(@NonNull StationViewHolder holder, int position) {
            super.onBindViewHolder(holder, position);

            DataRadioStation station = getStation(position);
            boolean selected = station != null && selectedStations.contains(station.StationUuid);
            holder.itemView.setAlpha(selected ? 0.5f : 1.0f);
        }
    }
}
