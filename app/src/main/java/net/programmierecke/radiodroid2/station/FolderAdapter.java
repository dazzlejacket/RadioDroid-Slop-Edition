package net.programmierecke.radiodroid2.station;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;

import java.util.ArrayList;
import java.util.List;

/**
 * The list of the folders that group the favourites.
 *
 * <p>The rows of the tree are indented by their depth, so that the child of
 * a folder is shown below its parent. The arrow of a row expands the folder
 * and collapses it again, the row itself opens the folder.</p>
 */
public class FolderAdapter extends RecyclerView.Adapter<FolderAdapter.FolderViewHolder> {

    public interface FolderActionsListener {

        /** The folder was tapped. */
        void onFolderClick(@NonNull FolderTreeBuilder.Node node, int position);

        /** The arrow of the folder was tapped. */
        void onFolderToggle(@NonNull FolderTreeBuilder.Node node, int position);

        /** The button of the folder was tapped. */
        void onFolderMore(@NonNull FolderTreeBuilder.Node node, int position, @NonNull View anchor);

        /** The folder was long pressed. */
        void onFolderLongClick(@NonNull FolderTreeBuilder.Node node, int position, @NonNull View anchor);
    }

    /** The indent of one level of the tree, in density independent pixels. */
    private static final float INDENT_DP = 20;

    /** The padding of a row without the indent of the tree. */
    private static final float BASE_PADDING_DP = 4;

    private final Context context;
    private final int indentPixels;
    private final int basePaddingPixels;

    private final List<FolderTreeBuilder.Row> rows = new ArrayList<>();

    private FolderActionsListener listener;

    public FolderAdapter(@NonNull Context context) {
        this.context = context.getApplicationContext();

        float density = this.context.getResources().getDisplayMetrics().density;
        this.indentPixels = Math.round(INDENT_DP * density);
        this.basePaddingPixels = Math.round(BASE_PADDING_DP * density);
    }

    /** Sets the listener that is told about the taps on the rows. */
    public void setFolderActionsListener(@NonNull FolderActionsListener listener) {
        this.listener = listener;
    }

    /**
     * Shows the given rows of the tree.
     */
    public void updateList(@NonNull List<FolderTreeBuilder.Row> newRows) {
        rows.clear();
        rows.addAll(newRows);
        notifyDataSetChanged();
    }

    /** The row at the given position. */
    @NonNull
    public FolderTreeBuilder.Row getRow(int position) {
        return rows.get(position);
    }

    @NonNull
    @Override
    public FolderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        View view = inflater.inflate(R.layout.list_item_folder, parent, false);

        return new FolderViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final FolderViewHolder holder, int position) {
        final FolderTreeBuilder.Row row = rows.get(position);
        final FolderTreeBuilder.Node node = row.getNode();

        holder.textViewName.setText(node.getName());

        int padding = basePaddingPixels + row.getDepth() * indentPixels;
        holder.layoutRow.setPaddingRelative(padding, holder.layoutRow.getPaddingTop(),
                holder.layoutRow.getPaddingEnd(), holder.layoutRow.getPaddingBottom());

        if (node.hasChildren()) {
            holder.buttonExpand.setVisibility(View.VISIBLE);
            holder.buttonExpand.setImageResource(node.isExpanded()
                    ? R.drawable.ic_expand_less_black_24dp
                    : R.drawable.ic_expand_more_black_24dp);
            holder.buttonExpand.setContentDescription(context.getString(
                    node.isExpanded() ? R.string.folders_collapse : R.string.folders_expand));
            holder.buttonExpand.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (listener != null) {
                        listener.onFolderToggle(node, holder.getAdapterPosition());
                    }
                }
            });
        } else {
            holder.buttonExpand.setVisibility(View.INVISIBLE);
            holder.buttonExpand.setOnClickListener(null);
        }

        holder.buttonMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (listener != null) {
                    listener.onFolderMore(node, holder.getAdapterPosition(), view);
                }
            }
        });

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (listener != null) {
                    listener.onFolderClick(node, holder.getAdapterPosition());
                }
            }
        });

        holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                if (listener == null) {
                    return false;
                }
                listener.onFolderLongClick(node, holder.getAdapterPosition(), view);
                return true;
            }
        });
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class FolderViewHolder extends RecyclerView.ViewHolder {

        final View layoutRow;
        final ImageButton buttonExpand;
        final ImageView imageViewFolder;
        final TextView textViewName;
        final ImageButton buttonMore;

        FolderViewHolder(@NonNull View itemView) {
            super(itemView);

            layoutRow = itemView.findViewById(R.id.layoutFolderRow);
            buttonExpand = itemView.findViewById(R.id.buttonExpandFolder);
            imageViewFolder = itemView.findViewById(R.id.imageViewFolder);
            textViewName = itemView.findViewById(R.id.textViewFolderName);
            buttonMore = itemView.findViewById(R.id.buttonMoreFolder);
        }
    }
}
