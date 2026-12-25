package io.github.abdurazaaqmohammed.terminal;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.io.FileOutputStream;
import com.termux.terminal.TextStyle;
import com.termux.terminal.TerminalColors;
import android.widget.TextView;
import android.view.WindowInsets;
import android.graphics.Insets;
import java.util.ArrayList;
import java.util.List;

/**
 * Full screen command line backed by a real pseudo-terminal (PTY), with several sessions that
 * stay alive while the app runs. Optional extras: {@code cwd} (String), {@code root} (boolean).
 */
public class TerminalActivity extends Activity implements TerminalViewClient, TerminalSessionClient {

    public static final String EXTRA_CWD = "cwd";
    public static final String EXTRA_ROOT = "root";
    private static final String TAG = "DarknetTerminal";
    private static final int DEFAULT_TEXT_DP = 14;
    private static final int MIN_TEXT_DP = 8;
    private static final int MAX_TEXT_DP = 32;

    private static final int MAX_SESSIONS = 6;
    /** Kept while the app process lives, so leaving the screen does not end running work. */
    private static final List<TerminalSession> SESSIONS = new ArrayList<>();
    private static int current;

    private TerminalView terminalView;
    private TerminalSession session;
    private LinearLayout tabs;
    private int accent;
    private int foreground;
    private int background;
    private boolean ctrlOn;
    private boolean altOn;
    private boolean rootMode;
    private Button ctrlButton;
    private Button altButton;
    private int textSizePx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        float density = getResources().getDisplayMetrics().density;
        textSizePx = Math.round(DEFAULT_TEXT_DP * density);
        rootMode = getIntent().getBooleanExtra(EXTRA_ROOT, false);

        pickColors();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        root.addView(buildHeader(density));

        terminalView = new TerminalView(this, null);
        terminalView.setTerminalViewClient(this);
        // Order matters: setTypeface() crashes until a text size has created the renderer.
        terminalView.setTextSize(textSizePx);
        terminalView.setTypeface(Typeface.MONOSPACE);
        terminalView.setFocusable(true);
        terminalView.setFocusableInTouchMode(true);
        root.addView(terminalView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(buildKeyRows());
        setContentView(root);
        applyBackdrop(root);
        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);

