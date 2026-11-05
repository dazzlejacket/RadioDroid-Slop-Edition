package net.programmierecke.radiodroid2.tests;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static net.programmierecke.radiodroid2.tests.utils.RecyclerViewMatcher.withRecyclerView;
import static org.junit.Assume.assumeTrue;

import android.os.Build;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.espresso.action.ViewActions;
import androidx.test.filters.LargeTest;
import androidx.test.rule.ActivityTestRule;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.tests.utils.FirstViewMatcher;
import net.programmierecke.radiodroid2.tests.utils.TestLocales;
import net.programmierecke.radiodroid2.tests.utils.TestUtils;
import net.programmierecke.radiodroid2.tests.utils.ViewPagerIdlingResource;

import org.hamcrest.core.AllOf;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.hamcrest.Matchers.allOf;

@LargeTest
@RunWith(Parameterized.class)
public class UILangTest {
    private static final int STATIONS_COUNT = 20;
    @Parameterized.Parameter(value = 0)
    public Locale locale = Locale.ENGLISH;
    @Rule
    public ActivityTestRule<ActivityMain> activityRule
            = new ActivityTestRule<ActivityMain>(ActivityMain.class) {
        @Override
        protected void beforeActivityLaunched() {
            // Lingver may be initialized only once in the life of a process,
            // and the check needs a different language for every parameter.
            // The instance is made once and the language is changed after
            // that.
            TestLocales.use(ApplicationProvider.getApplicationContext(), locale);
            super.beforeActivityLaunched();
        }
    };

    @Parameterized.Parameters(name = "locale={0}")
    public static CopyOnWriteArrayList<Object[]> initParameters() {
        CopyOnWriteArrayList<Object[]> params = new CopyOnWriteArrayList<>();
        for (String availableLocale : BuildConfig.AVAILABLE_LOCALES) {
            params.add(new Object[]{parseLocale(availableLocale)});
        }

        return params;
    }

    private static Locale parseLocale(String str) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return Locale.forLanguageTag(str);
        } else {
            if (str.contains("-")) {
                String[] args = str.split("-");
                if (args.length > 2) {
                    return new Locale(args[0], args[1], args[3]);
                } else if (args.length > 1) {
                    return new Locale(args[0], args[1]);
                } else if (args.length == 1) {
                    return new Locale(args[0]);
                }
            }

            return new Locale(str);
        }
    }

    Locale getCurrentLocale() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return ApplicationProvider.getApplicationContext()
                    .getResources().getConfiguration().getLocales()
                    .get(0);
        } else {
            return ApplicationProvider.getApplicationContext()
                    .getResources().getConfiguration().locale;
        }
    }

    @Before
    public void setUp() {
        // A language that the system of the phone cannot show is not a
        // failure of the app, but the check cannot say anything about it
        // either. Such a language is skipped and the run says so, instead of
        // the check passing without having done anything.
        assumeTrue("the system of the phone cannot show the language " + locale,
                getCurrentLocale().equals(locale));

        TestUtils.populateFavourites(ApplicationProvider.getApplicationContext(), STATIONS_COUNT);
        TestUtils.populateHistory(ApplicationProvider.getApplicationContext(), STATIONS_COUNT);
    }

    @Test
    public void application_ShouldNotCrash_WithLanguage() {
        ViewPagerIdlingResource idlingResource = new ViewPagerIdlingResource(activityRule.getActivity().findViewById(R.id.viewpager), "ViewPager");
        IdlingRegistry.getInstance().register(idlingResource);

        {
            onView(AllOf.allOf(withId(R.id.buttonMore), isDescendantOfA(withRecyclerView(R.id.recyclerViewStations).atPosition(0)))).perform(ViewActions.click());
        }

        {
            onView(allOf(withId(R.id.nav_item_starred), FirstViewMatcher.firstView())).perform(ViewActions.click());
        }

        {
            onView(allOf(withId(R.id.nav_item_history), FirstViewMatcher.firstView())).perform(ViewActions.click());
        }

        {
            onView(allOf(withId(R.id.nav_item_alarm), FirstViewMatcher.firstView())).perform(ViewActions.click());
        }

        {
            onView(allOf(withId(R.id.nav_item_settings), FirstViewMatcher.firstView())).perform(ViewActions.click());
        }

        {
            onView(withId(R.id.fragment_player_small)).perform(ViewActions.swipeUp());
        }
    }
}
