package net.programmierecke.radiodroid2.database.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import net.programmierecke.radiodroid2.station.DataRadioStation;

/**
 * A station of the local station database.
 *
 * <p>The entity mirrors the fields of the radio browser, so that the local
 * copy of a station stays comparable with the remote one. The favourite flag
 * and the folder belong to this app and not to the radio browser.</p>
 */
@Entity(tableName = "stations", indices = {
        @Index(value = {"stationUuid"}, unique = true),
        @Index(value = {"name"}),
        @Index(value = {"country"}),
        @Index(value = {"tags"}),
        @Index(value = {"favourite"}),
        @Index(value = {"folderId"})
})
public class StationEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    /** The uuid of the station in the radio browser. */
    @ColumnInfo(name = "stationUuid")
    @NonNull
    public String stationUuid = "";

    @ColumnInfo(name = "name")
    @NonNull
    public String name = "";

    @ColumnInfo(name = "streamUrl")
    @NonNull
    public String streamUrl = "";

    @ColumnInfo(name = "homePageUrl")
    @NonNull
    public String homePageUrl = "";

    @ColumnInfo(name = "iconUrl")
    @NonNull
    public String iconUrl = "";

    @ColumnInfo(name = "country")
    @NonNull
    public String country = "";

    @ColumnInfo(name = "countryCode")
    @NonNull
    public String countryCode = "";

    @ColumnInfo(name = "state")
    @NonNull
    public String state = "";

    /** The comma separated list of the genres of the station. */
    @ColumnInfo(name = "tags")
    @NonNull
    public String tags = "";

    @ColumnInfo(name = "language")
    @NonNull
    public String language = "";

    @ColumnInfo(name = "codec")
    @NonNull
    public String codec = "";

    @ColumnInfo(name = "bitrate")
    public int bitrate;

    @ColumnInfo(name = "clickCount")
    public int clickCount;

    @ColumnInfo(name = "votes")
    public int votes;

    @ColumnInfo(name = "working")
    public boolean working = true;

    @ColumnInfo(name = "hls")
    public boolean hls;

    @ColumnInfo(name = "latitude")
    public double latitude;

    @ColumnInfo(name = "longitude")
    public double longitude;

    @ColumnInfo(name = "hasGeoInfo")
    public boolean hasGeoInfo;

    /** The time the station was played the last time, in milliseconds. */
    @ColumnInfo(name = "lastPlayedAt")
    public long lastPlayedAt;

    /** The time the station was added to the favourites, in milliseconds. */
    @ColumnInfo(name = "addedAt")
    public long addedAt;

    /** True when the station is one of the favourites of the user. */
    @ColumnInfo(name = "favourite")
    public boolean favourite;

    /** The folder the station belongs to, or {@code null} when it has none. */
    @ColumnInfo(name = "folderId")
    @Nullable
    public String folderId;

    /** The position of the station inside its folder. */
    @ColumnInfo(name = "sortOrder")
    public int sortOrder;

    /** Builds an entity from a station of the app. */
    @NonNull
    public static StationEntity from(@NonNull DataRadioStation station) {
        StationEntity entity = new StationEntity();
        entity.stationUuid = station.StationUuid == null ? "" : station.StationUuid;
        entity.name = station.Name == null ? "" : station.Name;
        entity.streamUrl = station.StreamUrl == null ? "" : station.StreamUrl;
        entity.homePageUrl = station.HomePageUrl == null ? "" : station.HomePageUrl;
        entity.iconUrl = station.IconUrl == null ? "" : station.IconUrl;
        entity.country = station.Country == null ? "" : station.Country;
        entity.countryCode = station.CountryCode == null ? "" : station.CountryCode;
        entity.state = station.State == null ? "" : station.State;
        entity.tags = station.TagsAll == null ? "" : station.TagsAll;
        entity.language = station.Language == null ? "" : station.Language;
        entity.codec = station.Codec == null ? "" : station.Codec;
        entity.bitrate = station.Bitrate;
        entity.clickCount = station.ClickCount;
        entity.votes = station.Votes;
        entity.working = station.Working;
        entity.hls = station.Hls;
        entity.latitude = station.latitude;
        entity.longitude = station.longitude;
        entity.hasGeoInfo = station.hasGeoInfo;
        return entity;
    }

    /** Converts the entity back into a station of the app. */
    @NonNull
    public DataRadioStation toStation() {
        DataRadioStation station = new DataRadioStation();
        station.StationUuid = stationUuid;
        station.Name = name;
        station.StreamUrl = streamUrl;
        station.HomePageUrl = homePageUrl;
        station.IconUrl = iconUrl;
        station.Country = country;
        station.CountryCode = countryCode;
        station.State = state;
        station.TagsAll = tags;
        station.Language = language;
        station.Codec = codec;
        station.Bitrate = bitrate;
        station.ClickCount = clickCount;
        station.Votes = votes;
        station.Working = working;
        station.Hls = hls;
        return station;
    }
}
