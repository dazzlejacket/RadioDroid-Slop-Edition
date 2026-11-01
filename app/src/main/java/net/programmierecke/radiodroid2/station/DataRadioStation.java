package net.programmierecke.radiodroid2.station;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import androidx.annotation.Nullable;

import android.content.Context;
import android.os.Parcel;
import android.os.Parcelable;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.text.TextUtils;
import net.programmierecke.radiodroid2.logging.AppLog;

import net.programmierecke.radiodroid2.utils.ImageLoader;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.StationSaveManager;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.service.MediaSessionCallback;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import okhttp3.OkHttpClient;

import static net.programmierecke.radiodroid2.Utils.resourceToUri;

public class DataRadioStation implements Parcelable {
	static final String TAG = "DATAStation";
	public static final int MAX_REFRESH_RETRIES = 16;

	public static final String RADIO_STATION_LOCAL_INFO_CHAGED = "net.programmierecke.radiodroid2.radiostation.changed";
	public static final String RADIO_STATION_UUID = "UUID";

    public DataRadioStation() {
	}

	public String Name;
	public String StationUuid="";
	public String ChangeUuid="";
	public String StreamUrl;
	public String HomePageUrl;
	public String IconUrl;
	public String Country;
	public String CountryCode;
	public String State;
	public String TagsAll = "";
	public String Language;
	public int ClickCount;
	public int ClickTrend;
	public int Votes;
	public int RefreshRetryCount;
	public int Bitrate;
	public String Codec;
	public boolean Working = true;
	public boolean Hls = false;
	public boolean DeletedOnServer = false;

	/** The latitude of the place the station broadcasts from, in degrees. */
	public double latitude = 0;
	/** The longitude of the place the station broadcasts from, in degrees. */
	public double longitude = 0;
	/** True when the radio browser knows where the station broadcasts from. */
	public boolean hasGeoInfo = false;

	public String playableUrl;

	/**
	 * True when the station was imported into the app instead of coming from
	 * the radio browser.
	 */
	private boolean imported = false;

	/**
	 * The group the station was in, in the playlist it came from.
	 *
	 * <p>The radio browser knows the genres of a station in its tags, but a
	 * playlist often has a group of its own.</p>
	 */
	public String Group = "";

	/**
	 * The identifier of the channel at the xmplaylist service.
	 *
	 * <p>It is empty when the station does not come from a playlist that
	 * names its channels.</p>
	 */
	public String XmPlaylistChannelId = "";

	/**
	 * The number of the channel of the station, for example "22" for
	 * Pearl Jam Radio.
	 *
	 * <p>The number belongs to the channel and not to the stream
	 * at the provider of the station.</p>
	 */
	public String XmPlaylistChannelNumber = "";

	/**
	 * The identifier of the stream at the provider of the station.
	 *
	 * <p>It only means something at that provider, so it is never the
	 * identifier of a channel at the xmplaylist service.</p>
	 */
	public String XtreamStreamId = "";

	public StationSaveManager queue;

	@Deprecated
	public String StationId = "";

	public String getShortDetails(Context ctx) {
		List<String> aList = new ArrayList<String>();
		if (DeletedOnServer){
			aList.add(ctx.getResources().getString(R.string.station_detail_deleted_on_server));
		}
		if (!Working){
			aList.add(ctx.getResources().getString(R.string.station_detail_broken));
		}
		if (Bitrate > 0){
			aList.add(ctx.getResources().getString(R.string.station_detail_bitrate, Bitrate));
		}
		if (State != null) {
			if (!State.trim().equals(""))
				aList.add(State);
		}
		if (Language != null) {
			if (!Language.trim().equals(""))
				aList.add(Language);
		}
		return TextUtils.join(", ", aList);
	}

	public String getLongDetails(Context ctx) {
		List<String> aList = new ArrayList<>();
		if (DeletedOnServer){
			aList.add(ctx.getResources().getString(R.string.station_detail_deleted_on_server));
		}
		if (!Working){
			aList.add(ctx.getResources().getString(R.string.station_detail_broken));
		}
		if (Bitrate > 0){
			aList.add(ctx.getResources().getString(R.string.station_detail_bitrate, Bitrate));
		}
		if(!TextUtils.isEmpty(Codec)) {
			aList.add(Codec);
		}
		if (State != null) {
			if (!State.trim().equals(""))
				aList.add(State);
		}
		if (Language != null) {
			if (!Language.trim().equals(""))
				aList.add(Language);
		}
		return TextUtils.join(", ", aList);
	}

