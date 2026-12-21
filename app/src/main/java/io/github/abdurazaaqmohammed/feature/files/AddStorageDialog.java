package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.content.Intent;
import android.content.res.TypedArray;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.DocumentsBrowserActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * "Add storage": one place to link an external folder (system picker) or a
 * remote server (SMB, FTP, SFTP, WebDAV). It only routes to the screens that
 * already exist; saved connections then appear in the sidebar as before.
 */
public final class AddStorageDialog {
    private AddStorageDialog() {}

    public static void show(@NonNull MainActivity activity) {
        AlertDialog[] holder = new AlertDialog[1];
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();

        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(ctx, 8);
        list.setPadding(pad, pad, pad, pad);

        addRow(ctx, list, R.drawable.ic_side_internal_storage, R.string.add_storage_saf,
                R.string.add_storage_saf_sub, () -> {
                    dismiss(holder);
                    activity.startActivity(new Intent(activity, DocumentsBrowserActivity.class));
                });
        addRow(ctx, list, R.drawable.ic_side_connections, R.string.add_storage_smb,
                R.string.add_storage_smb_sub, () -> network(activity, holder, "smb"));
        addRow(ctx, list, R.drawable.ic_side_connections, R.string.add_storage_ftp,
                R.string.add_storage_ftp_sub, () -> network(activity, holder, "ftp"));
        addRow(ctx, list, R.drawable.ic_side_connections, R.string.add_storage_sftp,
                R.string.add_storage_sftp_sub, () -> network(activity, holder, "sftp"));
        addRow(ctx, list, R.drawable.ic_side_connections, R.string.add_storage_webdav,
                R.string.add_storage_webdav_sub, () -> network(activity, holder, "webdav"));

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.add_storage_title)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null);
        holder[0] = builder.create();
        holder[0].show();
    }

    private static void network(MainActivity activity, AlertDialog[] holder, String protocol) {
        dismiss(holder);
        activity.getNetwork().showConnectionDialog(protocol);
    }

    private static void dismiss(AlertDialog[] holder) {
        if (holder[0] != null) holder[0].dismiss();
    }

    private static void addRow(Context ctx, LinearLayout parent, @DrawableRes int icon,
                               @StringRes int title, @StringRes int subtitle, Runnable onClick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiButtons.dp(ctx, 16);
        int padV = UiButtons.dp(ctx, 12);
        row.setPadding(padH, padV, padH, padV);
        row.setMinimumHeight(UiButtons.dp(ctx, 64));
        row.setClickable(true);
        row.setFocusable(true);
        TypedArray ta = ctx.obtainStyledAttributes(new int[]{android.R.attr.selectableItemBackground});
        try {
            row.setBackground(ta.getDrawable(0));
        } finally {
            ta.recycle();
        }

        ImageView image = new ImageView(ctx);
        image.setImageResource(icon);
        int size = UiButtons.dp(ctx, 32);
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(size, size);
        imageParams.setMarginEnd(UiButtons.dp(ctx, 16));
        row.addView(image, imageParams);

        LinearLayout text = new LinearLayout(ctx);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = new TextView(ctx);
        titleView.setText(title);
        titleView.setTextSize(16);
        titleView.setTypeface(titleView.getTypeface(), Typeface.BOLD);
        titleView.setTextColor(color(ctx, com.google.android.material.R.attr.colorOnSurface));
        AppFont.applyTo(titleView);
        TextView subView = new TextView(ctx);
        subView.setText(subtitle);
        subView.setTextSize(13);
        subView.setTextColor(color(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(subView);
        text.addView(titleView);
        text.addView(subView);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener((View v) -> onClick.run());
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static int color(Context ctx, int attr) {
        TypedArray ta = ctx.obtainStyledAttributes(new int[]{attr});
        try {
            return ta.getColor(0, 0xFF888888);
        } finally {
            ta.recycle();
        }
    }
}
