package net.programmierecke.radiodroid2.importing;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The list of the stations that can be imported.
 *
 * <p>Every row has a check box, so the user can pick the stations that
 * should be imported.</p>
 */
public class ImportStationAdapter extends RecyclerView.Adapter<ImportStationAdapter.StationViewHolder> {

    /** Called when the user picks or unpicks a station. */
    public interface SelectionListener {
        void onSelectionChanged(@NonNull List<ImportStation> selectedStations, int selectedCount, int totalCount);
    }

    private final List<ImportStation> stations = new ArrayList<>();
    private final SelectionListener listener;

    public ImportStationAdapter(@NonNull SelectionListener listener) {
        this.listener = listener;
    }

    /** Replaces the list of the stations. */
    public void setStations(@NonNull List<ImportStation> newStations) {
        stations.clear();
        stations.addAll(newStations);
        notifyDataSetChanged();
        notifySelectionChanged();
    }

    /** The stations that are currently shown. */
    @NonNull
    public List<ImportStation> getStations() {
        return stations;
    }

    /** The stations that the user picked. */
    @NonNull
    public List<ImportStation> getSelectedStations() {
        List<ImportStation> selected = new ArrayList<>();
        for (ImportStation station : stations) {
            if (station.selected) {
                selected.add(station);
            }
        }
        return selected;
    }

    /** Picks every station that is shown. */
    public void selectAll() {
        for (ImportStation station : stations) {
            station.selected = true;
        }
        notifyDataSetChanged();
        notifySelectionChanged();
    }

    /** Un-picks every station that is shown. */
    public void selectNone() {
        for (ImportStation station : stations) {
            station.selected = false;
        }
        notifyDataSetChanged();
        notifySelectionChanged();
    }

    private void notifySelectionChanged() {
        listener.onSelectionChanged(getSelectedStations(), countSelected(), stations.size());
    }

    private int countSelected() {
        int count = 0;
        for (ImportStation station : stations) {
            if (station.selected) {
                count++;
            }
        }
        return count;
    }

    @NonNull
    @Override
    public StationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.list_item_import_station, parent, false);
        return new StationViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull StationViewHolder holder, int position) {
        ImportStation station = stations.get(position);
        Context context = holder.itemView.getContext();

        holder.title.setText(station.getDisplayName());

        String details = station.getDetails();
        holder.details.setText(details);
        holder.details.setVisibility(details.isEmpty() ? View.GONE : View.VISIBLE);

        holder.url.setText(net.programmierecke.radiodroid2.logging.LogRedactor.redact(station.streamUrl));

        if (station.logoUrl != null && !station.logoUrl.isEmpty()) {
            ImageLoader.loadStationIcon(context, station.logoUrl, holder.icon);
        } else {
            holder.icon.setImageResource(R.drawable.ic_launcher);
        }

        // The listener of the check box is removed first, so that the
        // recycling of the row does not change the selection of another
        // station.
        holder.checkBox.setOnCheckedChangeListener(null);
        holder.checkBox.setChecked(station.selected);
        holder.checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            int index = holder.getBindingAdapterPosition();
            if (index == RecyclerView.NO_POSITION) {
                return;
            }
            stations.get(index).selected = isChecked;
            notifySelectionChanged();
        });

        holder.itemView.setOnClickListener(v -> {
            int index = holder.getBindingAdapterPosition();
            if (index == RecyclerView.NO_POSITION) {
                return;
            }
            ImportStation item = stations.get(index);
            item.selected = !item.selected;
            holder.checkBox.setChecked(item.selected);
            notifySelectionChanged();
        });
    }

    @Override
    public int getItemCount() {
        return stations.size();
    }

    /** The row of one station. */
    static class StationViewHolder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView title;
        final TextView details;
        final TextView url;
        final CheckBox checkBox;

        StationViewHolder(@NonNull View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.importStationIcon);
            title = itemView.findViewById(R.id.importStationTitle);
            details = itemView.findViewById(R.id.importStationDetails);
            url = itemView.findViewById(R.id.importStationUrl);
            checkBox = itemView.findViewById(R.id.importStationCheckBox);
        }
    }

    /**
     * A short description of the list, for the summary of the screen.
     */
    @NonNull
    public String getSummary(@NonNull Context context) {
        return String.format(Locale.getDefault(), "%d / %d", countSelected(), stations.size());
    }
}
