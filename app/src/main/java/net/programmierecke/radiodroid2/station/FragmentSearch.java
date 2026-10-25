package net.programmierecke.radiodroid2.station;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.StationFilter;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.database.station.StationSort;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The search of the local station database.
 *
 * <p>The user types a search term into the field at the top and can narrow
 * the result down with the filters of the dialog. The order of the results can
 * be changed with the drop down next to the filter button.</p>
 *
 * <p>The queries run on the executor of the station repository, so that the
 * list stays smooth while the database is searched. The result is handed back
 * to the main thread, and it is only shown when the fragment is still
 * attached to its view.</p>
 */
public class FragmentSearch extends Fragment {

    private static final String TAG = "FragmentSearch";

    /** The time the search waits for the next keystroke. */
    private static final long SEARCH_DELAY_MS = 300L;

    /** The number of stations that are loaded at once. */
    private static final int RESULT_LIMIT = 500;

    private static final String STATE_SEARCH_TERM = "search_term";
    private static final String STATE_GENRE = "search_genre";
    private static final String STATE_COUNTRY = "search_country";
    private static final String STATE_LANGUAGE = "search_language";
    private static final String STATE_CODEC = "search_codec";
    private static final String STATE_MIN_BITRATE = "search_min_bitrate";
    private static final String STATE_MAX_BITRATE = "search_max_bitrate";
    private static final String STATE_FAVOURITES_ONLY = "search_favourites_only";
    private static final String STATE_SORT = "search_sort";

    private TextInputEditText editTextSearch;
    private Spinner spinnerSort;
    private MaterialButton buttonFilters;
    private RecyclerView recyclerViewStations;
    private ProgressBar progressLoading;
    private TextView textViewEmpty;

    private ItemAdapterStation adapter;
    private StationRepository repository;
    private FavouriteManager favouriteManager;

    /** The filters and the order of the results. */
    private SearchFilterController controller;

    /** The handler of the main thread, for the results and for the delay. */
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Nullable
    private ChoiceList genreChoices;
    @Nullable
    private ChoiceList countryChoices;
    @Nullable
    private ChoiceList languageChoices;
    @Nullable
    private ChoiceList codecChoices;

    private boolean viewCreated = false;

    /** The search that waits for the next keystroke. */
    private final Runnable searchRunnable = new Runnable() {
        @Override
        public void run() {
            runSearch();
        }
    };

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        controller = new SearchFilterController();
        if (savedInstanceState != null) {
            restoreState(savedInstanceState);
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_search, container, false);

        editTextSearch = view.findViewById(R.id.editTextSearch);
        spinnerSort = view.findViewById(R.id.spinnerSort);
        buttonFilters = view.findViewById(R.id.buttonFilters);
        recyclerViewStations = view.findViewById(R.id.recyclerViewStations);
        progressLoading = view.findViewById(R.id.progressLoading);
        textViewEmpty = view.findViewById(R.id.textViewEmpty);

        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        favouriteManager = radioDroidApp.getFavouriteManager();
        repository = new StationRepository(requireContext());

        setupStationList();
        setupSortSpinner();

        // The search term is put back before the field is watched, so that the
        // search is not started twice.
        String term = savedInstanceState == null ? null : savedInstanceState.getString(STATE_SEARCH_TERM);
        if (term != null) {
            editTextSearch.setText(term);
        }

        setupSearchField();

        buttonFilters.setOnClickListener(v -> showFilterDialog());

        viewCreated = true;
        updateFilterButton();

        runSearch();

