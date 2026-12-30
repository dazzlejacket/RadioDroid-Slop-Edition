package net.programmierecke.radiodroid2;

import android.content.Context;
import android.content.res.Resources;
import android.os.Bundle;
import android.telephony.TelephonyManager;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.SearchView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentPagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.google.android.material.tabs.TabLayout;

import net.programmierecke.radiodroid2.discovery.FragmentForYou;
import net.programmierecke.radiodroid2.interfaces.IFragmentRefreshable;
import net.programmierecke.radiodroid2.interfaces.IFragmentSearchable;
import net.programmierecke.radiodroid2.station.FragmentStations;
import net.programmierecke.radiodroid2.station.StationsFilter;

import java.util.ArrayList;
import java.util.List;

public class FragmentTabs extends Fragment implements IFragmentRefreshable, IFragmentSearchable {
    private final String itsAdressWWWLocal = "json/stations/bycountryexact/internet?order=clickcount&reverse=true";
    private final String itsAdressWWWTopClick = "json/stations/topclick/100";
    private final String itsAdressWWWTopVote = "json/stations/topvote/100";
    private final String itsAdressWWWChangedLately = "json/stations/lastchange/100";
    private final String itsAdressWWWCurrentlyHeard = "json/stations/lastclick/100";
    private final String itsAdressWWWTags = "json/tags";
    private final String itsAdressWWWCountries = "json/countrycodes";
    private final String itsAdressWWWLanguages = "json/languages";

    // Note: the actual order of tabs is defined
    // further down when populating the ViewPagerAdapter
    private static final int IDX_FOR_YOU = 0;
    private static final int IDX_TOP_CLICK = 1;
    private static final int IDX_TOP_VOTE = 2;
    private static final int IDX_CHANGED_LATELY = 3;
    private static final int IDX_CURRENTLY_HEARD = 4;
    private static final int IDX_TAGS = 5;
    private static final int IDX_COUNTRIES = 6;
    private static final int IDX_LANGUAGES = 7;
    private static final int IDX_LOCAL = StationTabPlan.LOCAL_LOGICAL_INDEX;
    private static final int IDX_SEARCH = 9;

    public static ViewPager viewPager;

    private boolean hasLocalTab;
    private View stationSearchContainer;
    private SearchView stationSearchView;
    private boolean syncingStationSearch;
    private String queuedSearchQuery; // Search may be requested before onCreateView so we should wait
    private StationsFilter.SearchStyle queuedSearchStyle;

    private final Fragment[] fragments = new Fragment[10];
    private final String[] addresses = new String[]{
            "",
            itsAdressWWWTopClick,
            itsAdressWWWTopVote,
            itsAdressWWWChangedLately,
            itsAdressWWWCurrentlyHeard,
            itsAdressWWWTags,
            itsAdressWWWCountries,
            itsAdressWWWLanguages,
            itsAdressWWWLocal,
            ""
    };

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View x = inflater.inflate(R.layout.layout_tabs, null);
        final TabLayout tabLayout = getActivity().findViewById(R.id.tabs);
        viewPager = x.findViewById(R.id.viewpager);

        setupViewPager(viewPager);
        setupStationSearch(x);

        if (queuedSearchQuery != null) {
            AppLog.d("TABS", "do queued search by name:"+ queuedSearchQuery);
            Search(queuedSearchStyle, queuedSearchQuery);
            queuedSearchQuery = null;
            queuedSearchStyle = StationsFilter.SearchStyle.ByName;
        }

        /*
         * Now , this is a workaround ,
         * The setupWithViewPager doesn't works without the runnable .
         * Maybe a Support Library Bug .
         */

        tabLayout.post(new Runnable() {
            @Override
            public void run() {
                if(getContext() != null)
                    tabLayout.setupWithViewPager(viewPager);
            }
        });

