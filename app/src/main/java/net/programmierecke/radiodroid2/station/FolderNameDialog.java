package net.programmierecke.radiodroid2.station;

import android.content.Context;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import net.programmierecke.radiodroid2.R;

public final class FolderNameDialog {
    public interface Listener {
        void onName(String name);
    }

    private FolderNameDialog() {
    }

    public static void show(Context context, @Nullable String currentName, Listener listener) {
        boolean rename = currentName != null;
        LinearLayout content = new LinearLayout(context);
        int padding = Math.round(24 * context.getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding / 2, padding, 0);
        TextInputLayout field = new TextInputLayout(context);
        field.setHint(context.getString(R.string.folders_name_hint));
        content.addView(field, new LinearLayout.LayoutParams(-1, -2));
        TextInputEditText input = new TextInputEditText(field.getContext());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(currentName);
        input.setSelectAllOnFocus(true);
        field.addView(input);

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(rename ? R.string.folders_rename_title : R.string.folders_create_title)
                .setView(content)
                .setPositiveButton(rename ? R.string.folders_rename : R.string.folders_create, null)
                .setNegativeButton(R.string.folders_cancel, null)
                .create();
        dialog.setOnShowListener(shown -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String name = input.getText() == null ? "" : input.getText().toString().trim();
                if (name.isEmpty()) {
                    field.setError(context.getString(R.string.folders_name_empty));
                    return;
                }
                listener.onName(name);
                dialog.dismiss();
            });
        });
        input.requestFocus();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dialog.show();
    }
}
