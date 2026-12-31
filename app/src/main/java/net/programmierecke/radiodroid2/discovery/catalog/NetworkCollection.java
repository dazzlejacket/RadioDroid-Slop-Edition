package net.programmierecke.radiodroid2.discovery.catalog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * A browsable radio network collection (for example "YouRadio / Exclusive Radio",
 * "YouRadio Music Vault (1950-2026)", "RADIO BOB!", "Miled Music", "SomaFM",
 * "Radio Paradise", "NTS Radio", or "laut.fm").
 */
public final class NetworkCollection {

    @NonNull public final String id;
    @NonNull public final String providerId;
    @NonNull public final String name;
    @NonNull public final String subtitle;
    @NonNull public final String homepageUrl;
    @NonNull public final String iconUrl;
    @NonNull public final String countryCode;
    @NonNull public final List<CatalogStation> stations;

    public NetworkCollection(@NonNull String id,
                             @NonNull String providerId,
                             @NonNull String name,
                             @NonNull String subtitle,
                             @NonNull String homepageUrl,
                             @NonNull String iconUrl,
                             @NonNull String countryCode,
                             @Nullable List<CatalogStation> stations) {
        this.id = id;
        this.providerId = providerId;
        this.name = name;
        this.subtitle = subtitle;
        this.homepageUrl = homepageUrl;
        this.iconUrl = iconUrl;
        this.countryCode = countryCode;
        this.stations = stations == null
                ? Collections.<CatalogStation>emptyList()
                : Collections.unmodifiableList(stations);
    }

    public int size() {
        return stations.size();
    }
}
