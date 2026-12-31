package io.github.johntezali56.feature.apk;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import io.github.johntezali56.MPManager.R;
import io.github.johntezali56.ui.common.base.BaseDialog;
import io.github.johntezali56.ui.common.util.AppFont;
import io.github.johntezali56.ui.common.util.UiButtons;
import io.github.johntezali56.ui.main.ApkManifestEditor;
import io.github.johntezali56.ui.main.ApkToolsHandler;
import io.github.johntezali56.re.apk.frida.FridaGadgetDialog;
import io.github.johntezali56.ui.main.MainActivity;

/**
 * "Apktool" hub (OpenManager parity): one entry point for decompiling an APK to resources and
 * smali, decompiling to Java, rebuilding a decompiled project into an APK, signing and checking
 * signatures. It only picks the target from the folder shown in the active pane and delegates to
 * the handlers the APK menus already use, so there is a single implementation of each action.
 */
public final class ApktoolHub {
    private ApktoolHub() {}

    private enum Action { DECOMPILE, DECOMPILE_JAVA, REBUILD, SIGN, VERIFY, FRIDA_GADGET }

    public static void show(@NonNull MainActivity activity) {
        File folder = activeFolder(activity);
        AlertDialog[] holder = new AlertDialog[1];
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();

        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(ctx, 8);
        list.setPadding(pad, pad, pad, pad);
        addRow(ctx, list, R.string.apktool_hub_decompile, R.string.apktool_hub_decompile_sub,
                () -> run(activity, holder[0], folder, Action.DECOMPILE));
        addRow(ctx, list, R.string.apktool_hub_decompile_java, R.string.apktool_hub_decompile_java_sub,
                () -> run(activity, holder[0], folder, Action.DECOMPILE_JAVA));
        addRow(ctx, list, R.string.apktool_hub_rebuild, R.string.apktool_hub_rebuild_sub,
                () -> run(activity, holder[0], folder, Action.REBUILD));
        addRow(ctx, list, R.string.apktool_hub_sign, R.string.apktool_hub_sign_sub,
                () -> run(activity, holder[0], folder, Action.SIGN));
        addRow(ctx, list, R.string.apktool_hub_verify, R.string.apktool_hub_verify_sub,
                () -> run(activity, holder[0], folder, Action.VERIFY));
        addRow(ctx, list, R.string.frida_gadget, R.string.frida_gadget_desc,
                () -> run(activity, holder[0], folder, Action.FRIDA_GADGET));

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.apktool_hub_title)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null);
        holder[0] = builder.create();
        holder[0].show();
    }

    private static void run(MainActivity activity, AlertDialog hub, File folder, Action action) {
        if (hub != null) hub.dismiss();
        if (folder == null || !MainActivity.isPlainLocalBuildFolder(folder)) {
            Toast.makeText(activity, R.string.apktool_hub_local_only, Toast.LENGTH_LONG).show();
            return;
        }
        if (action == Action.REBUILD) {
            pickProject(activity, folder);
            return;
        }
        List<File> apks = listApks(folder);
        if (apks.isEmpty()) {
            Toast.makeText(activity, R.string.apktool_hub_no_apk, Toast.LENGTH_LONG).show();
            return;
        }
        pick(activity, titleFor(action), apks, apk -> {
            ApkToolsHandler tools = newTools(activity);
            String name = apk.getName();
            switch (action) {
                case DECOMPILE: tools.showDecompileOptionsDialog(apk, name); break;
                case DECOMPILE_JAVA: tools.decompileToJava(apk, name); break;
                case SIGN: tools.batchSignApks(Collections.singletonList(apk)); break;
                case VERIFY: tools.showSignatureHealth(apk); break;
                case FRIDA_GADGET: FridaGadgetDialog.showForApk(activity, apk, name); break;
                default: break;
            }
        });
    }

    /** Rebuild works on the open folder when it is a decompiled project, else on a project inside it. */
    private static void pickProject(MainActivity activity, File folder) {
        String ownType = MainActivity.detectDecompiledApkBuildType(folder.listFiles());
        if (ownType != null) {
            activity.showBuildApkDialog(folder, ownType, true);
            return;
        }
        List<File> projects = new ArrayList<>();
        findProjects(folder, 0, projects);
        if (projects.isEmpty()) {
            Toast.makeText(activity, R.string.apktool_hub_no_project, Toast.LENGTH_LONG).show();
            return;
        }
        sortByName(projects);
        pick(activity, R.string.apktool_hub_pick_project, projects, project ->
                activity.showBuildApkDialog(project,
                        MainActivity.detectDecompiledApkBuildType(project.listFiles()), true));
    }

    private static final int MAX_PROJECT_DEPTH = 3;
    private static final int MAX_PROJECTS = 50;

    /** Looks for decompiled projects up to a few levels below {@code dir}, so the parent of any project works. */
    private static void findProjects(File dir, int depth, List<File> out) {
        if (depth >= MAX_PROJECT_DEPTH || out.size() >= MAX_PROJECTS) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (!child.isDirectory() || child.getName().startsWith(".")) continue;
            if (MainActivity.detectDecompiledApkBuildType(child.listFiles()) != null) {
                out.add(child);
                if (out.size() >= MAX_PROJECTS) return;
            } else {
                findProjects(child, depth + 1, out);
            }
        }
    }

    private interface Picked { void onPicked(File file); }

    private static void pick(MainActivity activity, @StringRes int title, List<File> files, Picked picked) {
        if (files.size() == 1) {
            picked.onPicked(files.get(0));
            return;
        }
        String[] names = new String[files.size()];
        for (int i = 0; i < names.length; i++) names[i] = files.get(i).getName();
        BaseDialog.builder(activity)
                .setTitle(title)
                .setItems(names, (d, which) -> picked.onPicked(files.get(which)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static List<File> listApks(File folder) {
        List<File> apks = new ArrayList<>();
        File[] children = folder.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isFile() && child.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                    apks.add(child);
                }
            }
        }
        sortByName(apks);
        return apks;
    }

    private static void sortByName(List<File> files) {
        Collections.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
    }

    @StringRes
    private static int titleFor(Action action) {
        switch (action) {
            case DECOMPILE_JAVA: return R.string.apktool_hub_pick_java;
            case SIGN: return R.string.apktool_hub_pick_sign;
            case VERIFY: return R.string.apktool_hub_pick_verify;
            case FRIDA_GADGET: return R.string.frida_gadget;
            default: return R.string.apktool_hub_pick_decompile;
        }
    }

    private static ApkToolsHandler newTools(MainActivity activity) {
        ApkManifestEditor manifestEditor = new ApkManifestEditor(
                activity, activity.dialogUtil, activity.uiHelper);
        return new ApkToolsHandler(activity, activity.dialogUtil, activity.uiHelper,
                activity.shownPane() == 1, manifestEditor);
    }

    private static File activeFolder(MainActivity activity) {
        return activity.shownPane() == 1 ? activity.pane1Folder : activity.pane2Folder;
    }

    private static void addRow(Context ctx, LinearLayout parent, @StringRes int title,
                               @StringRes int subtitle, Runnable onClick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiButtons.dp(ctx, 16);
        int padV = UiButtons.dp(ctx, 12);
        row.setPadding(padH, padV, padH, padV);
        row.setMinimumHeight(UiButtons.dp(ctx, 56));
        row.setClickable(true);
        row.setFocusable(true);
        TypedArray ta = ctx.obtainStyledAttributes(new int[]{android.R.attr.selectableItemBackground});
        try {
            row.setBackground(ta.getDrawable(0));
        } finally {
            ta.recycle();
        }

        TextView titleView = new TextView(ctx);
        titleView.setText(title);
        titleView.setTextSize(16);
        titleView.setTypeface(titleView.getTypeface(), Typeface.BOLD);
        titleView.setTextColor(themeColor(ctx, com.google.android.material.R.attr.colorOnSurface));
        AppFont.applyTo(titleView);

        TextView subView = new TextView(ctx);
        subView.setText(subtitle);
        subView.setTextSize(13);
        subView.setTextColor(themeColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(subView);

        row.addView(titleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(subView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setOnClickListener((View v) -> onClick.run());
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static int themeColor(Context ctx, int attr) {
        return com.google.android.material.color.MaterialColors.getColor(ctx, attr, 0xFF808080);
    }
}
