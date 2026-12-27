package io.github.johntezali56.feature.sdk;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import io.github.johntezali56.MPManager.R;
import io.github.johntezali56.ui.common.util.BaseDialog;
import io.github.johntezali56.ui.common.util.UiButtons;

/** Asks which SDK to look for in a decompiled folder, then lists where it is. */
public final class SdkFinderDialog {
    private SdkFinderDialog() {}

    /** ByteDance and its Pangle ad SDK. */
    private static final String DEFAULT_TERMS = "com.bytedance, com.ss.android, com.pgl, bytedance, pangle";

    public static void show(AppCompatActivity activity, File folder, Consumer<File> open) {
        Context ctx = BaseDialog.builder(activity).getContext();
        EditText field = new EditText(ctx);
        field.setText(DEFAULT_TERMS);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        BaseDialog.builder(activity).setTitle(R.string.sdk_finder_title)
                .setMessage(R.string.sdk_finder_hint).setView(field)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.sdk_finder_scan, (d, w) ->
                        scan(activity, folder, field.getText().toString(), open))
                .show();
    }

    private static void scan(AppCompatActivity activity, File folder, String terms, Consumer<File> open) {
        Toast.makeText(activity, R.string.sdk_finder_scanning, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            SdkScanner.Report report;
            try {
                report = SdkScanner.scan(folder, terms);
            } catch (Exception e) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        String.valueOf(e.getMessage()), Toast.LENGTH_LONG).show());
                return;
            }
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) results(activity, report, open);
            });
        }, "sdk-finder").start();
    }

    private static void results(AppCompatActivity activity, SdkScanner.Report report, Consumer<File> open) {
        List<String> rows = new ArrayList<>();
        List<File> targets = new ArrayList<>();
        if (report.smaliScanned == 0) add(rows, targets, activity.getString(R.string.sdk_finder_no_smali), null);
        section(activity, rows, targets, R.string.sdk_finder_callers, report.callers);
        section(activity, rows, targets, R.string.sdk_finder_manifest, report.manifest);
        section(activity, rows, targets, R.string.sdk_finder_strings, report.strings);
        add(rows, targets, activity.getString(R.string.sdk_finder_folders, report.folders.size()), null);
        for (Map.Entry<String, Integer> entry : report.folders.entrySet()) {
            add(rows, targets, entry.getKey() + "  (" + entry.getValue() + ")", null);
        }
        add(rows, targets, activity.getString(R.string.sdk_finder_files, report.files.size()), null);
        for (String path : report.files) add(rows, targets, path, null);
        if (report.cut) add(rows, targets, activity.getString(R.string.sdk_finder_cut, SdkScanner.MAX_HITS), null);

        Context ctx = BaseDialog.builder(activity).getContext();
        ListView list = new ListView(ctx);
        int pad = UiButtons.dp(ctx, 16);
        list.setAdapter(new ArrayAdapter<String>(ctx, android.R.layout.simple_list_item_1, rows) {
            @Override
            public View getView(int position, View reused, ViewGroup parent) {
                TextView row = (TextView) super.getView(position, reused, parent);
                row.setTextSize(12);
                row.setPadding(pad, pad / 3, pad, pad / 3);
                return row;
            }
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            File target = targets.get(position);
            if (target != null) open.accept(target);
        });
        AlertDialog dialog = BaseDialog.builder(activity).setTitle(R.string.sdk_finder_title).setView(list)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(android.R.string.copy, null)
                .create();
        dialog.show();
        // Copy keeps the list open.
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("sdk", String.join("\n", rows)));
        });
    }

    private static void section(Context context, List<String> rows, List<File> targets, int title,
                                List<SdkScanner.Hit> hits) {
        add(rows, targets, context.getString(title, hits.size()), null);
        for (SdkScanner.Hit hit : hits) {
            add(rows, targets, hit.path + ":" + hit.line + "\n" + hit.text, hit.file);
        }
    }

    private static void add(List<String> rows, List<File> targets, String text, File target) {
        rows.add(text);
        targets.add(target);
    }
}