	public boolean hasIcon() {
		return !TextUtils.isEmpty(IconUrl);
	}

	private void fixStationFields(JSONObject anObject) {
		if (IconUrl == null || TextUtils.isEmpty(IconUrl.trim())) {
			IconUrl = "";
		}
		readGeoInfo(anObject);
	}

	/**
	 * Reads the position of the station from a radio browser answer.
	 *
	 * <p>The radio browser reports the coordinates as text and adds a flag
	 * that tells whether the position is known at all. A position of 0/0 is
	 * the "unknown" marker and is not accepted as a position.</p>
	 */
	private void readGeoInfo(JSONObject anObject) {
		try {
			if (anObject.has("latitude") && anObject.has("longitude")) {
				latitude = anObject.getDouble("latitude");
				longitude = anObject.getDouble("longitude");
				if (anObject.has("has_geo_info")) {
					hasGeoInfo = anObject.getInt("has_geo_info") != 0;
				} else {
					hasGeoInfo = true;
				}
				if (latitude == 0 && longitude == 0) {
					hasGeoInfo = false;
				}
			}
		} catch (JSONException e) {
			hasGeoInfo = false;
		}
	}

	public static List<DataRadioStation> DecodeJson(String result) {
		List<DataRadioStation> aList = new ArrayList<DataRadioStation>();
		if (result != null) {
			if (!result.trim().isEmpty()) {
				try {
					JSONArray jsonArray = new JSONArray(result);
					for (int i = 0; i < jsonArray.length(); i++) {
						try {
							JSONObject anObject = jsonArray.getJSONObject(i);

							DataRadioStation aStation = new DataRadioStation();
							aStation.Name = anObject.getString("name");
							aStation.StreamUrl = "";
							if (anObject.has("url")) {
								aStation.StreamUrl = anObject.getString("url");
							}
							if (anObject.has("stationuuid")) {
								aStation.StationUuid = anObject.getString("stationuuid");
							}
							if (!aStation.hasValidUuid()) {
								aStation.StationId = anObject.getString("id");
							}
							if (anObject.has("changeuuid")) {
								aStation.ChangeUuid = anObject.getString("changeuuid");
							}
							aStation.Votes = anObject.getInt("votes");
							if (anObject.has("refreshretrycount")) {
								aStation.RefreshRetryCount = anObject.getInt("refreshretrycount");
							} else {
								aStation.RefreshRetryCount = 0;
							}
							aStation.HomePageUrl = anObject.getString("homepage");
							aStation.TagsAll = anObject.optString("tags", "");
							aStation.Country = anObject.getString("country");
							if (anObject.has("countrycode")) {
								aStation.CountryCode = anObject.getString("countrycode");
							}
							aStation.State = anObject.getString("state");
							aStation.IconUrl = anObject.getString("favicon");
							aStation.Language = anObject.getString("language");
							aStation.ClickCount = anObject.getInt("clickcount");
							if (anObject.has("clicktrend")) {
								aStation.ClickTrend = anObject.getInt("clicktrend");
							}
							if (anObject.has("bitrate")) {
								aStation.Bitrate = anObject.getInt("bitrate");
							}
							if (anObject.has("codec")) {
								aStation.Codec = anObject.getString("codec");
							}
							if (anObject.has("lastcheckok")){
								aStation.Working = anObject.getInt("lastcheckok") != 0;
							}
							if (anObject.has("hls")){
								aStation.Hls = anObject.getInt("hls") != 0;
							}
							if (anObject.has("DeletedOnServer")){
								aStation.DeletedOnServer = anObject.getInt("DeletedOnServer") != 0;
							}
							if (anObject.has("imported")) {
								aStation.imported = "1".equals(anObject.getString("imported"));
							}

							aStation.Group = anObject.optString("group", "");
							aStation.XmPlaylistChannelId = anObject.optString("xmplaylistchannelid", "");
			aStation.XmPlaylistChannelNumber = anObject.optString("xmplaylistchannelnumber", "");
							aStation.XtreamStreamId = anObject.optString("xtreamstreamid", "");

							aStation.fixStationFields(anObject);

							aList.add(aStation);
						}catch(Exception e){
							AppLog.e(TAG, "DecodeJson() #2 "+e);
						}
					}

				} catch (JSONException e) {
					AppLog.e(TAG, "DecodeJson() #1 "+e);
				}
			}
		}
		return aList;
	}

