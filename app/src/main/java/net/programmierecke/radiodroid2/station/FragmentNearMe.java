package net.programmierecke.radiodroid2.station;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.location.LocationManager;
import android.os.AsyncTask;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.CountryFlagsLoader;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.utils.GeoUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import okhttp3.OkHttpClient;

/**
 * The radio stations around the position of the user.
 *
 * <p>The position is taken from the location services of the device. When the
 * user does not want to grant the location permission - or when the device
 * does not know where it is - the position can be entered by hand, so that
 * the screen works without any location permission at all.</p>
 *
 * <p>The stations are asked for at the radio browser and are sorted by their
 * distance to the position of the user.</p>
 */
public class FragmentNearMe extends Fragment {

    private static final String TAG = "FragmentNearMe";

    /** The radii in kilometres the user can choose from. */
    private static final int[] RADII_KM = {10, 25, 50, 100, 200, 500};

    /** The index of the default radius (100 km) inside {@link #RADII_KM}. */
    private static final int DEFAULT_RADIUS_INDEX = 3;

    /** How many stations the fallback search asks the radio browser for. */
    private static final int FALLBACK_STATION_COUNT = 200;

    private RecyclerView recyclerViewStations;
    private Spinner spinnerRadius;
    private ProgressBar progressLoading;
    private TextView textViewEmpty;
    private View layoutError;
    private TextView textViewError;
    private MaterialButton buttonRetry;

    private NearMeStationAdapter adapter;

    private AsyncTask<Void, Void, Location> positionTask;
    private AsyncTask<Void, Void, List<DataRadioStation>> downloadTask;

    private int radiusKm = RADII_KM[DEFAULT_RADIUS_INDEX];
    private double latitude = Double.NaN;
    private double longitude = Double.NaN;
    private boolean positionKnown = false;
    private boolean viewCreated = false;

