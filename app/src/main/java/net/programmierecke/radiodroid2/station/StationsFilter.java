package net.programmierecke.radiodroid2.station;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.ImportedSearchField;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.discovery.catalog.CatalogDeduplicator;
import net.programmierecke.radiodroid2.discovery.catalog.CatalogSearchQuery;
import net.programmierecke.radiodroid2.discovery.catalog.CatalogStation;
import net.programmierecke.radiodroid2.discovery.catalog.StationCatalogManager;
import net.programmierecke.radiodroid2.utils.CustomFilter;

import org.jetbrains.annotations.NotNull;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import me.xdrop.fuzzywuzzy.FuzzySearch;
import okhttp3.OkHttpClient;

public class StationsFilter extends CustomFilter {
    public enum FilterType {
        /**
         * Will perform search only in initially set list
         */
        LOCAL,
        /**
         * Doesn't care about what is already in the list will search in ALL stations
         */
        GLOBAL,
    }

    public enum SearchStatus {
        SUCCESS,
        ERROR
    }

    public enum SearchStyle {
        ByName,
        ByLanguageExact,
        ByCountryCodeExact,
        ByTagExact,
    }

    public interface DataProvider {
        List<DataRadioStation> getOriginalStationList();

        void notifyFilteredStationsChanged(SearchStatus status, List<DataRadioStation> filteredStations);
    }

    private final String TAG = "StationsFilter";
    private final int FUZZY_SEARCH_THRESHOLD = 55;

    /** The number of imported stations that a search brings to the top. */
    private static final int IMPORTED_SEARCH_LIMIT = 100;

    private final FilterType filterType;
    private final Context context;
    private final DataProvider dataProvider;

    private String lastRemoteQuery = "";
    private List<DataRadioStation> filteredStationsList;
    private SearchStatus lastRemoteSearchStatus = SearchStatus.SUCCESS;

    private SearchStyle searchStyle = SearchStyle.ByName;

    private class WeightedStation {
        DataRadioStation station;
        int weight;

        WeightedStation(DataRadioStation station, int weight) {
            this.station = station;
            this.weight = weight;
        }
    }

    public StationsFilter(@NonNull Context context, FilterType filterType, @NonNull DataProvider dataProvider) {
        this.context = context;
        this.filterType = filterType;
        this.dataProvider = dataProvider;
    }

    public void setSearchStyle(SearchStyle searchStyle){
        AppLog.d("FILTER","Changed search style:" + searchStyle);
        this.searchStyle = searchStyle;
    }

    private @NonNull
    List<DataRadioStation> searchGlobal(final @NotNull String query) {
        AppLog.d("FILTER", "searchGlobal 1:" + query);
        RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();
        // TODO: use http client with custom timeouts
        OkHttpClient httpClient = radioDroidApp.getHttpClient();

        SharedPreferences sharedPref = AppPreferences.of(this.context);
        final boolean show_broken = sharedPref.getBoolean("show_broken", false);

        HashMap<String, String> p = new HashMap<String, String>();
        p.put("order", "clickcount");
        p.put("reverse", "true");
        p.put("hidebroken", ""+(!show_broken));

        String queryEncoded = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            queryEncoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        } else {
            try {
                queryEncoded = URLEncoder.encode(query, "UTF-8");
            } catch (UnsupportedEncodingException e) {
                AppLog.e(TAG, "Error encoding query: " + e.getMessage());
                lastRemoteSearchStatus = SearchStatus.ERROR;
                return new ArrayList<>();
            }
        }
        queryEncoded = queryEncoded.replace("+", "%20");