	public static DataRadioStation DecodeJsonSingle(String result) {
		if (result != null) {
			if (!result.trim().isEmpty()) {
				try {
					JSONObject anObject = new JSONObject(result);

					DataRadioStation aStation = new DataRadioStation();
					aStation.Name = anObject.getString("name");
					aStation.StreamUrl = "";
					if (anObject.has("url")) {
						aStation.StreamUrl = anObject.getString("url");
					}
					if (anObject.has("stationuuid")) {
						aStation.StationUuid = anObject.getString("stationuuid");
					}
					if (!aStation.hasValidUuid()) {
						aStation.StationId = anObject.getString("id");
					}
					if (anObject.has("changeuuid")) {
						aStation.ChangeUuid = anObject.getString("changeuuid");
					}
					aStation.Votes = anObject.getInt("votes");
					if (anObject.has("refreshretrycount")) {
						aStation.RefreshRetryCount = anObject.getInt("refreshretrycount");
					} else {
						aStation.RefreshRetryCount = 0;
					}
					aStation.HomePageUrl = anObject.getString("homepage");
					aStation.TagsAll = anObject.optString("tags", "");
					aStation.Country = anObject.getString("country");
					if (anObject.has("countrycode")) {
						aStation.CountryCode = anObject.getString("countrycode");
					}
					aStation.State = anObject.getString("state");
					aStation.IconUrl = anObject.getString("favicon");
					aStation.Language = anObject.getString("language");
					aStation.ClickCount = anObject.getInt("clickcount");
					if (anObject.has("clicktrend")) {
						aStation.ClickTrend = anObject.getInt("clicktrend");
					}
					if (anObject.has(("bitrate"))) {
						aStation.Bitrate = anObject.getInt("bitrate");
					}
					if (anObject.has("codec")) {
						aStation.Codec = anObject.getString("codec");
					}
					if (anObject.has("lastcheckok")){
						aStation.Working = anObject.getInt("lastcheckok") != 0;
					}
					if (anObject.has("DeletedOnServer")){
						aStation.DeletedOnServer = anObject.getInt("DeletedOnServer") != 0;
					}
					if (anObject.has("imported")) {
						aStation.imported = "1".equals(anObject.getString("imported"));
					}

							aStation.Group = anObject.optString("group", "");
							aStation.XmPlaylistChannelId = anObject.optString("xmplaylistchannelid", "");
			aStation.XmPlaylistChannelNumber = anObject.optString("xmplaylistchannelnumber", "");
							aStation.XtreamStreamId = anObject.optString("xtreamstreamid", "");

					aStation.fixStationFields(anObject);

					return aStation;
				} catch (JSONException e) {
					AppLog.e(TAG, "DecodeJsonSingle() "+e);
				}
			}
		}
		return null;
	}

	public JSONObject toJson(){
		JSONObject obj = new JSONObject();
		try {
			// Plain null / empty check instead of TextUtils, so the serialiser
			// can be unit tested without the Android framework.
			if (StationUuid == null || StationUuid.isEmpty()) {
				obj.put("id", StationId);
			} else {
				obj.put("stationuuid", StationUuid);
			}
			obj.put("changeuuid",ChangeUuid);
			obj.put("name",Name);
			obj.put("homepage",HomePageUrl);
			obj.put("url",StreamUrl);
			obj.put("favicon",IconUrl);
			obj.put("country",Country);
			obj.put("countrycode",CountryCode);
			obj.put("state",State);
			obj.put("tags", TagsAll == null ? "" : TagsAll);
			obj.put("language",Language);
			obj.put("clickcount",ClickCount);
			obj.put("clicktrend",ClickTrend);
			if (RefreshRetryCount > 0) {
				obj.put("refreshretrycount", RefreshRetryCount);
			}
			obj.put("votes",Votes);
			obj.put("bitrate",""+Bitrate);
			obj.put("codec",Codec);
			obj.put("lastcheckok",Working ? "1" : "0");
			obj.put("DeletedOnServer",DeletedOnServer ? "1" : "0");
			obj.put("hls", Hls ? "1" : "0");
			if (imported) {
				obj.put("imported", "1");
			}
			obj.put("group", Group == null ? "" : Group);
			obj.put("xmplaylistchannelid", XmPlaylistChannelId == null ? "" : XmPlaylistChannelId);
			obj.put("xmplaylistchannelnumber", XmPlaylistChannelNumber == null ? "" : XmPlaylistChannelNumber);
			obj.put("xtreamstreamid", XtreamStreamId == null ? "" : XtreamStreamId);
			return obj;
		} catch (JSONException e) {
			AppLog.e(TAG, "toJson() "+e);
		}

		return null;
	}

