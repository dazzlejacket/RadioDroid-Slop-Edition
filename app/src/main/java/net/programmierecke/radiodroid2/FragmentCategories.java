package net.programmierecke.radiodroid2;

import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.widget.SearchView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import net.programmierecke.radiodroid2.adapters.ItemAdapterCategory;
import net.programmierecke.radiodroid2.data.CategoryFilter;
import net.programmierecke.radiodroid2.data.DataCategory;
import net.programmierecke.radiodroid2.station.StationsFilter;

import java.util.ArrayList;
import java.util.Collections;

public class FragmentCategories extends FragmentBase {
    private static final String TAG = "FragmentCategories";

    private RecyclerView rvCategories;
    private SearchView searchCategories;
    private StationsFilter.SearchStyle searchStyle = StationsFilter.SearchStyle.ByName;
    private SwipeRefreshLayout swipeRefreshLayout;
    private boolean singleUseFilter = false;
    private SharedPreferences sharedPref;
    private final ArrayList<DataCategory> allCategories = new ArrayList<>();
    private String currentFilterQuery = "";

    public FragmentCategories() {
    }

    public void SetBaseSearchLink(StationsFilter.SearchStyle searchStyle) {
        this.searchStyle = searchStyle;
        updateSearchHint();
    }

    void ClickOnItem(DataCategory theData) {
        ActivityMain m = (ActivityMain) getActivity();
        m.Search(this.searchStyle, theData.Name);
    }

    @Override
    protected void RefreshListGui() {
        if (rvCategories == null) {
            return;
        }

        if (BuildConfig.DEBUG) AppLog.d(TAG, "refreshing the categories list.");

        Context ctx = getContext();
        if (sharedPref == null) {
            sharedPref = AppPreferences.of(ctx);
        }

        boolean show_single_use_tags = sharedPref.getBoolean("single_use_tags", false);

        allCategories.clear();
        DataCategory[] data = DataCategory.DecodeJson(getUrlResult());

        if (BuildConfig.DEBUG) AppLog.d(TAG, "categories count:" + data.length);
        CountryCodeDictionary countryDict = CountryCodeDictionary.getInstance();
        CountryFlagsLoader flagsDict = CountryFlagsLoader.getInstance();

        for (DataCategory aData : data) {
            if (!singleUseFilter || show_single_use_tags || (aData.UsedCount > 1)) {
                if (searchStyle == StationsFilter.SearchStyle.ByCountryCodeExact) {
                    aData.Label = countryDict.getCountryByCode(aData.Name);
                    aData.Icon = flagsDict.getFlag(requireContext(), aData.Name);
                }
                allCategories.add(aData);
            }
        }

        if (searchStyle == StationsFilter.SearchStyle.ByCountryCodeExact) {
            Collections.sort(allCategories);
        }
        applyCategoryFilter();
    }

    private void applyCategoryFilter() {
        if (rvCategories == null) {
            return;
        }
        ItemAdapterCategory adapter = (ItemAdapterCategory) rvCategories.getAdapter();
        if (adapter != null) {
            adapter.updateList(CategoryFilter.filter(allCategories, currentFilterQuery));
        }
    }

    private void updateSearchHint() {
        if (searchCategories == null || getContext() == null) {
            return;
        }
        int hintRes;
        switch (searchStyle) {
            case ByTagExact:
                hintRes = R.string.categories_filter_tags_hint;
                break;
            case ByCountryCodeExact:
                hintRes = R.string.categories_filter_countries_hint;
                break;
            case ByLanguageExact:
                hintRes = R.string.categories_filter_languages_hint;
                break;
            default:
                hintRes = R.string.search_hint;
                break;
        }
        searchCategories.setQueryHint(getString(hintRes));
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        ItemAdapterCategory adapterCategory = new ItemAdapterCategory(R.layout.list_item_category);
        adapterCategory.setCategoryClickListener(new ItemAdapterCategory.CategoryClickListener() {
            @Override
            public void onCategoryClick(DataCategory category) {
                ClickOnItem(category);
            }
        });

        View view = inflater.inflate(R.layout.fragment_categories, container, false);

        searchCategories = view.findViewById(R.id.searchCategories);
        if (searchCategories != null) {
            searchCategories.setIconified(false);
            searchCategories.clearFocus();
            updateSearchHint();
            searchCategories.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    currentFilterQuery = query == null ? "" : query;
                    applyCategoryFilter();
                    searchCategories.clearFocus();
                    return true;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    currentFilterQuery = newText == null ? "" : newText;
                    applyCategoryFilter();
                    return true;
                }
            });
        }

        LinearLayoutManager llm = new LinearLayoutManager(getContext());
        llm.setOrientation(LinearLayoutManager.VERTICAL);

        rvCategories = view.findViewById(R.id.recyclerViewStations);
        rvCategories.setAdapter(adapterCategory);
        rvCategories.setLayoutManager(llm);

        swipeRefreshLayout = view.findViewById(R.id.swiperefresh);
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setOnRefreshListener(
                    new SwipeRefreshLayout.OnRefreshListener() {
                        @Override
                        public void onRefresh() {
                            if (BuildConfig.DEBUG) {
                                AppLog.d(TAG, "onRefresh called from SwipeRefreshLayout");
                            }
                            DownloadUrl(true, false);
                        }
                    }
            );
        }

        RefreshListGui();

        return view;
    }

    public void EnableSingleUseFilter(boolean b) {
        this.singleUseFilter = b;
    }

    @Override
    protected void DownloadFinished() {
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setRefreshing(false);
        }
    }
}