        String searchUrl = null;
        ImportedSearchField importedField;
        switch (searchStyle){
            case ByName:
                searchUrl = "json/stations/byname/" + queryEncoded;
                importedField = ImportedSearchField.NAME;
                break;
            case ByCountryCodeExact:
                searchUrl = "json/stations/bycountrycodeexact/" + queryEncoded;
                importedField = ImportedSearchField.COUNTRY_CODE;
                break;
            case ByLanguageExact:
                searchUrl = "json/stations/bylanguageexact/" + queryEncoded;
                importedField = ImportedSearchField.LANGUAGE;
                break;
            case ByTagExact:
                searchUrl = "json/stations/bytagexact/" + queryEncoded;
                importedField = ImportedSearchField.TAGS;
                break;
            default:
                AppLog.d("FILTER", "unknown search style: "+searchStyle);
                lastRemoteSearchStatus = SearchStatus.ERROR;
                return new ArrayList<>();
        }

        AppLog.d("FILTER", "searchGlobal 2:" + query);

        String resultString = Utils.downloadFeedRelative(httpClient, radioDroidApp, searchUrl, false, p);
        List<DataRadioStation> remote;
        if (resultString != null) {
            AppLog.d("FILTER", "searchGlobal 3a:" + query);
            remote = DataRadioStation.DecodeJson(resultString);
            lastRemoteSearchStatus = SearchStatus.SUCCESS;
        }else{
            AppLog.d("FILTER", "searchGlobal 3b:" + query);
            lastRemoteSearchStatus = SearchStatus.ERROR;
            remote = new ArrayList<>();
        }
        List<DataRadioStation> merged = mergeImported(query, importedField, remote);
        return mergeAdditionalCatalogs(httpClient, query, searchStyle, merged);
    }

    /**
     * Expands global search across all supported additional radio network
     * catalogs (YouRadio / Exclusive Radio, YouRadio Music Vault, RADIO BOB!,
     * Miled Music, SomaFM, Radio Paradise, NTS Radio, laut.fm), deduplicating
     * intelligently against Radio Browser and local stations.
     */
    @NonNull
    private List<DataRadioStation> mergeAdditionalCatalogs(@NonNull OkHttpClient httpClient,
                                                           @NonNull String query,
                                                           @NonNull SearchStyle style,
                                                           @NonNull List<DataRadioStation> primary) {
        try {
            CatalogSearchQuery catalogQuery;
            switch (style) {
                case ByTagExact:
                    catalogQuery = CatalogSearchQuery.byGenre(query, 2000);
                    break;
                case ByCountryCodeExact:
                    catalogQuery = CatalogSearchQuery.byCountry(query, 2000);
                    break;
                case ByName:
                default:
                    catalogQuery = CatalogSearchQuery.freeText(query, 2000);
                    break;
            }
            StationCatalogManager manager = StationCatalogManager.getShared(context.getCacheDir());
            List<CatalogStation> matches = manager.search(httpClient, catalogQuery, true);
            if (matches.isEmpty()) {
                return primary;
            }
            CatalogDeduplicator.DedupeResult<DataRadioStation> result =
                    CatalogDeduplicator.mergeWithExisting(primary, matches);
            if (lastRemoteSearchStatus == SearchStatus.ERROR && !result.items.isEmpty()) {
                // Additional catalogs succeeded even if Radio Browser was temporarily unavailable.
                lastRemoteSearchStatus = SearchStatus.SUCCESS;
            }
            AppLog.d(TAG, "searchGlobal catalogs: added=" + matches.size()
                    + " deduped=" + result.duplicatesRemoved + " total=" + result.items.size());
            return result.items;
        } catch (Exception e) {
            AppLog.w(TAG, "Additional catalog search failed gracefully: " + e.getMessage());
            return primary;
        }
    }

    /**
     * Puts the stations that the user imported into the result of the radio
     * browser.
     *
     * <p>The radio browser does not know the stations of a playlist, so a
     * search that only asks it would never find them. They live in the local
     * database and are searched for there.</p>
     *
     * @param query  the term that the user typed.
     * @param field  the field of the station that the term is looked for in.
     * @param remote the stations that the radio browser knows.
     * @return the merged list of stations.
     */
    @NonNull
    private List<DataRadioStation> mergeImported(@NonNull String query,
                                                 @NonNull ImportedSearchField field,
                                                 @NonNull List<DataRadioStation> remote) {
        List<DataRadioStation> imported = new ArrayList<>();
        try {
            imported = new StationRepository(context)
                    .searchImported(query, field, IMPORTED_SEARCH_LIMIT);
        } catch (Exception e) {
            // The local database must never break the search of the radio
            // browser.
            AppLog.w(TAG, "The imported stations could not be searched: " + e.getMessage());
        }
        if (imported.isEmpty()) {
            return remote;
        }
        AppLog.d(TAG, "searchGlobal: " + remote.size() + " stations of the radio browser, "
                + imported.size() + " imported stations");
        return ImportedStationMerge.merge(remote, imported);
    }

    public void clearList(){
        AppLog.d("FILTER", "forced refetch");
        lastRemoteQuery = "";
    }

    @Override
    protected FilterResults performFiltering(CharSequence constraint) {
        final String query = constraint.toString().toLowerCase();
        AppLog.d("FILTER", "performFiltering() " + query);

        if (searchStyle == SearchStyle.ByName && (query.isEmpty() || (query.length() < 2 && filterType == FilterType.GLOBAL))) {
            AppLog.d("FILTER", "performFiltering() 2 " + query);
            filteredStationsList = dataProvider.getOriginalStationList();
            lastRemoteQuery = "";
        } else {
            AppLog.d("FILTER", "performFiltering() 3 " + query);
            List<DataRadioStation> stationsToFilter;

            boolean needsFiltering = false;

            if (filterType == FilterType.LOCAL && !lastRemoteQuery.isEmpty()
                    && query.startsWith(lastRemoteQuery) && lastRemoteSearchStatus != SearchStatus.ERROR) {
                AppLog.d("FILTER", "performFiltering() 3a " + query + " lastRemoteQuery=" + lastRemoteQuery);
                // We can filter already existing list without making costly http call.
                stationsToFilter = filteredStationsList;
                needsFiltering = true;
            } else {
                AppLog.d("FILTER", "performFiltering() 3b " + query);
                switch (filterType) {

                    case LOCAL:
                        stationsToFilter = dataProvider.getOriginalStationList();
                        needsFiltering = true;
                        break;
                    case GLOBAL:
                        stationsToFilter = searchGlobal(query);
                        needsFiltering = false;
                        lastRemoteQuery = query;
                        break;
                    default:
                        throw new RuntimeException("performFiltering: Unknown filterType!");
                }
            }

            if (needsFiltering) {
                AppLog.d("FILTER", "performFiltering() 4a " + query);
                ArrayList<WeightedStation> filteredStations = new ArrayList<>();

                for (DataRadioStation station : stationsToFilter) {
                    int weight = FuzzySearch.partialRatio(query, station.Name.toLowerCase());
                    if (weight > FUZZY_SEARCH_THRESHOLD) {
                        // We will sort stations with similar weight by other metric
                        int compressedWeight = weight / 4;
                        filteredStations.add(new WeightedStation(station, compressedWeight));
                    }
                }

                Collections.sort(filteredStations, (x, y) -> {
                    if (x.weight == y.weight) {
                        return -Integer.compare(x.station.ClickCount, y.station.ClickCount);
                    }
                    return -Integer.compare(x.weight, y.weight);
                });

                filteredStationsList = new ArrayList<>();
                for (WeightedStation weightedStation : filteredStations) {
                    filteredStationsList.add(weightedStation.station);
                }
            } else {
                AppLog.d("FILTER", "performFiltering() 4b " + query);
                filteredStationsList = stationsToFilter;
            }
        }

        FilterResults filterResults = new FilterResults();
        filterResults.values = filteredStationsList;
        return filterResults;
    }

    @Override
    protected void publishResults(CharSequence constraint, FilterResults results) {
        dataProvider.notifyFilteredStationsChanged(lastRemoteSearchStatus, (List<DataRadioStation>) results.values);
    }
}