	public boolean refresh(final OkHttpClient httpClient, final Context context) {
		boolean success = false;

		if (imported) {
			// An imported station is not known by the radio browser, so there
			// is nothing to refresh. Its address is the one of the playlist.
			return true;
		}

		DataRadioStation refreshedStation = (!TextUtils.isEmpty(StationUuid) ? Utils.getStationByUuid(httpClient, context, StationUuid) : Utils.getStationById(httpClient, context, StationId));

		if (refreshedStation != null && refreshedStation.hasValidUuid()) {
			copyPropertiesFrom(refreshedStation);
			RefreshRetryCount = 0;
			success = true;
		} else if (Utils.hasAnyConnection(context)) {
			RefreshRetryCount++;
		}
		return success;
	}

	public boolean hasValidUuid() {
		return StationUuid != null && !StationUuid.isEmpty();
	}

	/**
	 * True when the station was imported into the app.
	 *
	 * <p>An imported station is not known by the radio browser, so its
	 * address can not be looked up there and it can not be refreshed. It
	 * always plays with the address that came with the playlist.</p>
	 */
	public boolean isImported() {
		if (imported) {
			return true;
		}

		// The uuid of an imported station is built from its address, so a
		// station that comes back from the local database is recognised as
		// well, even though the flag was not stored with it.
		String derived = deriveImportedUuid(StreamUrl);
		return !derived.isEmpty() && derived.equals(StationUuid);
	}

	/**
	 * Marks the station as one that was imported into the app.
	 */
	public void setImported(boolean imported) {
		this.imported = imported;
	}

	/**
	 * The uuid that a station gets when it is imported into the app.
	 *
	 * <p>The uuid is built from the address of the stream, so the same
	 * station that is imported twice is not added twice.</p>
	 *
	 * @param streamUrl the address of the stream.
	 * @return the uuid of the imported station, or an empty string when there
	 *         is no address.
	 */
	public static String deriveImportedUuid(@Nullable String streamUrl) {
		if (streamUrl == null) {
			return "";
		}
		String key = normalizeStreamUrl(streamUrl);
		if (key.isEmpty()) {
			return "";
		}
		return UUID.nameUUIDFromBytes(("radiodroid-import:" + key).getBytes()).toString();
	}

	/**
	 * The form of an address that does not depend on the spaces and on the
	 * case of the address.
	 *
	 * <p>The identity of a station is its stream. The app therefore writes
	 * the address in the same way every time, so that the same station is
	 * found under every spelling of its address.</p>
	 *
	 * @param streamUrl the address of the stream.
	 * @return the address in the form that the app compares.
	 */
	public static String normalizeStreamUrl(@Nullable String streamUrl) {
		if (streamUrl == null) {
			return "";
		}
		return streamUrl.trim().toLowerCase(Locale.US);
	}

	public void copyPropertiesFrom(DataRadioStation station) {
		StationUuid = station.StationUuid;
		StationId = station.StationId;
		ChangeUuid = station.ChangeUuid;
		Name = station.Name;
		HomePageUrl = station.HomePageUrl;
		StreamUrl = station.StreamUrl;
		IconUrl = station.IconUrl;
		Country = station.Country;
		CountryCode = station.CountryCode;
		State = station.State;
		TagsAll = station.TagsAll;
		Language = station.Language;
		ClickCount = station.ClickCount;
		ClickTrend = station.ClickTrend;
		Votes = station.Votes;
		RefreshRetryCount = station.RefreshRetryCount;
		Bitrate = station.Bitrate;
		Codec = station.Codec;
		Working = station.Working;
	}


	@Override
	public int describeContents() {
		return 0;
	}

