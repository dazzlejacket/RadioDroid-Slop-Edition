/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.lyrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.HttpClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tries the configured lyrics providers in order and remembers what it found.
 *
 * <p>The repository is the only place that knows about the provider chain.
 * The UI asks it for the lyrics of the track that is playing and gets either
 * a result or {@code null}.</p>
 *
 * <p>Results are cached in memory, so switching back and forth between two
 * tracks does not hit the network twice for the same song.</p>
 */
public class LyricsRepository {

    private final List<LyricsProvider> providers = new ArrayList<>();
    private final Map<String, LyricsResult> cache = new LinkedHashMap<>();
    private final int maxCacheEntries;

    public LyricsRepository(@NonNull List<LyricsProvider> providers) {
        this(providers, 64);
    }

    public LyricsRepository(@NonNull List<LyricsProvider> providers, int maxCacheEntries) {
        this.providers.addAll(providers);
        this.maxCacheEntries = Math.max(1, maxCacheEntries);
    }

    /**
     * The repository with the default chain of providers.
     *
     * <p>The network traffic goes through the shared HTTP client of the app.
     * The caller owns the instance, because only the owner can keep it alive
     * long enough for the cache to be of use.</p>
     */
    @NonNull
    public static LyricsRepository createDefault() {
        List<LyricsProvider> defaultProviders = new ArrayList<>();
        defaultProviders.add(new LrclibProvider(HttpClient.getInstance(), LrclibProvider.DEFAULT_BASE_URL));
        return new LyricsRepository(defaultProviders);
    }

    /** The ids of the providers, in the order in which they are tried. */
    @NonNull
    public List<String> getProviderIds() {
        List<String> ids = new ArrayList<>();
        for (LyricsProvider provider : providers) {
            ids.add(provider.getId());
        }
        return Collections.unmodifiableList(ids);
    }

    /**
     * Looks up the lyrics of a track.
     *
     * @return the lyrics, or {@code null} when no provider has them.
     */
    @Nullable
    public LyricsResult getLyrics(@NonNull String artist, @NonNull String track,
                                   @Nullable Integer durationSeconds) {
        if (artist.trim().isEmpty() || track.trim().isEmpty()) {
            // Without an artist and a title there is nothing to look up, and
            // guessing would only produce wrong lyrics.
            return null;
        }

        String key = cacheKey(artist, track, durationSeconds);
        synchronized (cache) {
            if (cache.containsKey(key)) {
                return cache.get(key);
            }
        }

        for (LyricsProvider provider : providers) {
            LyricsResult result;
            try {
                result = provider.fetch(artist, track, durationSeconds);
            } catch (Exception e) {
                // A broken provider must not stop the chain.
                continue;
            }
            if (result != null && result.hasContent()) {
                putInCache(key, result);
                return result;
            }
        }
        return null;
    }

    /** Removes every cached entry. */
    public void clearCache() {
        synchronized (cache) {
            cache.clear();
        }
    }

    private void putInCache(@NonNull String key, @NonNull LyricsResult result) {
        synchronized (cache) {
            cache.put(key, result);
            while (cache.size() > maxCacheEntries) {
                String oldest = cache.keySet().iterator().next();
                cache.remove(oldest);
            }
        }
    }

    /** The key of a track in the cache. */
    @NonNull
    private static String cacheKey(@NonNull String artist, @NonNull String track, @Nullable Integer duration) {
        return artist.toLowerCase(Locale.US)
                + "|" + track.toLowerCase(Locale.US)
                + "|" + (duration == null ? "" : duration);
    }
}
