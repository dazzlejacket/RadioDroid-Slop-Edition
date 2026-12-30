package net.programmierecke.radiodroid2.station;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The large folder tiles of the favourites screen.
 *
 * <p>The first tile creates a folder. The tiles behind it are the folders of
 * the level that is open right now; they do not form an indented tree, so the
 * screen reads like a collection rather than like a management console.</p>
 */
public class FavoriteFolderTileAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_CREATE = 7201;
    private static final int VIEW_TYPE_FOLDER = 7202;
    private static final int VIEW_TYPE_SPACER = 7203;

    public interface FolderTileListener {
        void onCreateFolder();

        void onFolderClick(@NonNull FolderTreeBuilder.Node node);

        void onFolderLongClick(@NonNull FolderTreeBuilder.Node node, @NonNull View anchor);
    }

    private final Context context;
    private final List<FolderTreeBuilder.Node> folders = new ArrayList<>();
    private Map<String, FolderTilePlanner.Summary> tiles = Collections.emptyMap();
    private FolderTileListener listener;
    private int folderColumns = 2;
    private boolean showCreateTile = true;

    public FavoriteFolderTileAdapter(@NonNull Context context) {
        this.context = context.getApplicationContext();
    }

    public void setFolderTileListener(@NonNull FolderTileListener listener) {
        this.listener = listener;
    }

    /** The number of tile columns of the grid, used to finish the last row. */
    public void setFolderColumns(int folderColumns) {
        this.folderColumns = Math.max(1, folderColumns);
    }

    /** Whether the first tile offers the creation of a folder. */
    public void setShowCreateTile(boolean showCreateTile) {
        this.showCreateTile = showCreateTile;
    }

    public void updateList(@NonNull List<FolderTreeBuilder.Node> newFolders,
                           @NonNull Map<String, FolderTilePlanner.Summary> newTiles) {
        folders.clear();
        folders.addAll(newFolders);
        tiles = newTiles;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        if (showCreateTile && position == 0) {
            return VIEW_TYPE_CREATE;
        }
        return position < folderTileCount() ? VIEW_TYPE_FOLDER : VIEW_TYPE_SPACER;
    }

    @Override
    public int getItemCount() {
        int tileCount = folderTileCount();
        return tileCount + FavoriteGridPlan.fillerCount(tileCount, folderColumns);
    }

    private int folderTileCount() {
        return folders.size() + (showCreateTile ? 1 : 0);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_CREATE) {
            return new CreateViewHolder(inflater.inflate(R.layout.list_item_folder_create, parent, false));
        }
        if (viewType == VIEW_TYPE_SPACER) {
            return new RecyclerView.ViewHolder(inflater.inflate(R.layout.list_item_folder_spacer, parent, false)) {
            };
        }
        return new FolderViewHolder(inflater.inflate(R.layout.list_item_folder_tile, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof CreateViewHolder) {
            bindCreate((CreateViewHolder) holder);
        } else if (holder instanceof FolderViewHolder) {
            bindFolder((FolderViewHolder) holder, position);
        }
    }

    private void bindCreate(@NonNull CreateViewHolder holder) {
        holder.itemView.setContentDescription(context.getString(R.string.folders_create_title));
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onCreateFolder();
            }
        });
    }

    private void bindFolder(@NonNull final FolderViewHolder holder, int position) {
        final FolderTreeBuilder.Node node = folders.get(position - (showCreateTile ? 1 : 0));
        final FolderTilePlanner.Summary tile = tiles.get(node.getId());
        final int stationCount = tile == null ? 0 : tile.stationCount;

        holder.name.setText(node.getName());
        holder.count.setText(context.getResources().getQuantityString(
                R.plurals.folders_station_count, stationCount, stationCount));

        List<String> artwork = tile == null ? Collections.emptyList() : tile.artworkUrls;
        int artworkCount = Utils.shouldLoadIcons(context) ? Math.min(4, artwork.size()) : 0;
        holder.mosaic.setArtworkCount(artworkCount);
        holder.fallback.setVisibility(artworkCount == 0 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 4; i++) {
            ImageView image = holder.mosaic.imageView(i);
            if (i < artworkCount) {
                Glide.with(image)
                        .load(artwork.get(i))
                        .centerCrop()
                        .placeholder(R.drawable.artwork_radio_fallback)
                        .error(R.drawable.artwork_radio_fallback)
                        .into(image);
            } else {
                Glide.with(image).clear(image);
                image.setImageDrawable(null);
            }
        }

        String countText = context.getResources().getQuantityString(
                R.plurals.folders_station_count, stationCount, stationCount);
        holder.itemView.setContentDescription(node.getName() + ", " + countText);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onFolderClick(node);
            }
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (listener == null) {
                return false;
            }
            listener.onFolderLongClick(node, v);
            return true;
        });
    }

    static class CreateViewHolder extends RecyclerView.ViewHolder {
        CreateViewHolder(@NonNull View itemView) {
            super(itemView);
        }
    }

    static class FolderViewHolder extends RecyclerView.ViewHolder {
        final FolderMosaicView mosaic;
        final ImageView fallback;
        final TextView name;
        final TextView count;

        FolderViewHolder(@NonNull View itemView) {
            super(itemView);
            mosaic = itemView.findViewById(R.id.viewFolderMosaic);
            fallback = itemView.findViewById(R.id.imageViewFolderFallback);
            name = itemView.findViewById(R.id.textViewFolderTileName);
            count = itemView.findViewById(R.id.textViewFolderTileCount);
        }
    }
}
