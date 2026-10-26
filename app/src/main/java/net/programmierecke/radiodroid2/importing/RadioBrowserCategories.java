package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The categories of the radio browser that RadioDroid shows as tabs.
 *
 * <p>The radio browser knows the stations with the most votes, the stations
 * that changed lately, the stations that are heard the most and the stations
 * that are heard right now. RadioDroid shows them as tabs, so that they can
 * be browsed. They can also be imported, so that they become folders of the
 * user and are there without a network.</p>
 *
 * <p>An import of these categories puts every station into the folder of its
 * category, and never into the favourites of the user.</p>
 */
public final class RadioBrowserCategories {

    /** One category of the radio browser. */
    public static final class Category {

        /** The name of the category, as it is shown to the user. */
        @NonNull
        public final String name;

        /** The path of the list of the category at the radio browser. */
        @NonNull
        public final String path;

        private Category(@NonNull String name, @NonNull String path) {
            this.name = name;
            this.path = path;
        }
    }

    /** The categories of the radio browser, in the order they are shown. */
    @NonNull
    public static final List<Category> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            new Category(ImportCategories.TOP_VOTE, "json/stations/topvote/100"),
            new Category(ImportCategories.CHANGED_LATELY, "json/stations/lastchange/100"),
            new Category(ImportCategories.TOP_CLICK, "json/stations/topclick/100"),
            new Category(ImportCategories.CURRENTLY_HEARD, "json/stations/lastclick/100")));

    private RadioBrowserCategories() {
    }

    /**
     * Turns the stations of the radio browser into the stations of an import.
     *
     * <p>Every station gets the name of the category as its group, so that
     * the import puts it into the folder of that category.</p>
     *
     * @param stations the stations that the radio browser gave.
     * @param category the name of the category the stations came from.
     * @return the stations of the import.
     */
    @NonNull
    public static List<ImportStation> toImportStations(@NonNull List<DataRadioStation> stations,
                                                       @NonNull String category) {
        List<ImportStation> result = new ArrayList<>(stations.size());
        for (DataRadioStation station : stations) {
            if (station == null || station.StreamUrl == null || station.StreamUrl.trim().isEmpty()) {
                continue;
            }
            ImportStation importStation = new ImportStation();
            importStation.name = station.Name == null ? "" : station.Name;
            importStation.streamUrl = station.StreamUrl.trim();
            importStation.group = category;
            importStation.logoUrl = station.IconUrl == null ? "" : station.IconUrl;
            importStation.country = station.Country == null ? "" : station.Country;
            importStation.language = station.Language == null ? "" : station.Language;
            importStation.tags = station.TagsAll == null ? "" : station.TagsAll;
            importStation.bitrate = station.Bitrate;
            importStation.codec = station.Codec == null ? "" : station.Codec;
            importStation.hls = station.Hls;
            // The station keeps the uuid of the radio browser, so that the
            // app knows that it is a station of the radio browser.
            importStation.stationUuid = station.StationUuid == null ? "" : station.StationUuid;
            importStation.radioBrowserUuid = importStation.stationUuid;
            result.add(importStation);
        }
        return result;
    }
}