        return view;
    }

    /**
     * Fills the list with the stations that are found.
     */
    private void setupStationList() {
        adapter = new ItemAdapterStation(requireActivity(), R.layout.list_item_station,
                StationsFilter.FilterType.LOCAL);
        adapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                playStation(station);
            }

            @Override
            public void onStationSwiped(DataRadioStation station) {
            }

            @Override
            public void onStationMoved(int from, int to) {
            }

            @Override
            public void onStationMoveFinished() {
            }
        });

        LinearLayoutManager llm = new LinearLayoutManager(getContext());
        llm.setOrientation(RecyclerView.VERTICAL);

        recyclerViewStations.setLayoutManager(llm);
        recyclerViewStations.setAdapter(adapter);
        recyclerViewStations.addItemDecoration(
                new DividerItemDecoration(recyclerViewStations.getContext(), llm.getOrientation()));
    }

    /**
     * Fills the drop down with the orders the results can be shown in.
     */
    private void setupSortSpinner() {
        List<String> labels = new ArrayList<>();
        for (StationSort sort : StationSort.values()) {
            labels.add(getString(sortLabel(sort)));
        }

        ArrayAdapter<String> sortAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, labels);
        sortAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        spinnerSort.setAdapter(sortAdapter);
        spinnerSort.setSelection(controller.getSort().ordinal());
        spinnerSort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                StationSort sort = StationSort.values()[position];
                if (sort == controller.getSort()) {
                    return;
                }
                controller.setSort(sort);
                runSearch();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /**
     * Watches the search field, so that the list follows what is typed.
     */
    private void setupSearchField() {
        editTextSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                scheduleSearch();
            }
        });
    }

    /**
     * Starts a station the same way the other station lists of the app do.
     */
    private void playStation(DataRadioStation theStation) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        Utils.showPlaySelection(radioDroidApp, theStation, getActivity().getSupportFragmentManager());
    }

    /**
     * Waits a moment, so that the database is not searched on every keystroke.
     */
    private void scheduleSearch() {
        mainHandler.removeCallbacks(searchRunnable);
        mainHandler.postDelayed(searchRunnable, SEARCH_DELAY_MS);
    }

    /**
     * Searches the local database and shows the stations that are found.
     *
     * <p>An empty search term lists the whole database, narrowed down by the
     * filters of the user. A search term searches the full text index of the
     * database; the filters are then applied to the stations that are found,
     * because the index cannot ask for them.</p>
     */
    private void runSearch() {
        if (!viewCreated || repository == null || editTextSearch == null) {
            return;
        }

        final String term = editTextSearch.getText().toString().trim();
        final StationFilter filter = controller.buildFilter();
        final StationSort sort = controller.getSort();

        if (BuildConfig.DEBUG) {
            AppLog.d(TAG, "searching for \"" + term + "\" with "
                    + controller.getActiveFilterCount() + " filters and the order " + sort);
        }

        showLoading();

        repository.getExecutor().execute(() -> {
            List<DataRadioStation> stations;
            try {
                if (term.isEmpty()) {
                    stations = repository.list(filter, sort, RESULT_LIMIT);
                } else {
                    stations = repository.search(term, sort, RESULT_LIMIT);
                    if (!filter.isEmpty()) {
                        stations = filterStations(stations, filter);
                    }
                }
            } catch (Exception e) {
                AppLog.e(TAG, "the stations could not be searched: " + e);
                stations = Collections.emptyList();
            }

            final List<DataRadioStation> result = stations;
            mainHandler.post(() -> showStations(result));
        });
    }

    /**
     * Keeps the stations that match the filter of the user.
     *
     * <p>The rules are the same as the ones of the database, so that the
     * result does not change when the filters are set.</p>
     */
    @NonNull
    private List<DataRadioStation> filterStations(@NonNull List<DataRadioStation> stations,
                                                  @NonNull StationFilter filter) {
        List<DataRadioStation> filtered = new ArrayList<>();
        for (DataRadioStation station : stations) {
            if (matchesFilter(station, filter)) {
                filtered.add(station);
            }
        }
        return filtered;
    }

    /**
     * @return true when the station matches every filter that is set
     */
    private boolean matchesFilter(@NonNull DataRadioStation station, @NonNull StationFilter filter) {
        if (filter.getGenre() != null) {
            String tags = station.TagsAll == null ? "" : station.TagsAll;
            if (!("," + tags + ",").contains("," + filter.getGenre() + ",")) {
                return false;
            }
        }
        if (filter.getCountry() != null && !filter.getCountry().equals(station.Country)) {
            return false;
        }
        if (filter.getLanguage() != null && !filter.getLanguage().equals(station.Language)) {
            return false;
        }
        if (filter.getCodec() != null && !filter.getCodec().equals(station.Codec)) {
            return false;
        }
        if (filter.getMinBitrate() > 0 && station.Bitrate < filter.getMinBitrate()) {
            return false;
        }
        if (filter.getMaxBitrate() > 0 && station.Bitrate > filter.getMaxBitrate()) {
            return false;
        }
        if (filter.isFavouritesOnly() && favouriteManager != null
                && !favouriteManager.has(station.StationUuid)) {
            return false;
        }
        return true;
    }

    /**
     * Shows the stations that are found.
     */
    private void showStations(@NonNull List<DataRadioStation> stations) {
        if (!viewCreated || !isAdded() || recyclerViewStations == null) {
            return;
        }

        progressLoading.setVisibility(View.GONE);

        if (adapter != null) {
            adapter.updateList(null, stations);
        }

        if (stations.isEmpty()) {
            textViewEmpty.setVisibility(View.VISIBLE);
            recyclerViewStations.setVisibility(View.GONE);
        } else {
            textViewEmpty.setVisibility(View.GONE);
            recyclerViewStations.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Shows that the database is searched.
     */
    private void showLoading() {
        if (progressLoading != null) {
            progressLoading.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Opens the dialog with the filters of the user.
     */
    private void showFilterDialog() {
        View view = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_search_filters, null);

        final Spinner spinnerGenre = view.findViewById(R.id.spinnerGenre);
        final Spinner spinnerCountry = view.findViewById(R.id.spinnerCountry);
        final Spinner spinnerLanguage = view.findViewById(R.id.spinnerLanguage);
        final Spinner spinnerCodec = view.findViewById(R.id.spinnerCodec);
        final TextInputEditText editMinBitrate = view.findViewById(R.id.editMinBitrate);
        final TextInputEditText editMaxBitrate = view.findViewById(R.id.editMaxBitrate);
        final SwitchCompat switchFavourites = view.findViewById(R.id.switchFavouritesOnly);
        final MaterialButton buttonClear = view.findViewById(R.id.buttonClearFilters);

        fillChoiceSpinner(spinnerGenre, genreChoices, controller.getGenre());
        fillChoiceSpinner(spinnerCountry, countryChoices, controller.getCountry());
        fillChoiceSpinner(spinnerLanguage, languageChoices, controller.getLanguage());
        fillChoiceSpinner(spinnerCodec, codecChoices, controller.getCodec());

        editMinBitrate.setText(controller.getMinBitrate() > 0
                ? String.valueOf(controller.getMinBitrate()) : "");
        editMaxBitrate.setText(controller.getMaxBitrate() > 0
                ? String.valueOf(controller.getMaxBitrate()) : "");
        switchFavourites.setChecked(controller.isFavouritesOnly());

        final AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.search_filters_title)
                .setView(view)
                .setPositiveButton(R.string.search_filters_apply, (d, which) -> {
                    controller.setGenre(getSelected(spinnerGenre, genreChoices,
                            controller.getGenre()));
                    controller.setCountry(getSelected(spinnerCountry, countryChoices,
                            controller.getCountry()));
                    controller.setLanguage(getSelected(spinnerLanguage, languageChoices,
                            controller.getLanguage()));
                    controller.setCodec(getSelected(spinnerCodec, codecChoices,
                            controller.getCodec()));
                    controller.setBitrateRange(editMinBitrate.getText().toString(),
                            editMaxBitrate.getText().toString());
                    controller.setFavouritesOnly(switchFavourites.isChecked());

                    updateFilterButton();
                    runSearch();
                })
                .setNegativeButton(R.string.search_filters_cancel, null)
                .create();

        buttonClear.setOnClickListener(v -> {
            controller.clearFilters();
            dialog.dismiss();
            updateFilterButton();
            runSearch();
        });

        dialog.show();

        if (genreChoices == null) {
            loadFilterChoices(() -> {
                if (!dialog.isShowing()) {
                    return;
                }
                fillChoiceSpinner(spinnerGenre, genreChoices, controller.getGenre());
                fillChoiceSpinner(spinnerCountry, countryChoices, controller.getCountry());
                fillChoiceSpinner(spinnerLanguage, languageChoices, controller.getLanguage());
                fillChoiceSpinner(spinnerCodec, codecChoices, controller.getCodec());
            });
        }
    }

    /**
     * Fills a drop down with the choices of the database.
     *
     * @param current the value that is set at the moment, it is added to the
     *                list when the database does not know it any more
     */
    private void fillChoiceSpinner(Spinner spinner, @Nullable ChoiceList choices,
                                   @Nullable String current) {
        ChoiceList list = choices;
        if (list == null) {
            list = new ChoiceList(getString(R.string.search_filter_any));
        }
        if (current != null && !list.contains(current)) {
            list.add(current, current);
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, list.labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        spinner.setAdapter(adapter);
        spinner.setSelection(list.indexOf(current));
    }

    /**
     * @return the value that is chosen in the drop down, null for "any"
     */
    @Nullable
    private String getSelected(Spinner spinner, @Nullable ChoiceList choices,
                               @Nullable String current) {
        if (choices == null) {
            // The choices of the database are not loaded yet, so the value that
            // is set at the moment is kept.
            return current;
        }
        int position = spinner.getSelectedItemPosition();
        if (position < 0 || position >= choices.values.size()) {
            return null;
        }
        return choices.values.get(position);
    }

    /**
     * Asks the database for the genres, countries, languages and codecs that
     * it knows. The query runs on the executor of the repository.
     */
    private void loadFilterChoices(@Nullable Runnable onLoaded) {
        if (repository == null) {
            return;
        }

        final String anyLabel = getString(R.string.search_filter_any);

        repository.getExecutor().execute(() -> {
            ChoiceList genres = buildGenreChoices(anyLabel, repository.getGenres());
            ChoiceList countries = buildChoices(anyLabel, repository.getCountries());
            ChoiceList languages = buildChoices(anyLabel, repository.getLanguages());
            ChoiceList codecs = buildChoices(anyLabel, repository.getCodecs());

            mainHandler.post(() -> {
                if (!viewCreated) {
                    return;
                }
                genreChoices = genres;
                countryChoices = countries;
                languageChoices = languages;
                codecChoices = codecs;
                if (onLoaded != null) {
                    onLoaded.run();
                }
            });
        });
    }

    /**
     * Puts the genres of the database into a list.
     *
     * <p>The database keeps the genres of a station as one comma separated
     * list, so the list is split here. Every single genre becomes a choice of
     * the drop down, which is what the filter of the database expects.</p>
     */
    @NonNull
    private static ChoiceList buildGenreChoices(@NonNull String anyLabel,
                                                @NonNull List<String> tagLists) {
        Set<String> genres = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String tagList : tagLists) {
            if (tagList == null) {
                continue;
            }
            for (String tag : tagList.split(",")) {
                String trimmed = tag.trim();
                if (!trimmed.isEmpty()) {
                    genres.add(trimmed);
                }
            }
        }

        ChoiceList choices = new ChoiceList(anyLabel);
        for (String genre : genres) {
            choices.add(genre, genre);
        }
        return choices;
    }

    /**
     * Puts the choices of the database into a list, with "any" in front of it.
     */
    @NonNull
    private static ChoiceList buildChoices(@NonNull String anyLabel, @NonNull List<String> values) {
        ChoiceList choices = new ChoiceList(anyLabel);
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                choices.add(value.trim(), value.trim());
            }
        }
        return choices;
    }

    /**
     * Shows how many filters are set on the button that opens them.
     */
    private void updateFilterButton() {
        if (buttonFilters == null) {
            return;
        }
        int count = controller.getActiveFilterCount();
        if (count > 0) {
            buttonFilters.setText(getString(R.string.search_filters_button_active, count));
        } else {
            buttonFilters.setText(R.string.search_filters_button);
        }
    }

    /**
     * Keeps the search term, the filters and the order over a rotation.
     */
    private void restoreState(@NonNull Bundle savedInstanceState) {
        controller.setGenre(savedInstanceState.getString(STATE_GENRE));
        controller.setCountry(savedInstanceState.getString(STATE_COUNTRY));
        controller.setLanguage(savedInstanceState.getString(STATE_LANGUAGE));
        controller.setCodec(savedInstanceState.getString(STATE_CODEC));
        controller.setMinBitrate(savedInstanceState.getInt(STATE_MIN_BITRATE));
        controller.setMaxBitrate(savedInstanceState.getInt(STATE_MAX_BITRATE));
        controller.setFavouritesOnly(savedInstanceState.getBoolean(STATE_FAVOURITES_ONLY));
        controller.setSort(StationSort.fromKey(savedInstanceState.getString(STATE_SORT)));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        if (editTextSearch != null) {
            outState.putString(STATE_SEARCH_TERM, editTextSearch.getText().toString());
        }
        outState.putString(STATE_GENRE, controller.getGenre());
        outState.putString(STATE_COUNTRY, controller.getCountry());
        outState.putString(STATE_LANGUAGE, controller.getLanguage());
        outState.putString(STATE_CODEC, controller.getCodec());
        outState.putInt(STATE_MIN_BITRATE, controller.getMinBitrate());
        outState.putInt(STATE_MAX_BITRATE, controller.getMaxBitrate());
        outState.putBoolean(STATE_FAVOURITES_ONLY, controller.isFavouritesOnly());
        outState.putString(STATE_SORT, controller.getSort().getKey());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        viewCreated = false;
        mainHandler.removeCallbacks(searchRunnable);

        if (recyclerViewStations != null) {
            recyclerViewStations.setAdapter(null);
        }
        recyclerViewStations = null;
        adapter = null;
        editTextSearch = null;
        spinnerSort = null;
        buttonFilters = null;
        progressLoading = null;
        textViewEmpty = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        mainHandler.removeCallbacks(searchRunnable);
    }

    /**
     * Get the RecyclerView for TV remote navigation
     *
     * @return the RecyclerView containing the stations list
     */
    public RecyclerView getRecyclerView() {
        return recyclerViewStations;
    }

    /**
     * The name of the order of the results.
     */
    private static int sortLabel(@NonNull StationSort sort) {
        switch (sort) {
            case RECENT:
                return R.string.search_sort_recent;
            case POPULARITY:
                return R.string.search_sort_popularity;
            case BITRATE:
                return R.string.search_sort_bitrate;
            case FAVORITES:
                return R.string.search_sort_favorites;
            case NAME:
            default:
                return R.string.search_sort_name;
        }
    }

    /**
     * The values a drop down of the filter dialog can show.
     *
     * <p>The first value is always "any", which stands for no filter at all.
     * It is null, so that it can be given to the filter of the repository.</p>
     */
    private static final class ChoiceList {

        private final List<String> values = new ArrayList<>();
        private final List<String> labels = new ArrayList<>();

        ChoiceList(@NonNull String anyLabel) {
            values.add(null);
            labels.add(anyLabel);
        }

        void add(@NonNull String value, @NonNull String label) {
            values.add(value);
            labels.add(label);
        }

        boolean contains(@NonNull String value) {
            return values.contains(value);
        }

        int indexOf(@Nullable String value) {
            if (value == null) {
                return 0;
            }
            int index = values.indexOf(value);
            return index < 0 ? 0 : index;
        }
    }
}
