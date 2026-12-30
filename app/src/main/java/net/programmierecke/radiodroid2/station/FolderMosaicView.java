package net.programmierecke.radiodroid2.station;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.imageview.ShapeableImageView;

/**
 * The cover mosaic of a folder tile.
 *
 * <p>One cover fills the tile, two covers stand beside each other, three
 * covers use a large left half and two right quarters, and four covers use a
 * regular two by two mosaic.</p>
 */
public class FolderMosaicView extends FrameLayout {

    private final ImageView[] images = new ImageView[4];
    private int artworkCount;

    public FolderMosaicView(@NonNull Context context) {
        this(context, null);
    }

    public FolderMosaicView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public FolderMosaicView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        for (int i = 0; i < images.length; i++) {
            ShapeableImageView image = new ShapeableImageView(context);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setVisibility(View.GONE);
            images[i] = image;
            addView(image, new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }
    }

    /** The image view of one mosaic cell, for the image loader. */
    @NonNull
    public ImageView imageView(int index) {
        return images[index];
    }

    /** Chooses how the mosaic cells are arranged. */
    public void setArtworkCount(int count) {
        int clamped = Math.max(0, Math.min(images.length, count));
        if (clamped == artworkCount) {
            return;
        }
        artworkCount = clamped;
        for (int i = 0; i < images.length; i++) {
            images[i].setVisibility(i < artworkCount ? View.VISIBLE : View.GONE);
        }
        requestLayout();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);

        int width = right - left;
        int height = bottom - top;
        int halfWidth = width / 2;
        int halfHeight = height / 2;

        if (artworkCount == 1) {
            layoutCell(0, 0, 0, width, height);
        } else if (artworkCount == 2) {
            layoutCell(0, 0, 0, halfWidth, height);
            layoutCell(1, halfWidth, 0, width, height);
        } else if (artworkCount == 3) {
            layoutCell(0, 0, 0, halfWidth, height);
            layoutCell(1, halfWidth, 0, width, halfHeight);
            layoutCell(2, halfWidth, halfHeight, width, height);
        } else if (artworkCount == 4) {
            layoutCell(0, 0, 0, halfWidth, halfHeight);
            layoutCell(1, halfWidth, 0, width, halfHeight);
            layoutCell(2, 0, halfHeight, halfWidth, height);
            layoutCell(3, halfWidth, halfHeight, width, height);
        }
    }

    private void layoutCell(int index, int left, int top, int right, int bottom) {
        images[index].layout(left, top, right, bottom);
    }
}