        return x;
    }

    @Override
    public void onResume() {
        super.onResume();

        final TabLayout tabLayout = getActivity().findViewById(R.id.tabs);
        tabLayout.setVisibility(View.VISIBLE);
    }

    @Override
    public void onPause() {
        super.onPause();

        final TabLayout tabLayout = getActivity().findViewById(R.id.tabs);
        tabLayout.setVisibility(View.GONE);
    }

    private void setupStationSearch(@Nullable View root) {
        if (root == null) {
            return;
        }
        SearchView searchView = root.findViewById(R.id.stationSearchView);
        if (searchView == null) {
            return;
        }
        stationSearchContainer = root.findViewById(R.id.stationSearchContainer);
        stationSearchView = searchView;
        searchView.setIconified(false);
        searchView.clearFocus();
        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                Search(StationsFilter.SearchStyle.ByName, query);
                searchView.clearFocus();
                return true;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                if (!syncingStationSearch) {
                    Search(StationsFilter.SearchStyle.ByName, newText);
                }
                return true;
            }
        });
    }

    private String getCountryCode() {
        Context ctx = getContext();
        String countryCode = null;
        if (ctx != null) {
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            countryCode = tm.getNetworkCountryIso();
            AppLog.d("MAIN", "Network country code: '" + countryCode + "'");
            if (countryCode != null && countryCode.length() == 2) {
                return countryCode;
            }
            countryCode = tm.getSimCountryIso();
            AppLog.d("MAIN", "Sim country code: '" + countryCode + "'");
            if (countryCode != null && countryCode.length() == 2) {
                return countryCode;
            }
            countryCode = ctx.getResources().getConfiguration().locale.getCountry();
            addresses[IDX_LOCAL] = "json/stations/bycountrycodeexact/?order=clickcount&reverse=true";
            AppLog.d("MAIN", "Locale: '" + countryCode + "'");
            if (countryCode != null && countryCode.length() == 2) {
                return countryCode;
            }
        }
        return null;
    }

    private void setupViewPager(ViewPager viewPager) {
        String countryCode = getCountryCode();
        hasLocalTab = countryCode != null;
        if (countryCode != null){
            addresses[IDX_LOCAL] = "json/stations/bycountrycodeexact/" + countryCode + "?order=clickcount&reverse=true";
        }

        fragments[IDX_FOR_YOU] = new FragmentForYou();
        fragments[IDX_TOP_CLICK] = new FragmentStations();
        fragments[IDX_TOP_VOTE] = new FragmentStations();
        fragments[IDX_CHANGED_LATELY] = new FragmentStations();
        fragments[IDX_CURRENTLY_HEARD] = new FragmentStations();
        fragments[IDX_TAGS] = new FragmentCategories();
        fragments[IDX_COUNTRIES] = new FragmentCategories();
        fragments[IDX_LANGUAGES] = new FragmentCategories();
        fragments[IDX_LOCAL] = new FragmentStations();
        fragments[IDX_SEARCH] = new FragmentStations();

        for (int i=0;i<fragments.length;i++) {
            Bundle bundle = new Bundle();
            bundle.putString("url", addresses[i]);

            // Enable search for the dedicated search tab
            if (i == IDX_SEARCH) {
                bundle.putBoolean(FragmentStations.KEY_SEARCH_ENABLED, true);
            }
            // Enable search for all station fragments on TV devices for better navigation
            else if (fragments[i] instanceof FragmentStations && Utils.isRunningOnTV(getContext())) {
                bundle.putBoolean(FragmentStations.KEY_SEARCH_ENABLED, true);
            }

            fragments[i].setArguments(bundle);
        }

        ((FragmentCategories) fragments[IDX_TAGS]).EnableSingleUseFilter(true);
        ((FragmentCategories) fragments[IDX_TAGS]).SetBaseSearchLink(StationsFilter.SearchStyle.ByTagExact);
        ((FragmentCategories) fragments[IDX_COUNTRIES]).SetBaseSearchLink(StationsFilter.SearchStyle.ByCountryCodeExact);
        ((FragmentCategories) fragments[IDX_LANGUAGES]).SetBaseSearchLink(StationsFilter.SearchStyle.ByLanguageExact);

        FragmentManager m = getChildFragmentManager();
        ViewPagerAdapter adapter = new ViewPagerAdapter(m);
        adapter.addFragment(fragments[IDX_FOR_YOU], R.string.action_for_you);
        adapter.addFragment(fragments[IDX_TOP_CLICK], R.string.action_top_click);
        adapter.addFragment(fragments[IDX_TOP_VOTE], R.string.action_top_vote);
        adapter.addFragment(fragments[IDX_CHANGED_LATELY], R.string.action_changed_lately);
        adapter.addFragment(fragments[IDX_CURRENTLY_HEARD], R.string.action_currently_playing);
        adapter.addFragment(fragments[IDX_TAGS], R.string.action_tags);
        adapter.addFragment(fragments[IDX_COUNTRIES], R.string.action_countries);
        adapter.addFragment(fragments[IDX_LANGUAGES], R.string.action_languages);
        if (countryCode != null){
            adapter.addFragment(fragments[IDX_LOCAL], R.string.action_local);
        }
        adapter.addFragment(fragments[IDX_SEARCH], R.string.action_search);
        viewPager.setAdapter(adapter);
    }

    public void Search(StationsFilter.SearchStyle searchStyle, final String query) {
        AppLog.d("TABS","Search = "+ query + " searchStyle="+searchStyle);
        syncStationSearch(query);
        if (viewPager != null) {
            AppLog.d("TABS","a Search = "+ query);
            viewPager.setCurrentItem(StationTabPlan.visiblePosition(IDX_SEARCH, hasLocalTab), false);
            ((IFragmentSearchable)fragments[IDX_SEARCH]).Search(searchStyle, query);
        } else {
            AppLog.d("TABS","b Search = "+ query);
            queuedSearchQuery = query;
            queuedSearchStyle = searchStyle;
        }
    }

    /** The toolbar search replaces the always visible field while it is open. */
    public void setStationSearchVisible(boolean visible) {
        if (stationSearchContainer != null) {
            stationSearchContainer.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    /** Keeps the visible search field in step with a search opened from the toolbar. */
    private void syncStationSearch(@Nullable String query) {
        if (stationSearchView == null) {
            return;
        }
        String wanted = query == null ? "" : query;
        if (wanted.contentEquals(stationSearchView.getQuery())) {
            return;
        }
        syncingStationSearch = true;
        stationSearchView.setQuery(wanted, false);
        syncingStationSearch = false;
    }

    @Override
    public void Refresh() {
        Fragment fragment = getCurrentFragment();
        if (fragment instanceof FragmentBase) {
            ((FragmentBase) fragment).DownloadUrl(true);
        } else if (fragment instanceof IFragmentRefreshable) {
            ((IFragmentRefreshable) fragment).Refresh();
        }
    }

    /**
     * Get the currently visible fragment for TV remote navigation
     * @return the currently visible fragment
     */
    public Fragment getCurrentFragment() {
        if (viewPager != null && viewPager.getCurrentItem() >= 0) {
            int logicalIndex = StationTabPlan.logicalIndex(viewPager.getCurrentItem(), hasLocalTab);
            if (logicalIndex < fragments.length) {
                return fragments[logicalIndex];
            }
        }
        return null;
    }

    class ViewPagerAdapter extends FragmentPagerAdapter {
        private final List<Fragment> mFragmentList = new ArrayList<>();
        private final List<Integer> mFragmentTitleList = new ArrayList<Integer>();

        public ViewPagerAdapter(FragmentManager manager) {
            super(manager);
        }

        @Override
        public Fragment getItem(int position) {
            return mFragmentList.get(position);
        }

        @Override
        public int getCount() {
            return mFragmentList.size();
        }

        public void addFragment(Fragment fragment, int title) {
            mFragmentList.add(fragment);
            mFragmentTitleList.add(title);
        }

        @Override
        public CharSequence getPageTitle(int position) {
            Resources res = getResources();
            return res.getString(mFragmentTitleList.get(position));
        }
    }
}