        // A shell that has ended cannot take input, so do not bring it back.
        SESSIONS.removeIf(s -> !s.isRunning());
        if (SESSIONS.isEmpty()) {
            newSession(rootMode);
        } else {
            for (TerminalSession s : SESSIONS) s.updateTerminalSessionClient(this);
            show(Math.min(current, SESSIONS.size() - 1));
        }
    }

    /** The theme's dimmed artwork (shipped by the app), or a plain color. */
    private void applyBackdrop(View root) {
        String theme = getSharedPreferences(getPackageName() + "_preferences", MODE_PRIVATE)
                .getString("theme_plugin_id", "");
        int image = theme.startsWith("darknet_") ? getResources().getIdentifier(
                "bg_" + theme.substring("darknet_".length()), "drawable", getPackageName()) : 0;
        if (image != 0) {
            getWindow().setBackgroundDrawableResource(image);
        } else {
            root.setBackgroundColor(background);
        }
    }

    /** Follows the DARKNET theme chosen in Settings; green when another theme is active. */
    private void pickColors() {
        String theme = getSharedPreferences(getPackageName() + "_preferences", MODE_PRIVATE)
                .getString("theme_plugin_id", "");
        if ("darknet_redline".equals(theme)) {
            accent = 0xFFEF1A33;
            foreground = 0xFFFFEDEE;
            background = 0xFF000000;
        } else if ("darknet_cyan".equals(theme)) {
            accent = 0xFF3BD7F5;
            foreground = 0xFFDDF6FF;
            background = 0xFF000000;
        } else if ("darknet_gold".equals(theme)) {
            accent = 0xFFE0BA6E;
            foreground = 0xFFFFF1D2;
            background = 0xFF000000;
        } else {
            accent = 0xFF16E76D;
            foreground = 0xFFC4FFD4;
            background = 0xFF000000;
        }
        int[] colors = TerminalColors.COLOR_SCHEME.mDefaultColors;
        colors[TextStyle.COLOR_INDEX_FOREGROUND] = foreground;
        colors[TextStyle.COLOR_INDEX_BACKGROUND] = background;
        colors[TextStyle.COLOR_INDEX_CURSOR] = accent;
        for (TerminalSession s : SESSIONS) {
            if (s.getEmulator() != null) s.getEmulator().mColors.reset();
        }
    }

    private LinearLayout buildHeader(float density) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(10 * density);

        TextView title = new TextView(this);
        title.setText("\u25C9 DARKNET TERMINAL");
        title.setTextColor(accent);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(16);
        title.setPadding(pad, pad, pad, 0);
        header.addView(title);

        LinearLayout actions = row(header);
        addAction(actions, "+ New", () -> newSession(false));
        addAction(actions, "# Root", () -> newSession(true));
        addAction(actions, "\u2715 Close", this::closeSession);
        addAction(actions, "Paste", () -> onPasteTextFromClipboard(session));
        addAction(actions, "A-", () -> changeTextSize(-1));
        addAction(actions, "A+", () -> changeTextSize(1));
        addAction(actions, "Help", () -> run("help"));
        addAction(actions, "Sys", () -> run("sys"));

        tabs = row(header);
        return header;
    }

    private LinearLayout buildKeyRows() {
        LinearLayout keys = new LinearLayout(this);
        keys.setOrientation(LinearLayout.VERTICAL);

        LinearLayout first = row(keys);
        addKey(first, "Esc", "\u001B");
        addKey(first, "Tab", "\t");
        ctrlButton = addToggle(first, "Ctrl", true);
        altButton = addToggle(first, "Alt", false);
        addKey(first, "\u2191", "\u001B[A");
        addKey(first, "\u2193", "\u001B[B");
        addKey(first, "\u2190", "\u001B[D");
        addKey(first, "\u2192", "\u001B[C");
        addKey(first, "Home", "\u001B[H");
        addKey(first, "End", "\u001B[F");
        addKey(first, "PgUp", "\u001B[5~");
        addKey(first, "PgDn", "\u001B[6~");

        LinearLayout second = row(keys);
        for (String symbol : new String[]{"-", "/", "|", "~", "_", "*", "$", "&", ">", ";", "\"", "'"}) {
            addKey(second, symbol, symbol);
        }
        addKey(second, "^C", "\u0003");
        addKey(second, "^D", "\u0004");
        addKey(second, "^Z", "\u001A");
        addKey(second, "^L", "\u000C");
        refreshToggles();
        return keys;
    }

    /** Adds a horizontally scrolling strip to the parent and returns its content. */
    private LinearLayout row(LinearLayout parent) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(row);
        parent.addView(scroll);
        return row;
    }

    private void newSession(boolean root) {
        if (SESSIONS.size() >= MAX_SESSIONS) {
            Toast.makeText(this, "Close a session first (limit " + MAX_SESSIONS + ").",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        SESSIONS.add(createSession(root));
        show(SESSIONS.size() - 1);
    }

    /** Replaces an ended shell with a new one of the same kind, in the same tab. */
    private void restart(TerminalSession ended) {
        int index = SESSIONS.indexOf(ended);
        if (index < 0) return;
        SESSIONS.set(index, createSession("root".equals(ended.mSessionName)));
        show(index);
    }

    private void closeSession() {
        if (session == null) return;
        session.finishIfRunning();
        SESSIONS.remove(session);
        session = null;
        if (SESSIONS.isEmpty()) {
            finish();
        } else {
            show(Math.min(current, SESSIONS.size() - 1));
        }
    }

    private void show(int index) {
        current = index;
        session = SESSIONS.get(index);
        terminalView.attachSession(session);
        terminalView.onScreenUpdated();
        terminalView.requestFocus();
        tabs.removeAllViews();
        for (int i = 0; i < SESSIONS.size(); i++) {
            final int tab = i;
            Button b = makeButton(tabs, (i == index ? "\u25B6 " : "")
                    + SESSIONS.get(i).mSessionName + " " + (i + 1));
            b.setTextColor(i == index ? accent : foreground);
            b.setOnClickListener(v -> show(tab));
        }
    }

    private void run(String command) {
        if (session != null && session.isRunning()) session.write(command + "\r");
    }

    private Button makeButton(LinearLayout row, String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(foreground);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setTypeface(Typeface.MONOSPACE);
        b.setTextSize(13);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setFocusable(false);
        b.setFocusableInTouchMode(false);
        row.addView(b, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return b;
    }

    private void addKey(LinearLayout row, String label, String sequence) {
        makeButton(row, label).setOnClickListener(v -> {
            if (session != null) session.write(sequence);
        });
    }

    private void addAction(LinearLayout row, String label, Runnable action) {
        makeButton(row, label).setOnClickListener(v -> action.run());
    }

    private Button addToggle(LinearLayout row, String label, boolean isCtrl) {
        Button b = makeButton(row, label);
        b.setOnClickListener(v -> {
            if (isCtrl) ctrlOn = !ctrlOn; else altOn = !altOn;
            refreshToggles();
        });
        return b;
    }

    private void refreshToggles() {
        if (ctrlButton != null) ctrlButton.setAlpha(ctrlOn ? 1f : 0.55f);
        if (altButton != null) altButton.setAlpha(altOn ? 1f : 0.55f);
    }

    private void changeTextSize(int deltaDp) {
        float density = getResources().getDisplayMetrics().density;
        int dp = Math.round(textSizePx / density) + deltaDp;
        dp = Math.max(MIN_TEXT_DP, Math.min(MAX_TEXT_DP, dp));
        textSizePx = Math.round(dp * density);
        terminalView.setTextSize(textSizePx);
    }

    private TerminalSession createSession(boolean root) {
        String cwd = getIntent().getStringExtra(EXTRA_CWD);
        if (cwd == null || !new File(cwd).isDirectory()) {
            File shared = new File("/storage/emulated/0");
            cwd = shared.canRead() ? shared.getAbsolutePath() : getFilesDir().getAbsolutePath();
        }

        String shell = root ? "su" : "/system/bin/sh";
        if (root) {
            shell = new File("/system/bin/su").exists() ? "/system/bin/su" : "/system/xbin/su";
        }
        String[] args = new String[]{root ? "su" : "sh"};

        File home = new File(getFilesDir(), "terminal-home");
        //noinspection ResultOfMethodCallIgnored
        home.mkdirs();
        File rc = new File(home, "darknetrc");
        try (FileOutputStream out = new FileOutputStream(rc)) {
            out.write(SHELL_PROFILE.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "Could not write the shell profile", e);
        }

        List<String> env = new ArrayList<>();
        env.add("TERM=xterm-256color");
        env.add("COLORTERM=truecolor");
        env.add("LANG=en_US.UTF-8");
        env.add("HOME=" + home.getAbsolutePath());
        env.add("ENV=" + rc.getAbsolutePath());
        env.add("TMPDIR=" + getCacheDir().getAbsolutePath());
        String[] inherited = {"PATH", "ANDROID_ROOT", "ANDROID_DATA", "EXTERNAL_STORAGE", "ANDROID_STORAGE"};
        for (String name : inherited) {
            String value = System.getenv(name);
            if (value != null) env.add(name + "=" + value);
        }

        TerminalSession created = new TerminalSession(
                shell, cwd, args, env.toArray(new String[0]), 4000, this);
        created.mSessionName = root ? "root" : "sh";
        return created;
    }

    /** Read by the system shell (mksh) through $ENV: coloured prompt, banner and helpers. */
    static final String SHELL_PROFILE = String.join("\n",
            "E=$(print '\\033'); S=$(print '\\001'); CR=$(print '\\r')",
            "PS1=\"$S$CR$S$E[1;32m${S}darknet$S$E[0m$S:\"'${PWD} $ '",
            "alias ll='ls -la'",
            "alias la='ls -a'",
            "alias cls='clear'",
            "help() {",
            "  echo 'DARKNET commands:'",
            "  echo '  ll, la   list files'",
            "  echo '  cls      clear the screen'",
            "  echo '  sys      phone and storage info'",
            "  echo '  net      network addresses'",
            "  echo '  sd       go to shared storage'",
            "  echo 'All Android shell commands work too.'",
            "}",
            "sys() {",
            "  echo \"Device : $(getprop ro.product.model)\"",
            "  echo \"Android: $(getprop ro.build.version.release)\"",
            "  echo \"Kernel : $(uname -r)\"",
            "  df -h /storage/emulated/0",
            "}",
            "net() { ip -brief addr 2>/dev/null || ifconfig; }",
            "sd() { cd /storage/emulated/0; }",
            "print \"$E[1;32mDARKNET$E[0m terminal. Type help for commands.\"",
            "");

    @Override
    protected void onDestroy() {
        // Sessions stay alive on purpose; Close ends them.
        super.onDestroy();
    }

    // ---- TerminalSessionClient ----

    @Override public void onTextChanged(TerminalSession changedSession) {
        if (changedSession == session) terminalView.onScreenUpdated();
    }
    @Override public void onTitleChanged(TerminalSession changedSession) { }

    @Override
    public void onSessionFinished(TerminalSession finishedSession) {
        Toast.makeText(this, "Session ended (exit " + finishedSession.getExitStatus()
                + "). Tap Close, or New for another.", Toast.LENGTH_LONG).show();
    }

    @Override
    public void onCopyTextToClipboard(TerminalSession s, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("terminal", text));
    }

    @Override
    public void onPasteTextFromClipboard(TerminalSession s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip() || session == null || session.getEmulator() == null) return;
        ClipData.Item item = cm.getPrimaryClip().getItemAt(0);
        CharSequence text = item == null ? null : item.coerceToText(this);
        if (text != null && text.length() > 0) session.getEmulator().paste(text.toString());
    }

    @Override public void onBell(TerminalSession s) { }
    @Override public void onColorsChanged(TerminalSession s) { terminalView.onScreenUpdated(); }
    @Override public void onTerminalCursorStateChange(boolean state) { }
    @Override public Integer getTerminalCursorStyle() { return TerminalEmulator.DEFAULT_TERMINAL_CURSOR_STYLE; }

    // ---- TerminalViewClient ----

    @Override public float onScale(float scale) { return scale; }

    @Override
    public void onSingleTapUp(MotionEvent e) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(terminalView, 0);
    }

    @Override public boolean shouldBackButtonBeMappedToEscape() { return false; }
    @Override public boolean shouldEnforceCharBasedInput() { return true; }
    @Override public boolean shouldUseCtrlSpaceWorkaround() { return false; }
    @Override public boolean isTerminalViewSelected() { return true; }
    @Override public void copyModeChanged(boolean copyMode) { }
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e, TerminalSession s) {
        if (keyCode == KeyEvent.KEYCODE_ENTER && !s.isRunning()) {
            restart(s);
            return true;
        }
        return false;
    }
    @Override public boolean onKeyUp(int keyCode, KeyEvent e) { return false; }
    @Override public boolean onLongPress(MotionEvent event) { return false; }
    @Override public boolean readControlKey() { return ctrlOn; }
    @Override public boolean readAltKey() { return altOn; }
    @Override public boolean readShiftKey() { return false; }
    @Override public boolean readFnKey() { return false; }

    @Override
    public boolean onCodePoint(int codePoint, boolean ctrlDown, TerminalSession s) {
        // The on-screen keyboard's Enter arrives here.
        if ((codePoint == '\r' || codePoint == '\n') && !s.isRunning()) {
            restart(s);
            return true;
        }
        if (ctrlOn || altOn) {
            ctrlOn = false;
            altOn = false;
            runOnUiThread(this::refreshToggles);
        }
        return false;
    }

    @Override public void onEmulatorSet() { }

    // ---- Logging (both interfaces) ----

    @Override public void logError(String tag, String message) { Log.e(tag, message); }
    @Override public void logWarn(String tag, String message) { Log.w(tag, message); }
    @Override public void logInfo(String tag, String message) { Log.i(tag, message); }
    @Override public void logDebug(String tag, String message) { Log.d(tag, message); }
    @Override public void logVerbose(String tag, String message) { Log.v(tag, message); }
    @Override public void logStackTraceWithMessage(String tag, String message, Exception e) { Log.e(tag, message, e); }
    @Override public void logStackTrace(String tag, Exception e) { Log.e(tag, TAG, e); }
}
