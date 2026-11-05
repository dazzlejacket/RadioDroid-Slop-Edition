package net.programmierecke.radiodroid2.tests.utils;

import android.app.Application;
import android.content.Context;

import com.yariksoffice.lingver.Lingver;
import com.yariksoffice.lingver.store.InMemoryLocaleStore;

import java.util.Locale;

/**
 * The language of the app while the checks run.
 *
 * <p>Lingver may be initialized only once in the life of a process, and the
 * check of the language of the app needs a different language for every
 * parameter of the check. The instance is therefore made once and the
 * language is changed afterwards.</p>
 *
 * <p>The language is kept in the memory of the check. The store of the
 * preferences would write it into the preferences of the app, and the
 * preferences of the user may not be touched by a check.</p>
 */
public final class TestLocales {

    /** Whether the instance of Lingver is already there. */
    private static boolean initialized = false;

    private TestLocales() {
        // A class of decisions, not of things.
    }

    /**
     * The app is to speak the given language.
     *
     * @param context any context of the app.
     * @param locale  the language of the app.
     */
    public static void use(Context context, Locale locale) {
        final Application application = (Application) context.getApplicationContext();
        if (!initialized) {
            Lingver.init(application, new InMemoryLocaleStore());
            initialized = true;
        }
        Lingver.getInstance().setLocale(context, locale);
    }
}