	@Override
	public void writeToParcel(Parcel dest, int flags) {
		dest.writeString(this.Name);
		dest.writeString(this.StationUuid);
		dest.writeString(this.ChangeUuid);
		dest.writeString(this.StreamUrl);
		dest.writeString(this.HomePageUrl);
		dest.writeString(this.IconUrl);
		dest.writeString(this.Country);
		dest.writeString(this.CountryCode);
		dest.writeString(this.State);
		dest.writeString(this.TagsAll);
		dest.writeString(this.Language);
		dest.writeInt(this.ClickCount);
		dest.writeInt(this.ClickTrend);
		dest.writeInt(this.Votes);
		dest.writeInt(this.Bitrate);
		dest.writeString(this.Codec);
		dest.writeByte(this.Working ? (byte) 1 : (byte) 0);
		dest.writeByte(this.Hls ? (byte) 1 : (byte) 0);
		dest.writeString(this.playableUrl);
		dest.writeString(this.StationId);
		dest.writeString(this.Group);
		dest.writeString(this.XmPlaylistChannelId);
		dest.writeString(this.XmPlaylistChannelNumber);
		dest.writeString(this.XtreamStreamId);
		dest.writeByte(this.imported ? (byte) 1 : (byte) 0);
	}

	protected DataRadioStation(Parcel in) {
		this.Name = in.readString();
		this.StationUuid = in.readString();
		this.ChangeUuid = in.readString();
		this.StreamUrl = in.readString();
		this.HomePageUrl = in.readString();
		this.IconUrl = in.readString();
		this.Country = in.readString();
		this.CountryCode = in.readString();
		this.State = in.readString();
		this.TagsAll = in.readString();
		this.Language = in.readString();
		this.ClickCount = in.readInt();
		this.ClickTrend = in.readInt();
		this.Votes = in.readInt();
		this.Bitrate = in.readInt();
		this.Codec = in.readString();
		this.Working = in.readByte() != 0;
		this.Hls = in.readByte() != 0;
		this.playableUrl = in.readString();
		this.StationId = in.readString();
		this.Group = in.readString();
		this.XmPlaylistChannelId = in.readString();
		this.XmPlaylistChannelNumber = in.readString();
		this.XtreamStreamId = in.readString();
		this.imported = in.readByte() != 0;
	}

	public static final Parcelable.Creator<DataRadioStation> CREATOR = new Parcelable.Creator<DataRadioStation>() {
		@Override
		public DataRadioStation createFromParcel(Parcel source) {
			return new DataRadioStation(source);
		}

		@Override
		public DataRadioStation[] newArray(int size) {
			return new DataRadioStation[size];
		}
	};

	public interface ShortcutReadyListener {
		void onShortcutReadyListener(ShortcutInfo shortcutInfo);
	}

    public void prepareShortcut(Context ctx, ShortcutReadyListener cb) {
        String iconUrl = hasIcon() ? IconUrl : resourceToUri(ctx.getResources(), R.drawable.ic_launcher).toString();
        ImageLoader.loadStationIconForBrowser(ctx, iconUrl, 128, Utils.useCircularIcons(ctx), new RadioIconTarget(ctx, this, cb));
    }

    class RadioIconTarget implements ImageLoader.BitmapTarget {
        DataRadioStation station;
        Context ctx;
        ShortcutReadyListener cb;

        RadioIconTarget(Context ctx, DataRadioStation station, ShortcutReadyListener cb) {
            super();
            this.ctx = ctx;
            this.station = station;
            this.cb = cb;
        }

        @Override
        public void onBitmapLoaded(Bitmap bitmap) {
            if (Build.VERSION.SDK_INT >= 25) {
                Intent playByUUIDintent = new Intent(MediaSessionCallback.ACTION_PLAY_STATION_BY_UUID, null, ctx, ActivityMain.class)
                        .putExtra(MediaSessionCallback.EXTRA_STATION_UUID, station.StationUuid);
                ShortcutInfo shortcut = new ShortcutInfo.Builder(ctx.getApplicationContext(), ctx.getPackageName() + "/" + station.StationUuid)
                        .setShortLabel(station.Name)
                        .setIcon(Icon.createWithBitmap(bitmap))
                        .setIntent(playByUUIDintent)
                        .build();
                cb.onShortcutReadyListener(shortcut);
            }
        }

        @Override
        public void onBitmapFailed(Drawable errorDrawable) {
            if (errorDrawable instanceof BitmapDrawable) {
                onBitmapLoaded(((BitmapDrawable) errorDrawable).getBitmap());
            }
        }

        @Override
        public void onPrepareLoad(Drawable placeHolderDrawable) {
            // No action needed
        }
    }
}
