package io.github.johntezali56.util.misc;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.johntezali56.MPManager.R;
import io.github.johntezali56.feature.apk.InstallUtil;
import io.github.johntezali56.ui.main.LauncherIcons;
import io.noties.markwon.Markwon;

/** The update card: release notes, then download progress and install without leaving the app. */
final class UpdateDialog {
    private UpdateDialog() {}

    static void show(AppCompatActivity activity, String installed, String version, String title,
                     String notes, String tag, String apkName, String apkUrl, String digest,
                     Runnable onDismiss) {
        AppCompatDialog dialog = new AppCompatDialog(activity);
        dialog.supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
        Context ctx = dialog.getContext();
        int primary = MaterialColors.getColor(activity,
                androidx.appcompat.R.attr.colorPrimary, 0xFF00C853);
        int onPrimary = MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF);
        int surface = MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorSurface, 0xFF1B1B20);
        int text = MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorOnSurface, 0xFFFFFFFF);
        int muted = MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFB0B0B8);

        LinearLayout card = column(ctx);
        card.setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 12));
        GradientDrawable background = new GradientDrawable();
        background.setColor(surface);
        background.setCornerRadius(dp(ctx, 24));
        background.setStroke(dp(ctx, 1), (muted & 0x00FFFFFF) | 0x40000000);
        card.setBackground(background);

        LinearLayout header = new LinearLayout(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(ctx);
        icon.setImageResource(LauncherIcons.currentIconRes(activity));
        header.addView(icon, new LinearLayout.LayoutParams(dp(ctx, 52), dp(ctx, 52)));
        LinearLayout heading = column(ctx);
        heading.setPadding(dp(ctx, 14), 0, 0, 0);
        heading.addView(label(ctx, ctx.getString(R.string.update_available), 19, text, true));
        heading.addView(label(ctx, ctx.getString(R.string.update_version_change, installed, version),
                13, primary, true));
        header.addView(heading);
        card.addView(header);

        TextView name = label(ctx, title == null || title.isEmpty() ? apkName : title, 15, text, true);
        name.setPadding(0, dp(ctx, 16), 0, dp(ctx, 8));
        card.addView(name);

        if (notes != null && !notes.trim().isEmpty()) {
            TextView body = label(ctx, "", 14, muted, false);
            Markwon.create(activity).setMarkdown(body, notes);
            // Long notes scroll; short ones take only the room they need.
            ScrollView scroll = new ScrollView(ctx) {
                @Override
                protected void onMeasure(int width, int height) {
                    int max = getResources().getDisplayMetrics().heightPixels / 4;
                    super.onMeasure(width, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
                }
            };
            scroll.addView(body);
            card.addView(scroll);
        }

        LinearProgressIndicator bar = new LinearProgressIndicator(ctx);
        bar.setMax(100);
        bar.setIndicatorColor(primary);
        bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, -2);
        barParams.topMargin = dp(ctx, 16);
        card.addView(bar, barParams);
        TextView status = label(ctx, "", 13, text, false);
        status.setPadding(0, dp(ctx, 8), 0, 0);
        status.setVisibility(View.GONE);
        card.addView(status);

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setPadding(0, dp(ctx, 14), 0, 0);
        MaterialButton later = button(ctx, R.string.update_later, (muted & 0x00FFFFFF) | 0x26000000, text);
        MaterialButton update = button(ctx, R.string.update_now, primary, onPrimary);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, dp(ctx, 52), 1f);
        left.setMarginEnd(dp(ctx, 10));
        buttons.addView(later, left);
        buttons.addView(update, new LinearLayout.LayoutParams(0, dp(ctx, 52), 1.3f));
        card.addView(buttons);

        TextView github = label(ctx, ctx.getString(R.string.update_view_on_github), 13, muted, false);
        github.setGravity(Gravity.CENTER);
        github.setPadding(0, dp(ctx, 12), 0, dp(ctx, 4));
        github.setOnClickListener(v -> activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://github.com/johntezali56/Managermp/releases/tag/" + tag))));
        card.addView(github);

        AtomicBoolean cancelled = new AtomicBoolean();
        File target = new File(new File(activity.getCacheDir(), "updates"), new File(apkName).getName());
        boolean[] ready = {false};
        update.setOnClickListener(v -> {
            if (ready[0]) {
                install(activity, target, status);
                return;
            }
            update.setEnabled(false);
            update.setText(R.string.update_downloading);
            bar.setProgressCompat(0, false);
            bar.setVisibility(View.VISIBLE);
            status.setText(R.string.update_downloading);
            status.setVisibility(View.VISIBLE);
            dialog.setCancelable(false);
            Handler main = new Handler(Looper.getMainLooper());
            new Thread(() -> {
                String failure = null;
                try {
                    download(apkUrl, target, digest, cancelled, (done, total) -> main.post(() -> {
                        int percent = (int) (done * 100 / total);
                        bar.setProgressCompat(percent, true);
                        status.setText(activity.getString(R.string.update_progress, percent,
                                done / 1048576f, total / 1048576f));
                    }));
                } catch (Exception e) {
                    failure = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                }
                String problem = failure;
                main.post(() -> {
                    if (cancelled.get() || activity.isFinishing() || activity.isDestroyed()) return;
                    dialog.setCancelable(true);
                    update.setEnabled(true);
                    if (problem != null) {
                        bar.setVisibility(View.GONE);
                        status.setText(activity.getString(R.string.update_failed, problem));
                        update.setText(R.string.update_retry);
                        return;
                    }
                    ready[0] = true;
                    bar.setProgressCompat(100, true);
                    status.setText(R.string.update_ready);
                    update.setText(R.string.install);
                    install(activity, target, status);
                });
            }, "update-download").start();
        });
        later.setOnClickListener(v -> dialog.dismiss());

        dialog.setContentView(card);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> {
            cancelled.set(true);
            onDismiss.run();
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            int screen = activity.getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(screen - dp(ctx, 40), dp(ctx, 460)), -2);
        }
    }

    /** The phone's own installer: it asks the user and survives the app being replaced. */
    private static void install(AppCompatActivity activity, File apk, TextView status) {
        try {
            InstallUtil.installApk(activity, apk);
        } catch (Exception e) {
            status.setText(String.valueOf(e.getMessage()));
        }
    }

    private interface Progress {
        void at(long done, long total);
    }

    private static void download(String url, File target, String digest, AtomicBoolean cancelled,
                                 Progress progress) throws Exception {
        File folder = target.getParentFile();
        if (folder != null && !folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("cannot create " + folder);
        }
        File part = new File(target.getPath() + ".part");
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        try {
            int code = connection.getResponseCode();
            if (code != 200) throw new IOException("server answered " + code);
            long total = connection.getContentLengthLong();
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            long done = 0;
            int shown = -1;
            try (InputStream in = connection.getInputStream();
                 OutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[64 * 1024];
                for (int n; (n = in.read(buffer)) != -1; ) {
                    if (cancelled.get()) throw new IOException("cancelled");
                    out.write(buffer, 0, n);
                    sha.update(buffer, 0, n);
                    done += n;
                    int percent = total > 0 ? (int) (done * 100 / total) : 0;
                    if (total > 0 && percent != shown) {
                        shown = percent;
                        progress.at(done, total);
                    }
                }
            }
            if (total > 0 && done != total) throw new IOException("the file arrived incomplete");
            if (digest != null && digest.startsWith("sha256:")) {
                StringBuilder hex = new StringBuilder();
                for (byte b : sha.digest()) hex.append(String.format("%02x", b));
                if (!digest.substring(7).equalsIgnoreCase(hex.toString())) {
                    throw new IOException("the file does not match the release checksum");
                }
            }
            if (target.exists() && !target.delete()) throw new IOException("cannot replace old file");
            if (!part.renameTo(target)) throw new IOException("cannot save the file");
        } finally {
            connection.disconnect();
            if (part.exists()) part.delete();
        }
    }

    private static LinearLayout column(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private static TextView label(Context ctx, String value, int sp, int color, boolean bold) {
        TextView view = new TextView(ctx);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private static MaterialButton button(Context ctx, int label, int fill, int textColor) {
        MaterialButton button = new MaterialButton(ctx);
        button.setText(label);
        button.setAllCaps(false);
        button.setBackgroundTintList(ColorStateList.valueOf(fill));
        button.setTextColor(textColor);
        button.setCornerRadius(dp(ctx, 26));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        return button;
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