    /**
     * The launcher for the runtime permissions that are needed to find out
     * where the device is.
     */
    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> onLocationPermissionResult(result));

    /**
     * Starts a station the same way the other station lists of the app do.
     */
    private void onStationClick(DataRadioStation theStation) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        Utils.showPlaySelection(radioDroidApp, theStation, getActivity().getSupportFragmentManager());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_near_me, container, false);

        recyclerViewStations = view.findViewById(R.id.recyclerViewStations);
        spinnerRadius = view.findViewById(R.id.spinnerRadius);
        progressLoading = view.findViewById(R.id.progressLoading);
        textViewEmpty = view.findViewById(R.id.textViewEmpty);
        layoutError = view.findViewById(R.id.layoutError);
        textViewError = view.findViewById(R.id.textViewError);
        buttonRetry = view.findViewById(R.id.btnRetry);

        setupRadiusSpinner();
        setupStationList();

        buttonRetry.setOnClickListener(v -> {
            if (positionKnown) {
                loadStations();
            } else {
                findPosition();
            }
        });

        viewCreated = true;

        findPosition();

        return view;
    }

    /**
     * Fills the spinner with the radii the user can choose from.
     */
    private void setupRadiusSpinner() {
        List<String> radiusLabels = new ArrayList<>();
        for (int radius : RADII_KM) {
            radiusLabels.add(getString(R.string.near_me_radius_km, radius));
        }

        ArrayAdapter<String> radiusAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, radiusLabels);
        radiusAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        spinnerRadius.setAdapter(radiusAdapter);
        spinnerRadius.setSelection(indexOfRadius(radiusKm));
        spinnerRadius.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                int newRadius = RADII_KM[position];
                if (newRadius == radiusKm) {
                    return;
                }
                radiusKm = newRadius;
                if (positionKnown) {
                    loadStations();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /**
     * @return the place of the radius inside {@link #RADII_KM}
     */
    private static int indexOfRadius(int radius) {
        for (int i = 0; i < RADII_KM.length; i++) {
            if (RADII_KM[i] == radius) {
                return i;
            }
        }
        return DEFAULT_RADIUS_INDEX;
    }

    /**
     * Fills the list with the stations around the position of the user.
     */
    private void setupStationList() {
        adapter = new NearMeStationAdapter(requireContext(), this::onStationClick);

        LinearLayoutManager llm = new LinearLayoutManager(getContext());
        llm.setOrientation(LinearLayoutManager.VERTICAL);

        recyclerViewStations.setLayoutManager(llm);
        recyclerViewStations.setAdapter(adapter);
        recyclerViewStations.addItemDecoration(
                new DividerItemDecoration(recyclerViewStations.getContext(), llm.getOrientation()));
    }

    /**
     * Looks for the position of the user and asks for the stations around it.
     *
     * <p>When the permission is missing, it is asked for. When the permission
     * is not granted or when the device does not know where it is, the
     * position is asked for by hand.</p>
     */
    private void findPosition() {
        Context context = getContext();
        if (context == null) {
            return;
        }

        if (!Utils.hasAnyConnection(context)) {
            showError(getString(R.string.near_me_error_no_connection));
            return;
        }

        if (hasLocationPermission()) {
            readLastKnownPosition();
        } else {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    /**
     * @return true when the app is allowed to read the position of the device
     */
    private boolean hasLocationPermission() {
        Context context = getContext();
        if (context == null) {
            return false;
        }
        boolean fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        return fine || coarse;
    }

    /**
     * The result of the request for the location permission.
     */
    private void onLocationPermissionResult(@NonNull Map<String, Boolean> result) {
        boolean granted = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));

        if (granted) {
            readLastKnownPosition();
        } else {
            showMessage(getString(R.string.near_me_permission_denied));
            askForPositionByHand();
        }
    }

    /**
     * Reads the last known position of the device and asks for the stations
     * around it. The location services are asked in the background, because
     * they can block for a moment.
     */
    private void readLastKnownPosition() {
        showLoading();

        final Context context = requireContext().getApplicationContext();

        positionTask = new AsyncTask<Void, Void, Location>() {
            @Nullable
            @Override
            protected Location doInBackground(Void... params) {
                return findLastKnownLocation(context);
            }

            @Override
            protected void onPostExecute(Location location) {
                positionTask = null;
                if (!isAdded() || !viewCreated) {
                    return;
                }
                if (location != null) {
                    setPosition(location.getLatitude(), location.getLongitude());
                    loadStations();
                } else {
                    showMessage(getString(R.string.near_me_no_position));
                    askForPositionByHand();
                }
            }
        }.execute();
    }

    /**
     * The last position the location services of the device know about.
     *
     * <p>The network provider is asked first, because its position is usually
     * the fresher one, but the older position of the GPS provider is used
     * when it is the only one that is known.</p>
     *
     * @return the last known position or null when there is none
     */
    @Nullable
    private Location findLastKnownLocation(Context context) {
        if (context == null) {
            return null;
        }

        LocationManager locationManager =
                (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (locationManager == null) {
            return null;
        }

        Location best = null;
        String[] providers = {LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER};
        for (String provider : providers) {
            try {
                if (!locationManager.isProviderEnabled(provider)) {
                    continue;
                }
                Location candidate = locationManager.getLastKnownLocation(provider);
                if (candidate == null) {
                    continue;
                }
                if (best == null || candidate.getTime() > best.getTime()) {
                    best = candidate;
                }
            } catch (SecurityException e) {
                AppLog.w(TAG, "no permission for the location provider " + provider);
            } catch (IllegalArgumentException e) {
                AppLog.w(TAG, "unknown location provider " + provider);
            }
        }
        return best;
    }

    /**
     * Keeps the position the stations are searched around.
     */
    private void setPosition(double newLatitude, double newLongitude) {
        latitude = newLatitude;
        longitude = newLongitude;
        positionKnown = true;
    }

    /**
     * Asks the radio browser for the stations around the position of the user
     * and sorts them by their distance.
     */
    private void loadStations() {
        if (downloadTask != null) {
            downloadTask.cancel(true);
            downloadTask = null;
        }

        showLoading();

        final double stationLatitude = latitude;
        final double stationLongitude = longitude;
        final int stationRadius = radiusKm;
        final Context context = requireContext().getApplicationContext();

        downloadTask = new AsyncTask<Void, Void, List<DataRadioStation>>() {
            @Nullable
            @Override
            protected List<DataRadioStation> doInBackground(Void... params) {
                RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();
                OkHttpClient httpClient = radioDroidApp.getHttpClient();

                List<DataRadioStation> stations = downloadByGeo(httpClient, context,
                        stationLatitude, stationLongitude, stationRadius);
                if (stations == null || stations.isEmpty()) {
                    stations = downloadBySearch(httpClient, context,
                            stationLatitude, stationLongitude, stationRadius);
                }
                return stations;
            }

            @Override
            protected void onPostExecute(List<DataRadioStation> result) {
                downloadTask = null;
                if (!isAdded() || !viewCreated || adapter == null) {
                    return;
                }
                if (result == null) {
                    showError(getString(R.string.near_me_error_list_update));
                    return;
                }

                List<DataRadioStation> sorted =
                        GeoUtils.sortByDistance(result, stationLatitude, stationLongitude);
                adapter.setStations(sorted, stationLatitude, stationLongitude);

                if (sorted.isEmpty()) {
                    showEmpty();
                } else {
                    showStations();
                }
            }
        }.execute();
    }

    /**
     * The stations around a position, as the radio browser knows them.
     *
     * @return the stations around the position or null when the radio browser
     *         did not answer
     */
    @Nullable
    private List<DataRadioStation> downloadByGeo(OkHttpClient httpClient, Context context,
                                                 double stationLatitude, double stationLongitude,
                                                 int stationRadius) {
        String path = "json/stations/bygeo/" + formatCoordinate(stationLatitude) + ","
                + formatCoordinate(stationLongitude) + "/" + stationRadius;
        if (BuildConfig.DEBUG) {
            AppLog.d(TAG, "asking the radio browser for " + path);
        }

        String result = Utils.downloadFeedRelative(httpClient, context, path, true, null);
        if (result == null) {
            return null;
        }

        List<DataRadioStation> stations = DataRadioStation.DecodeJson(result);
        return stations.isEmpty() ? null : stations;
    }

    /**
     * The fallback for the radio browser, when it does not know the stations
     * around a position. Only the stations inside the radius are kept.
     *
     * @return the stations around the position or null when the radio browser
     *         did not answer
     */
    @Nullable
    private List<DataRadioStation> downloadBySearch(OkHttpClient httpClient, Context context,
                                                    double stationLatitude, double stationLongitude,
                                                    int stationRadius) {
        String path = "json/stations/search?limit=" + FALLBACK_STATION_COUNT
                + "&hidebroken=true&has_geo_info=true&order=clickcount&reverse=true";
        if (BuildConfig.DEBUG) {
            AppLog.d(TAG, "asking the radio browser for " + path);
        }

        String result = Utils.downloadFeedRelative(httpClient, context, path, true, null);
        if (result == null) {
            return null;
        }

        List<DataRadioStation> nearby = new ArrayList<>();
        for (DataRadioStation station : DataRadioStation.DecodeJson(result)) {
            double distance = GeoUtils.distanceKm(stationLatitude, stationLongitude,
                    station.latitude, station.longitude);
            if (!Double.isNaN(distance) && distance <= stationRadius) {
                nearby.add(station);
            }
        }
        return nearby;
    }

    /**
     * @return the coordinate in the format the radio browser wants it
     */
    private static String formatCoordinate(double coordinate) {
        return String.format(Locale.US, "%.6f", coordinate);
    }

    /**
     * Lets the user type the position the stations should be searched around.
     */
    private void askForPositionByHand() {
        Context context = getContext();
        if (context == null || !viewCreated) {
            return;
        }

        LinearLayout inputs = new LinearLayout(context);
        inputs.setOrientation(LinearLayout.VERTICAL);

        final EditText latitudeInput = new EditText(context);
        latitudeInput.setHint(R.string.near_me_manual_latitude);
        latitudeInput.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        latitudeInput.setSingleLine(true);

        final EditText longitudeInput = new EditText(context);
        longitudeInput.setHint(R.string.near_me_manual_longitude);
        longitudeInput.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        longitudeInput.setSingleLine(true);

        inputs.addView(latitudeInput);
        inputs.addView(longitudeInput);

        final AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.near_me_manual_title)
                .setMessage(R.string.near_me_manual_message)
                .setView(inputs)
                .setPositiveButton(R.string.near_me_manual_positive, (d, which) -> {
                })
                .setNegativeButton(R.string.near_me_manual_negative, (d, which) ->
                        showError(getString(R.string.near_me_no_position_given)))
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Double typedLatitude = parseCoordinate(latitudeInput.getText().toString());
            Double typedLongitude = parseCoordinate(longitudeInput.getText().toString());

            if (typedLatitude == null || typedLongitude == null
                    || !GeoUtils.isValidCoordinate(typedLatitude, typedLongitude)) {
                latitudeInput.setError(getString(R.string.near_me_manual_invalid));
                longitudeInput.setError(getString(R.string.near_me_manual_invalid));
                return;
            }

            dialog.dismiss();
            setPosition(typedLatitude, typedLongitude);
            loadStations();
        }));

        dialog.show();
    }

    /**
     * @return the number of the text or null when the text is no number
     */
    @Nullable
    private static Double parseCoordinate(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim().replace(',', '.');
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Double.valueOf(trimmed);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void showLoading() {
        progressLoading.setVisibility(View.VISIBLE);
        textViewEmpty.setVisibility(View.GONE);
        layoutError.setVisibility(View.GONE);
    }

    private void showEmpty() {
        progressLoading.setVisibility(View.GONE);
        textViewEmpty.setVisibility(View.VISIBLE);
        layoutError.setVisibility(View.GONE);
    }

    private void showStations() {
        progressLoading.setVisibility(View.GONE);
        textViewEmpty.setVisibility(View.GONE);
        layoutError.setVisibility(View.GONE);
    }

    private void showError(String message) {
        progressLoading.setVisibility(View.GONE);
        textViewEmpty.setVisibility(View.GONE);
        layoutError.setVisibility(View.VISIBLE);
        textViewError.setText(message);
    }

    /**
     * Shows a short message about what happened.
     */
    private void showMessage(String message) {
        if (BuildConfig.DEBUG) {
            AppLog.d(TAG, message);
        }
        if (!isAdded() || !viewCreated) {
            return;
        }
        Toast toast = Toast.makeText(getContext(), message, Toast.LENGTH_LONG);
        toast.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        viewCreated = false;
        if (positionTask != null) {
            positionTask.cancel(true);
            positionTask = null;
        }
        if (downloadTask != null) {
            downloadTask.cancel(true);
            downloadTask = null;
        }
        if (recyclerViewStations != null) {
            recyclerViewStations.setAdapter(null);
        }
    }

    /**
     * The list of the stations around the position of the user.
     */
    private static class NearMeStationAdapter
            extends RecyclerView.Adapter<NearMeStationAdapter.StationViewHolder> {

        interface StationClickListener {
            void onStationClick(DataRadioStation station);
        }

        private final List<DataRadioStation> stations = new ArrayList<>();
        private final StationClickListener clickListener;
        private final Drawable stationImagePlaceholder;

        private double latitude = Double.NaN;
        private double longitude = Double.NaN;

        NearMeStationAdapter(Context context, StationClickListener clickListener) {
            this.clickListener = clickListener;
            this.stationImagePlaceholder = AppCompatResources.getDrawable(context, R.drawable.ic_photo_24dp);
        }

        /**
         * Shows the given stations, which are sorted by their distance already.
         */
        void setStations(List<DataRadioStation> newStations, double newLatitude, double newLongitude) {
            stations.clear();
            stations.addAll(newStations);
            latitude = newLatitude;
            longitude = newLongitude;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public StationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.list_item_near_me_station, parent, false);
            return new StationViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull StationViewHolder holder, int position) {
            DataRadioStation station = stations.get(position);
            Context context = holder.itemView.getContext();

            holder.textViewTitle.setText(station.Name);

            String country = station.Country;
            if (TextUtils.isEmpty(country)) {
                country = context.getString(R.string.near_me_unknown_country);
            }
            holder.textViewCountry.setText(country);
            showCountryFlag(context, holder, station.CountryCode);

            double distance = GeoUtils.distanceKm(latitude, longitude, station.latitude, station.longitude);
            if (Double.isNaN(distance)) {
                holder.textViewDistance.setText(R.string.near_me_distance_unknown);
            } else {
                holder.textViewDistance.setText(context.getString(R.string.near_me_distance_km,
                        String.format(Locale.getDefault(), "%.1f", distance)));
            }

            holder.imageViewIcon.setImageDrawable(stationImagePlaceholder);
            if (station.hasIcon()) {
                PlayerServiceUtil.getStationIcon(holder.imageViewIcon, station.IconUrl);
            }
        }

        /**
         * Puts the flag of the country in front of the name of the country.
         */
        private void showCountryFlag(Context context, StationViewHolder holder, String countryCode) {
            Drawable flag = CountryFlagsLoader.getInstance().getFlag(context, countryCode);
            if (flag == null || flag.getMinimumHeight() <= 0) {
                holder.textViewCountry.setCompoundDrawablesRelative(null, null, null, null);
                return;
            }

            float ratio = flag.getMinimumWidth() / (float) flag.getMinimumHeight();
            float textHeight = holder.textViewCountry.getTextSize();
            flag.setBounds(0, 0, (int) (ratio * textHeight), (int) textHeight);
            holder.textViewCountry.setCompoundDrawablesRelative(flag, null, null, null);
        }

        @Override
        public int getItemCount() {
            return stations.size();
        }

        class StationViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {

            ImageView imageViewIcon;
            TextView textViewTitle;
            TextView textViewCountry;
            TextView textViewDistance;

            StationViewHolder(@NonNull View itemView) {
                super(itemView);

                imageViewIcon = itemView.findViewById(R.id.imageViewIcon);
                textViewTitle = itemView.findViewById(R.id.textViewTitle);
                textViewCountry = itemView.findViewById(R.id.textViewCountry);
                textViewDistance = itemView.findViewById(R.id.textViewDistance);

                itemView.setOnClickListener(this);
            }

            @Override
            public void onClick(View view) {
                int position = getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) {
                    return;
                }
                if (clickListener != null) {
                    clickListener.onStationClick(stations.get(position));
                }
            }
        }
    }
}
