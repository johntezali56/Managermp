package io.github.johntezali56.feature.js;

import io.github.johntezali56.data.prefs.UiPrefs;
import android.content.Context;
import android.text.InputType;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import io.github.johntezali56.MPManager.R;
import io.github.johntezali56.feature.js.ai.AiClient;
import io.github.johntezali56.feature.js.ai.AiConfig;
import io.github.johntezali56.feature.js.ai.AiRequests;
import io.github.johntezali56.feature.js.ai.AiSettingsDialog;
import io.github.johntezali56.feature.js.ai.AiSettingsStore;
import io.github.johntezali56.ui.common.base.BaseDialog;
import io.github.johntezali56.ui.common.util.UiButtons;
import io.github.johntezali56.ui.main.MainActivity;

/**
 * JavaScript obfuscate / deobfuscate / beautify / minify for one .js file. Results are written
 * next to the source as a new file and the source is never changed.
 */
public final class JsToolsHub {
    private JsToolsHub() {}

    private enum Mode { OBFUSCATE, DEOBFUSCATE, BEAUTIFY, MINIFY }

    public static boolean isJs(File f) {
        if (f == null || !f.isFile()) return false;
        String n = f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".js") || n.endsWith(".mjs") || n.endsWith(".cjs");
    }

    /** Sidebar entry: pick a .js file from the folder open in the active pane. */
    public static void show(@NonNull MainActivity activity) {
        File folder = activity.shownPane() == 1 ? activity.pane1Folder : activity.pane2Folder;
        if (folder == null || !MainActivity.isPlainLocalBuildFolder(folder)) {
            Toast.makeText(activity, R.string.js_tools_local_only, Toast.LENGTH_LONG).show();
            return;
        }
        List<File> files = new ArrayList<>();
        File[] children = folder.listFiles();
        if (children != null) for (File c : children) if (isJs(c)) files.add(c);
        if (files.isEmpty()) {
            Toast.makeText(activity, R.string.js_tools_no_js, Toast.LENGTH_LONG).show();
            return;
        }
        Collections.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        if (files.size() == 1) {
            open(activity, files.get(0));
            return;
        }
        String[] names = new String[files.size()];
        for (int i = 0; i < names.length; i++) names[i] = files.get(i).getName();
        BaseDialog.builder(activity).setTitle(R.string.js_tools_pick)
                .setItems(names, (d, w) -> open(activity, files.get(w)))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    /** Long-press entry and sidebar follow-up: choose what to do with this file. */
    public static void open(@NonNull MainActivity activity, @NonNull File file) {
        String[] labels = {
                activity.getString(R.string.js_tools_obfuscate),
                activity.getString(R.string.js_tools_deobfuscate),
                activity.getString(R.string.js_tools_beautify),
                activity.getString(R.string.js_tools_minify),
                activity.getString(R.string.js_tools_check),
                activity.getString(R.string.js_tools_ask_ai),
                activity.getString(R.string.ai_settings_title)};
        BaseDialog.builder(activity).setTitle(file.getName())
                .setItems(labels, (d, w) -> {
                    if (w == 4) {
                        checkSyntax(activity, file);
                        return;
                    }
                    if (w == 5) {
                        askAi(activity, file);
                        return;
                    }
                    if (w == 6) {
                        AiSettingsDialog.show(activity, null);
                        return;
                    }
                    Mode m = Mode.values()[w];
                    if (m == Mode.OBFUSCATE) askObfuscate(activity, file);
                    else if (m == Mode.DEOBFUSCATE) askDeobfuscate(activity, file);
                    else run(activity, file, m, null);
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    /** Lists syntax problems with their line numbers; the file is only read, never run. */
    private static void checkSyntax(MainActivity activity, File file) {
        Toast.makeText(activity, R.string.js_tools_working, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String report;
            try {
                String src = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                List<JsSyntaxChecker.Issue> issues = JsSyntaxChecker.check(src);
                StringBuilder sb = new StringBuilder();
                for (JsSyntaxChecker.Issue i : issues) {
                    sb.append(activity.getString(R.string.js_tools_check_at, i.line, i.column))
                            .append('\n').append(i.message).append('\n').append(i.code).append('\n');
                    for (int c = 0; c < i.caret; c++) sb.append(' ');
                    sb.append("^\n\n");
                }
                report = issues.isEmpty() ? activity.getString(R.string.js_tools_check_ok) : sb.toString().trim();
            } catch (Throwable t) {
                report = activity.getString(R.string.js_tools_failed, String.valueOf(t.getMessage()));
            }
            final String text = report;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                Context ctx = BaseDialog.builder(activity).getContext();
                TextView view = new TextView(ctx);
                view.setText(text);
                view.setTypeface(android.graphics.Typeface.MONOSPACE);
                view.setTextIsSelectable(true);
                int pad = UiButtons.dp(ctx, 20);
                view.setPadding(pad, pad / 2, pad, 0);
                ScrollView scroll = new ScrollView(ctx);
                scroll.addView(view);
                BaseDialog.builder(activity).setTitle(R.string.js_tools_check).setView(scroll)
                        .setPositiveButton(android.R.string.ok, null).show();
            });
        }, "js-check").start();
    }

    /** Send this file and an optional request to the provider chosen in AI settings. */
    private static void askAi(MainActivity activity, File file) {
        AiConfig config = new AiSettingsStore(activity).activeConfig();
        if (config == null) {
            Toast.makeText(activity, R.string.js_tools_ai_setup, Toast.LENGTH_LONG).show();
            AiSettingsDialog.show(activity, () -> {
                if (new AiSettingsStore(activity).activeConfig() != null) askAi(activity, file);
            });
            return;
        }
        Context ctx = BaseDialog.builder(activity).getContext();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(ctx, 20);
        box.setPadding(pad, pad / 2, pad, 0);
        TextView notice = new TextView(ctx);
        notice.setText(activity.getString(R.string.js_tools_ai_notice,
                config.provider.id, config.model));
        EditText request = new EditText(ctx);
        request.setHint(R.string.js_tools_ai_hint);
        request.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        request.setMaxLines(5);
        box.addView(notice);
        box.addView(request);
        BaseDialog.builder(activity).setTitle(R.string.js_tools_ask_ai).setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.js_tools_ai_send,
                        (d, w) -> sendToAi(activity, file, config, request.getText().toString()))
                .show();
    }

    private static void sendToAi(MainActivity activity, File file, AiConfig config, String request) {
        Toast.makeText(activity, R.string.js_tools_working, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String reply = null;
            String error = null;
            try {
                String src = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                // Obfuscated files are decoded on the phone first; the model sees readable code.
                JsDeobfuscator.Result decoded = JsAiNames.decode(src);
                if (decoded != null) src = decoded.code;
                if (src.length() > AiRequests.MAX_SOURCE_CHARS) {
                    error = activity.getString(R.string.js_tools_ai_too_big);
                } else if (decoded != null && AiRequests.isBlank(request)) {
                    reply = JsAiNames.apply(decoded, AiClient.ask(config, AiRequests.NAMES_RULES,
                            JsAiNames.question(decoded)));
                } else {
                    reply = AiClient.ask(config, AiRequests.systemFor(request),
                            AiRequests.userFor(request, src));
                }
            } catch (Throwable t) {
                error = activity.getString(R.string.js_tools_failed, String.valueOf(t.getMessage()));
            }
            final String text = reply;
            final String problem = error;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (problem != null) Toast.makeText(activity, problem, Toast.LENGTH_LONG).show();
                else showReply(activity, file, AiRequests.isBlank(request), text);
            });
        }, "js-ask-ai").start();
    }

    /** The reply is only written to disk when the user taps Save; the source is never changed. */
    private static void showReply(MainActivity activity, File file, boolean isCode, String reply) {
        Context ctx = BaseDialog.builder(activity).getContext();
        TextView text = new TextView(ctx);
        text.setText(reply);
        text.setTextIsSelectable(true);
        int pad = UiButtons.dp(ctx, 20);
        text.setPadding(pad, pad / 2, pad, 0);
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(text);
        BaseDialog.builder(activity).setTitle(R.string.js_tools_ai_reply).setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.ai_save, (d, w) -> {
                    String message;
                    try {
                        File target = unused(activity, file, ".ai");
                        if (!isCode) target = new File(target.getPath() + ".txt");
                        Files.write(target.toPath(), reply.getBytes(StandardCharsets.UTF_8),
                                StandardOpenOption.CREATE_NEW);
                        message = activity.getString(R.string.js_tools_done, target.getPath());
                    } catch (Exception e) {
                        message = activity.getString(R.string.js_tools_failed, String.valueOf(e.getMessage()));
                    }
                    Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                    activity.reloadPane(activity.shownPane() == 1, true);
                }).show();
    }

    private static EditText passwordField(Context ctx, @StringRes int hint) {
        EditText pw = new EditText(ctx);
        pw.setHint(hint);
        pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return pw;
    }

    private static void askObfuscate(MainActivity activity, File file) {
        Context ctx = BaseDialog.builder(activity).getContext();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(ctx, 20);
        box.setPadding(pad, pad / 2, pad, 0);
        CheckBox reversible = new CheckBox(ctx);
        reversible.setText(R.string.js_tools_reversible);
        reversible.setChecked(true);
        EditText pw = passwordField(ctx, R.string.js_tools_password_optional);
        box.addView(reversible);
        box.addView(pw);
        BaseDialog.builder(activity).setTitle(R.string.js_tools_obfuscate).setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.js_tools_obfuscate, (d, w) -> {
                    JsTools.Options o = new JsTools.Options();
                    o.reversible = reversible.isChecked();
                    o.password = pw.getText().toString();
                    run(activity, file, Mode.OBFUSCATE, o);
                }).show();
    }

    private static void askDeobfuscate(MainActivity activity, File file) {
        String text;
        try {
            text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            Toast.makeText(activity, activity.getString(R.string.js_tools_failed, String.valueOf(e.getMessage())),
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (!JsTools.hasRestoreBlock(text)) {
            run(activity, file, Mode.DEOBFUSCATE, null);
            return;
        }
        Context ctx = BaseDialog.builder(activity).getContext();
        EditText pw = passwordField(ctx, R.string.js_tools_password_if_any);
        LinearLayout box = new LinearLayout(ctx);
        int pad = UiButtons.dp(ctx, 20);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(pw, new LinearLayout.LayoutParams(-1, -2));
        BaseDialog.builder(activity).setTitle(R.string.js_tools_deobfuscate).setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.js_tools_deobfuscate, (d, w) -> {
                    JsTools.Options o = new JsTools.Options();
                    o.password = pw.getText().toString();
                    run(activity, file, Mode.DEOBFUSCATE, o);
                }).show();
    }

    private static void run(MainActivity activity, File file, Mode mode, JsTools.Options opt) {
        Toast.makeText(activity, R.string.js_tools_working, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String message;
            try {
                String src = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                String out;
                String suffix;
                switch (mode) {
                    case OBFUSCATE:
                        out = JsTools.obfuscate(src, opt == null ? new JsTools.Options() : opt);
                        suffix = ".obf";
                        break;
                    case DEOBFUSCATE: {
                        String pw = opt == null ? null : opt.password;
                        if (JsTools.hasRestoreBlock(src) && JsTools.restore(src, pw) == null) {
                            throw new IllegalStateException(activity.getString(R.string.js_tools_wrong_password));
                        }
                        out = JsTools.deobfuscate(src, pw);
                        suffix = ".clean";
                        break;
                    }
                    case BEAUTIFY: out = JsTools.beautify(src); suffix = ".pretty"; break;
                    default: out = JsTools.minify(src); suffix = ".min"; break;
                }
                File target = unused(activity, file, suffix);
                Files.write(target.toPath(), out.getBytes(StandardCharsets.UTF_8));
                message = activity.getString(R.string.js_tools_done, target.getPath());
            } catch (Throwable t) {
                message = activity.getString(R.string.js_tools_failed, String.valueOf(t.getMessage()));
            }
            final String m = message;
            activity.runOnUiThread(() -> {
                Toast.makeText(activity, m, Toast.LENGTH_LONG).show();
                activity.reloadPane(activity.shownPane() == 1, true);
            });
        }, "js-tools").start();
    }

    /** A new file in DARKNET/JavaScript; beside the source only if that folder cannot be made. */
    private static File unused(Context context, File src, String suffix) {
        String n = src.getName();
        int dot = n.lastIndexOf('.');
        String base = dot > 0 ? n.substring(0, dot) : n;
        String ext = dot > 0 ? n.substring(dot) : ".js";
        File folder = UiPrefs.taskDir(context, "JavaScript");
        if (folder == null) folder = src.getParentFile();
        File f = new File(folder, base + suffix + ext);
        for (int i = 2; f.exists(); i++) f = new File(folder, base + suffix + i + ext);
        return f;
    }
}
