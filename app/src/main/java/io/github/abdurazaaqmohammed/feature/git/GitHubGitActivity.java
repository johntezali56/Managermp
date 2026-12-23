package io.github.abdurazaaqmohammed.feature.git;

import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.widget.ImageView;
import android.view.ViewGroup;
import android.text.TextUtils;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.js.ai.AiChat;
import io.github.abdurazaaqmohammed.feature.js.ai.AiChatActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Minimal GitHub client: a file list, a full-screen editor, and everything else in the menu.
 * The three views share one activity; only one of connect, list and editor is visible.
 */
public final class GitHubGitActivity extends BaseActivity {
    private static final int MENU_COMMIT = 1, MENU_RELOAD = 2, MENU_DOWNLOAD = 3, MENU_HISTORY = 4,
            MENU_BRANCH = 5, MENU_NEW = 6, MENU_UPLOAD = 7, MENU_REFRESH = 8, MENU_DISCONNECT = 9,
            MENU_UNDO = 10, MENU_REDO = 11, MENU_WRAP = 12,
            MENU_REPOS = 13, MENU_ACTIONS = 14, MENU_RELEASES = 15,
            MENU_NEW_REPO = 16, MENU_FORK = 17, MENU_ISSUES = 18, MENU_GISTS = 19,
            MENU_VISIBILITY = 20, MENU_AI = 21;
    private static final int ACCENT = 0xFF22D3EE, PANEL = 0xFF111214, PANEL_TEXT = 0xFFF1F3F5, PANEL_MUTED = 0xFF9AA0A6;
    private static final int SURFACE = 0x1F9AA0A6, FOLDER_COLOR = 0xFFFFD54F;
    /** Row prefixes of equal length, telling folders from files. */
    private static final String FOLDER_ROW = "d ", FILE_ROW = "f ";
    private static final int MAX_UPLOAD_BYTES = 20 * 1024 * 1024, MAX_UPLOAD_FILES = 100;
    private static final int MAX_EDIT_CHARS = 500_000;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<GitHubGitLogic.Repository> repositories = new ArrayList<>();
    private final List<GitHubGitLogic.TreeEntry> tree = new ArrayList<>();
    private final List<GitHubGitLogic.TreeEntry> rows = new ArrayList<>();
    private final Set<String> starred = new HashSet<>();
    private LinearLayout crumbs;
    private HorizontalScrollView crumbScroll;

    private MaterialToolbar toolbar;
    private DrawerLayout drawer;
    private TextView accountName;
    private GitHubBuilds builds;
    private GitHubIssues issues;
    private GitHubGists gists;
    private LinearLayout connectView, listView, editorView, actions;
    private Button repoButton, branchButton;
    private EditText tokenField, filter;
    private CodeEditor editor;
    private ArrayAdapter<String> rowAdapter;
    private TextView status;

    private String selectedRepo, selectedBranch, currentPath = "";
    private String filePath, fileSha, loadedContent = "";
    private boolean pushing;
    private ActivityResultLauncher<String[]> openLocalFiles;
    private ActivityResultLauncher<String> createDownloadFile;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        openLocalFiles = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), this::onFilesPicked);
        createDownloadFile = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/plain"), this::onDownloadTarget);
        GitHubBuilds.Host host = new GitHubBuilds.Host() {
            @Override public GitHubApi api() { return GitHubGitActivity.this.api(); }
            @Override public void io(GitHubBuilds.IoTask task) { runIo(task::run); }
            @Override public void ui(Runnable action) { GitHubGitActivity.this.ui(action); }
            @Override public void status(String message) { showStatus(message); }
        };
        builds = new GitHubBuilds(this, host);
        issues = new GitHubIssues(this, host);
        gists = new GitHubGists(this, host);
        buildScreen();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { goBack(); }
        });
        selectedRepo = prefs().getString("last_repo", null);
        if (new GitHubTokenStore(this).hasToken()) {
            showList();
            loadRepositories();
        } else showConnect();
    }

    // ---------------------------------------------------------------- layout

    private void buildScreen() {
        LinearLayout root = column();

        toolbar = new MaterialToolbar(this);
        toolbar.setNavigationOnClickListener(v -> {
            if (atRepositoryTop()) drawer.openDrawer(GravityCompat.START);
            else goBack();
        });
        toolbar.setOnMenuItemClickListener(item -> onAction(item.getItemId()));
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));

        connectView = column();
        connectView.setGravity(Gravity.CENTER);
        connectView.setPadding(dpPx(32), 0, dpPx(32), dpPx(64));
        TextView help = new TextView(this);
        help.setText(R.string.github_git_connect_help);
        help.setGravity(Gravity.CENTER);
        connectView.addView(help);
        tokenField = field(R.string.github_pat_hint);
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        connectView.addView(tokenField, new LinearLayout.LayoutParams(-1, -2));
        Button connect = new Button(this);
        connect.setText(R.string.github_git_connect);
        connect.setOnClickListener(v -> connect());
        connectView.addView(connect, new LinearLayout.LayoutParams(-1, -2));
        root.addView(connectView, new LinearLayout.LayoutParams(-1, 0, 1));

        listView = column();
        LinearLayout chips = new LinearLayout(this);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        chips.setPadding(dpPx(12), 0, dpPx(12), 0);
        repoButton = pill(v -> pickRepository());
        branchButton = pill(v -> pickBranch());
        chips.addView(repoButton, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, -2);
        beside.setMarginStart(dpPx(8));
        chips.addView(branchButton, beside);
        listView.addView(chips);
        crumbScroll = new HorizontalScrollView(this);
        crumbs = new LinearLayout(this);
        crumbs.setPadding(dpPx(8), 0, dpPx(8), 0);
        crumbScroll.addView(crumbs);
        listView.addView(crumbScroll);
        filter = field(R.string.github_git_path_search);
        filter.addTextChangedListener(watcher(this::renderTree));
        GradientDrawable box = new GradientDrawable();
        box.setColor(SURFACE);
        box.setCornerRadius(dpPx(12));
        filter.setBackground(box);
        filter.setTextSize(15);
        LinearLayout.LayoutParams search = new LinearLayout.LayoutParams(-1, -2);
        search.setMargins(dpPx(12), dpPx(4), dpPx(12), dpPx(8));
        listView.addView(filter, search);
        ListView files = new ListView(this);
        rowAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, new ArrayList<>()) {
            @Override public View getView(int position, View reused, ViewGroup parent) {
                return fileRow(getItem(position), reused);
            }
        };
        files.setAdapter(rowAdapter);
        files.setOnItemClickListener((parent, view, position, id) -> openRow(rows.get(position)));
        listView.addView(files, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(listView, new LinearLayout.LayoutParams(-1, 0, 1));

        editorView = column();
        editor = new CodeEditor(this);
        editor.setTypefaceText(Typeface.MONOSPACE);
        editor.setTypefaceLineNumber(Typeface.MONOSPACE);
        editor.setTextSize(13);
        editor.setWordwrap(prefs().getBoolean("word_wrap", true));
        editorView.addView(editor, new LinearLayout.LayoutParams(-1, -1));
        root.addView(editorView, new LinearLayout.LayoutParams(-1, 0, 1));

        actions = new LinearLayout(this);
        actions.setPadding(dpPx(4), 0, dpPx(4), 0);
        root.addView(actions);

        status = new TextView(this);
        status.setTextSize(12);
        status.setPadding(dpPx(16), dpPx(4), dpPx(16), dpPx(4));
        root.addView(status);
        drawer = new DrawerLayout(this);
        drawer.addView(root, new DrawerLayout.LayoutParams(-1, -1));
        DrawerLayout.LayoutParams side = new DrawerLayout.LayoutParams(dpPx(300), -1);
        side.gravity = GravityCompat.START;
        drawer.addView(buildSideMenu(), side);
        setContentView(drawer);
    }

    private Button pill(View.OnClickListener click) {
        MaterialButton button = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setCornerRadius(dpPx(20));
        button.setStrokeColor(android.content.res.ColorStateList.valueOf(ACCENT));
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        button.setMaxWidth(dpPx(200));
        button.setOnClickListener(click);
        return button;
    }

    /** Icon, then the name with size and short SHA underneath. */
    private View fileRow(String row, View reused) {
        LinearLayout line = reused instanceof LinearLayout used ? used : null;
        if (line == null) {
            line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setMinimumHeight(dpPx(56));
            line.setPadding(dpPx(16), dpPx(8), dpPx(16), dpPx(8));
            line.addView(new ImageView(this), new LinearLayout.LayoutParams(dpPx(24), dpPx(24)));
            LinearLayout text = column();
            TextView name = new TextView(this);
            name.setTextSize(15);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            text.addView(name);
            TextView detail = new TextView(this);
            detail.setTextSize(12);
            detail.setTextColor(PANEL_MUTED);
            text.addView(detail);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            params.setMarginStart(dpPx(14));
            line.addView(text, params);
        }
        boolean folder = row.startsWith(FOLDER_ROW);
        int newline = row.indexOf('\n');
        ImageView icon = (ImageView) line.getChildAt(0);
        icon.setImageResource(folder ? R.drawable.ic_folder : R.drawable.ic_file);
        icon.setColorFilter(folder ? FOLDER_COLOR : PANEL_MUTED);
        LinearLayout text = (LinearLayout) line.getChildAt(1);
        String name = newline < 0 ? row : row.substring(0, newline);
        ((TextView) text.getChildAt(0)).setText(name.substring(FOLDER_ROW.length()));
        TextView detail = (TextView) text.getChildAt(1);
        detail.setVisibility(newline < 0 ? View.GONE : View.VISIBLE);
        if (newline >= 0) detail.setText(row.substring(newline + 1).trim());
        return line;
    }

    private View buildSideMenu() {
        LinearLayout panel = column();
        panel.setPadding(dpPx(8), dpPx(24), dpPx(8), dpPx(16));
        accountName = new TextView(this);
        accountName.setTextColor(PANEL_TEXT);
        accountName.setTextSize(20);
        accountName.setTypeface(Typeface.DEFAULT_BOLD);
        accountName.setPadding(dpPx(16), 0, dpPx(16), 0);
        panel.addView(accountName);
        TextView state = new TextView(this);
        state.setText(R.string.github_git_token_saved);
        state.setTextColor(PANEL_MUTED);
        state.setPadding(dpPx(16), dpPx(4), dpPx(16), dpPx(16));
        panel.addView(state);
        sideItem(panel, R.string.github_git_repositories, MENU_REPOS);
        sideItem(panel, R.string.github_git_new_repo, MENU_NEW_REPO);
        sideItem(panel, R.string.github_git_fork, MENU_FORK);
        sideItem(panel, R.string.github_git_actions, MENU_ACTIONS);
        sideItem(panel, R.string.github_git_releases, MENU_RELEASES);
        sideItem(panel, R.string.github_git_issues, MENU_ISSUES);
        sideItem(panel, R.string.ai_chat_title, MENU_AI);
        sideItem(panel, R.string.github_git_gists, MENU_GISTS);
        sideItem(panel, R.string.github_git_visibility, MENU_VISIBILITY);
        sideItem(panel, R.string.github_git_action_history, MENU_HISTORY);
        sideItem(panel, R.string.github_git_action_branch, MENU_BRANCH);
        sideItem(panel, R.string.github_git_action_refresh, MENU_REFRESH);
        sideItem(panel, R.string.github_git_action_disconnect, MENU_DISCONNECT);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PANEL);
        scroll.setClickable(true);
        scroll.addView(panel);
        return scroll;
    }

    private void sideItem(LinearLayout panel, int label, int action) {
        Button item = flatButton(v -> {
            drawer.closeDrawer(GravityCompat.START);
            onAction(action);
        });
        item.setText(label);
        item.setTextColor(action == MENU_DISCONNECT ? PANEL_MUTED : ACCENT);
        item.setTextSize(16);
        item.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        panel.addView(item, new LinearLayout.LayoutParams(-1, dpPx(52)));
    }

    private boolean atRepositoryTop() {
        return listView.getVisibility() == View.VISIBLE && currentPath.isEmpty();
    }

    /** The side menu belongs to the file list; other views only go back. */
    private void updateNavigation(boolean menu) {
        toolbar.setNavigationIcon(menu ? R.drawable.ic_git_menu : R.drawable.ic_back);
        drawer.setDrawerLockMode(listView.getVisibility() == View.VISIBLE
                ? DrawerLayout.LOCK_MODE_UNLOCKED : DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
    }

    private void showConnect() {
        setVisibleView(connectView);
        updateNavigation(false);
        toolbar.setTitle(R.string.github_git_title);
        toolbar.getMenu().clear();
        actions.removeAllViews();
    }

    private void showList() {
        setVisibleView(listView);
        updateNavigation(currentPath.isEmpty());
        accountName.setText(prefs().getString("login", getString(R.string.github_git_title)));
        filePath = null;
        fileSha = null;
        loadedContent = "";
        editor.setText("");
        toolbar.setTitle(currentPath.isEmpty() ? getString(R.string.github_git_title) : currentPath);
        repoButton.setText(selectedRepo == null ? getString(R.string.github_git_pick_repo)
                : selectedRepo.substring(selectedRepo.indexOf('/') + 1) + "  ▾");
        branchButton.setText(selectedBranch == null ? "" : selectedBranch + "  ▾");
        renderCrumbs();
        Menu menu = toolbar.getMenu();
        menu.clear();
        menu.add(0, MENU_REFRESH, 0, R.string.github_git_action_refresh);
        actions.removeAllViews();
        addAction(R.string.github_git_action_upload, MENU_UPLOAD);
        addAction(R.string.github_git_action_new, MENU_NEW);
        addAction(R.string.github_git_action_history, MENU_HISTORY);
        addAction(R.string.github_git_action_branch, MENU_BRANCH);
    }

    /** repo / folder / subfolder, each part tappable. Hidden at the top level. */
    private void renderCrumbs() {
        crumbs.removeAllViews();
        crumbScroll.setVisibility(currentPath.isEmpty() ? View.GONE : View.VISIBLE);
        if (currentPath.isEmpty() || selectedRepo == null) return;
        addCrumb(selectedRepo.substring(selectedRepo.indexOf('/') + 1), "");
        String path = "";
        for (String part : currentPath.split("/")) {
            path = path.isEmpty() ? part : path + "/" + part;
            addCrumb("/  " + part, path);
        }
        crumbScroll.post(() -> crumbScroll.fullScroll(View.FOCUS_RIGHT));
    }

    private void addCrumb(String label, String path) {
        Button crumb = flatButton(v -> openFolder(path));
        crumb.setText(label);
        crumb.setMinWidth(0);
        crumb.setMinimumWidth(0);
        crumb.setPadding(dpPx(6), 0, dpPx(6), 0);
        crumbs.addView(crumb);
    }

    private void openFolder(String path) {
        currentPath = path;
        filter.setText("");
        showList();
        renderTree();
    }

    private void showEditor(String path, String sha, String saved, String shown) {
        setVisibleView(editorView);
        updateNavigation(false);
        filePath = path;
        fileSha = sha;
        loadedContent = saved;
        editor.setText(shown);
        toolbar.setTitle(path.substring(path.lastIndexOf('/') + 1));
        Menu menu = toolbar.getMenu();
        menu.clear();
        menu.add(0, MENU_UNDO, 0, R.string.undo);
        menu.add(0, MENU_REDO, 0, R.string.redo);
        menu.add(0, MENU_WRAP, 0, R.string.word_wrap);
        menu.add(0, MENU_AI, 0, R.string.ai_chat_ask_lines);
        actions.removeAllViews();
        if (sha != null) addAction(R.string.github_git_action_pull, MENU_RELOAD);
        addAction(R.string.github_git_action_download, MENU_DOWNLOAD);
        addAction(R.string.github_git_action_push, MENU_COMMIT);
        GitEditorSyntax.apply(editor, path);
    }

    private void addAction(int label, int action) {
        // Commit is the one filled button; everything else is outlined.
        MaterialButton button = action == MENU_COMMIT ? new MaterialButton(this)
                : new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setCornerRadius(dpPx(20));
        if (action != MENU_COMMIT) {
            button.setStrokeColor(android.content.res.ColorStateList.valueOf(ACCENT));
        }
        button.setPadding(dpPx(4), 0, dpPx(4), 0);
        button.setOnClickListener(v -> onAction(action));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMarginStart(dpPx(3));
        params.setMarginEnd(dpPx(3));
        actions.addView(button, params);
    }

    private void setVisibleView(View shown) {
        for (View v : new View[]{connectView, listView, editorView}) {
            v.setVisibility(v == shown ? View.VISIBLE : View.GONE);
        }
    }

    private boolean onAction(int action) {
        switch (action) {
            case MENU_COMMIT -> askCommit();
            case MENU_UNDO -> editor.undo();
            case MENU_REDO -> editor.redo();
            case MENU_WRAP -> {
                boolean wrap = !editor.isWordwrap();
                editor.setWordwrap(wrap);
                prefs().edit().putBoolean("word_wrap", wrap).apply();
            }
            case MENU_RELOAD -> unlessDirty(() -> loadFile(filePath));
            case MENU_DOWNLOAD -> createDownloadFile.launch(filePath.substring(filePath.lastIndexOf('/') + 1));
            case MENU_HISTORY -> showHistory();
            case MENU_REPOS -> pickRepository();
            case MENU_NEW_REPO -> askNewRepository();
            case MENU_ISSUES -> {
                if (selectedRepo != null) issues.show(selectedRepo);
            }
            case MENU_FORK -> askFork();
            case MENU_GISTS -> gists.show();
            case MENU_AI -> {
                if (editorView.getVisibility() == View.VISIBLE) askAiAboutLines();
                else startActivity(new Intent(this, AiChatActivity.class));
            }
            case MENU_VISIBILITY -> askVisibility();
            case MENU_ACTIONS -> {
                if (selectedRepo != null && selectedBranch != null) builds.showRuns(selectedRepo, selectedBranch);
            }
            case MENU_RELEASES -> {
                if (selectedRepo != null) builds.showReleasesAndArtifacts(selectedRepo);
            }
            case MENU_BRANCH -> askNewBranch();
            case MENU_NEW -> askPath(R.string.github_git_action_new, currentPath.isEmpty() ? "" : currentPath + "/",
                    path -> showEditor(path, null, "", ""));
            case MENU_UPLOAD -> openLocalFiles.launch(new String[]{"*/*"});
            case MENU_REFRESH -> loadRepositories();
            case MENU_DISCONNECT -> disconnect();
            default -> { return false; }
        }
        return true;
    }

    private void goBack() {
        if (drawer.isDrawerOpen(GravityCompat.START)) {
            drawer.closeDrawer(GravityCompat.START);
        } else if (editorView.getVisibility() == View.VISIBLE) {
            unlessDirty(this::showList);
        } else if (listView.getVisibility() == View.VISIBLE && !currentPath.isEmpty()) {
            int slash = currentPath.lastIndexOf('/');
            currentPath = slash < 0 ? "" : currentPath.substring(0, slash);
            showList();
            renderTree();
        } else finish();
    }

    /** Runs the action at once, or after the user agrees to drop unsaved edits. */
    private void unlessDirty(Runnable action) {
        if (editor.getText().toString().equals(loadedContent)) {
            action.run();
            return;
        }
        new AlertDialog.Builder(this).setMessage(R.string.github_git_discard)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_discard_action, (d, w) -> action.run())
                .show();
    }

    // ---------------------------------------------------------------- account

    private void connect() {
        String candidate = tokenField.getText().toString().trim();
        if (!GitHubTokenStore.isValidTokenFormat(candidate)) {
            showStatus(getString(R.string.github_pat_invalid));
            return;
        }
        showStatus(getString(R.string.github_pat_testing));
        runIo(() -> {
            new GitHubApi(candidate).testConnection();
            boolean saved = new GitHubTokenStore(this).save(candidate);
            ui(() -> {
                if (!saved) {
                    showStatus(getString(R.string.ai_save_failed));
                    return;
                }
                tokenField.setText("");
                showList();
                loadRepositories();
            });
        });
    }

    private void disconnect() {
        new AlertDialog.Builder(this).setMessage(R.string.github_git_disconnect_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_action_disconnect, (d, w) -> {
                    if (!new GitHubTokenStore(this).clear()) {
                        showStatus(getString(R.string.github_pat_clear_failed));
                        return;
                    }
                    prefs().edit().remove("login").apply();
                    repositories.clear();
                    tree.clear();
                    rows.clear();
                    rowAdapter.clear();
                    selectedRepo = null;
                    selectedBranch = null;
                    currentPath = "";
                    showStatus("");
                    showConnect();
                }).show();
    }

    // ---------------------------------------------------------------- repositories and branches

    private void loadRepositories() {
        showStatus(getString(R.string.github_git_loading));
        // Separate from the repository list so a failure here cannot block the screen.
        runIo(() -> {
            String login = api().testConnection();
            ui(() -> {
                prefs().edit().putString("login", login).apply();
                accountName.setText(login);
            });
        });
        runIo(() -> {
            List<GitHubGitLogic.Repository> result = api().listRepositories();
            List<GitHubGitLogic.Repository> stars = new ArrayList<>();
            try {
                stars.addAll(api().listStarred());
            } catch (IOException ignored) {
                // Some tokens may not read stars; the user's own repositories still load.
            }
            ui(() -> {
                repositories.clear();
                repositories.addAll(result);
                starred.clear();
                Set<String> own = new HashSet<>();
                for (GitHubGitLogic.Repository r : result) own.add(r.fullName());
                for (GitHubGitLogic.Repository r : stars) {
                    starred.add(r.fullName());
                    if (!own.contains(r.fullName())) repositories.add(r);
                }
                if (repositories.isEmpty()) {
                    showStatus(getString(R.string.github_git_no_repos));
                    return;
                }
                GitHubGitLogic.Repository preferred = repositories.get(0);
                for (GitHubGitLogic.Repository r : repositories) {
                    if (r.fullName().equals(selectedRepo)) preferred = r;
                }
                selectRepository(preferred);
            });
        });
    }

    private void pickRepository() {
        LinearLayout box = column();
        EditText search = field(R.string.github_git_repo_search);
        ListView list = new ListView(this);
        ArrayAdapter<String> names = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        list.setAdapter(names);
        List<GitHubGitLogic.Repository> shown = new ArrayList<>();
        Runnable fill = () -> {
            shown.clear();
            shown.addAll(GitHubGitLogic.filterRepositories(repositories, search.getText().toString()));
            names.clear();
            for (GitHubGitLogic.Repository r : shown) {
                names.add((starred.contains(r.fullName()) ? "⭐ " : "") + r.fullName()
                        + (r.isPrivate() ? "  🔒" : ""));
            }
        };
        search.addTextChangedListener(watcher(fill));
        fill.run();
        box.addView(search);
        box.addView(list, new LinearLayout.LayoutParams(-1, dpPx(360)));
        AlertDialog dialog = new AlertDialog.Builder(this).setView(box)
                .setPositiveButton(R.string.github_git_new_repo, (d, w) -> askNewRepository())
                .setNeutralButton(R.string.github_git_fork, (d, w) -> askFork())
                .setNegativeButton(android.R.string.cancel, null).show();
        list.setOnItemClickListener((parent, view, position, id) -> {
            dialog.dismiss();
            selectRepository(shown.get(position));
        });
    }

    private void askNewRepository() {
        LinearLayout box = column();
        EditText name = field(R.string.github_git_repo_name);
        CheckBox isPrivate = new CheckBox(this);
        isPrivate.setText(R.string.github_git_private);
        isPrivate.setChecked(true);
        box.addView(name);
        box.addView(isPrivate);
        new AlertDialog.Builder(this).setTitle(R.string.github_git_new_repo).setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String value = name.getText().toString().trim();
                    boolean hidden = isPrivate.isChecked();
                    if (!GitHubGitLogic.isValidRepoName(value)) {
                        showStatus(getString(R.string.github_git_repo_invalid));
                        return;
                    }
                    showStatus(getString(R.string.github_git_loading));
                    runIo(() -> {
                        GitHubGitLogic.Repository created = api().createRepository(value, hidden);
                        ui(() -> {
                            repositories.add(0, created);
                            showStatus("");
                            // An open editor belongs to the old repository, so leave it alone.
                            if (listView.getVisibility() == View.VISIBLE) selectRepository(created);
                        });
                    });
                }).show();
    }

    /** Starts from the selected lines, or the first 200. */
    private void askAiAboutLines() {
        String text = editor.getText().toString();
        io.github.rosemoe.sora.text.Cursor cursor = editor.getCursor();
        boolean selected = cursor.isSelected();
        int lines = editor.getText().getLineCount();
        EditText from = new EditText(this);
        from.setInputType(InputType.TYPE_CLASS_NUMBER);
        from.setText(String.valueOf(selected ? cursor.getLeftLine() + 1 : 1));
        EditText to = new EditText(this);
        to.setInputType(InputType.TYPE_CLASS_NUMBER);
        to.setText(String.valueOf(selected ? cursor.getRightLine() + 1 : Math.min(200, lines)));
        LinearLayout form = new LinearLayout(this);
        form.addView(from, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(to, new LinearLayout.LayoutParams(0, -2, 1));
        String name = filePath;
        new AlertDialog.Builder(this).setTitle(R.string.ai_chat_line_range).setView(form)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> startActivity(
                        new Intent(this, AiChatActivity.class).putExtra(AiChatActivity.EXTRA_ATTACHMENT,
                                AiChat.slice(name, text, number(from, 1), number(to, lines)))))
                .show();
    }

    private static int number(EditText field, int fallback) {
        try {
            return Integer.parseInt(field.getText().toString().trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Changing who can see a repository always asks first, naming the repository. */
    private void askVisibility() {
        String repo = selectedRepo;
        if (repo == null) return;
        showStatus(getString(R.string.github_git_loading));
        runIo(() -> {
            boolean isPrivate = api().isPrivate(repo);
            ui(() -> {
                showStatus("");
                new AlertDialog.Builder(this)
                        .setMessage(getString(isPrivate ? R.string.github_git_make_public
                                : R.string.github_git_make_private, repo))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok, (d, w) -> runIo(() -> {
                            api().setPrivate(repo, !isPrivate);
                            ui(() -> showStatus(getString(R.string.github_git_visibility_changed)));
                        }))
                        .show();
            });
        });
    }

    private void askFork() {
        EditText name = field(R.string.github_git_fork_hint);
        new AlertDialog.Builder(this).setTitle(R.string.github_git_fork).setView(name)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String repo = GitHubGitLogic.parseRepoRef(name.getText().toString());
                    if (repo == null) {
                        showStatus(getString(R.string.github_git_repo_invalid));
                        return;
                    }
                    showStatus(getString(R.string.github_git_loading));
                    runIo(() -> {
                        api().fork(repo);
                        ui(() -> showStatus(getString(R.string.github_git_fork_started)));
                    });
                }).show();
    }

    private void selectRepository(GitHubGitLogic.Repository repo) {
        if (!repo.fullName().equals(selectedRepo)) currentPath = "";
        selectedRepo = repo.fullName();
        selectedBranch = prefs().getString("last_branch_" + selectedRepo, repo.defaultBranch());
        prefs().edit().putString("last_repo", selectedRepo).apply();
        final String repoName = selectedRepo;
        final String wanted = selectedBranch;
        clearTree();
        runIo(() -> {
            List<String> branches = api().listBranches(repoName);
            ui(() -> {
                if (!repoName.equals(selectedRepo)) return;
                if (!branches.isEmpty() && !branches.contains(wanted)) {
                    selectedBranch = branches.contains(repo.defaultBranch()) ? repo.defaultBranch() : branches.get(0);
                }
                refreshChips();
                loadTree();
            });
        });
    }

    private void pickBranch() {
        if (selectedRepo == null) return;
        final String repoName = selectedRepo;
        showStatus(getString(R.string.github_git_loading));
        runIo(() -> {
            List<String> branches = api().listBranches(repoName);
            ui(() -> {
                if (!repoName.equals(selectedRepo)) return;
                showStatus("");
                new AlertDialog.Builder(this)
                        .setItems(branches.toArray(new String[0]), (d, w) -> switchBranch(branches.get(w)))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    private void switchBranch(String branch) {
        selectedBranch = branch;
        currentPath = "";
        prefs().edit().putString("last_branch_" + selectedRepo, branch).apply();
        clearTree();
        refreshChips();
        loadTree();
    }

    /** Updates the list header without leaving an open editor. */
    private void refreshChips() {
        if (listView.getVisibility() == View.VISIBLE) showList();
    }

    private void clearTree() {
        tree.clear();
        rows.clear();
        rowAdapter.clear();
        refreshChips();
    }

    private void askNewBranch() {
        if (selectedRepo == null || selectedBranch == null) return;
        final String repoName = selectedRepo;
        final String from = selectedBranch;
        EditText name = field(R.string.github_git_branch_hint);
        new AlertDialog.Builder(this).setTitle(getString(R.string.github_git_branch_from, from))
                .setView(name)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_action_branch, (d, w) -> {
                    String value = name.getText().toString().trim();
                    if (!GitHubGitLogic.isValidBranchName(value)) {
                        showStatus(getString(R.string.github_git_branch_invalid));
                        return;
                    }
                    runIo(() -> {
                        api().createBranch(repoName, value, from);
                        ui(() -> {
                            if (repoName.equals(selectedRepo)) switchBranch(value);
                        });
                    });
                }).show();
    }

    private void showHistory() {
        if (selectedRepo == null || selectedBranch == null) return;
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        showStatus(getString(R.string.github_git_loading));
        runIo(() -> {
            List<String> commits = api().listCommits(repoName, branchName);
            ui(() -> {
                if (!repoName.equals(selectedRepo) || !branchName.equals(selectedBranch)) return;
                showStatus("");
                new AlertDialog.Builder(this).setTitle(branchName)
                        .setItems(commits.toArray(new String[0]), null)
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    // ---------------------------------------------------------------- files

    private void loadTree() {
        loadTree("");
    }

    private void loadTree(String done) {
        if (selectedRepo == null || selectedBranch == null) return;
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        showStatus(getString(R.string.github_git_loading));
        runIo(() -> {
            List<GitHubGitLogic.TreeEntry> result = api().listTree(repoName, branchName);
            ui(() -> {
                if (!repoName.equals(selectedRepo) || !branchName.equals(selectedBranch)) return;
                tree.clear();
                tree.addAll(result);
                renderTree();
                showStatus(done);
            });
        });
    }

    /** Folders first, then files, for the open folder; a filter searches everything below it. */
    private void renderTree() {
        String query = filter.getText().toString();
        Map<String, Boolean> visible = new LinkedHashMap<>();
        for (GitHubGitLogic.TreeEntry entry : GitHubGitLogic.filterTree(tree, currentPath, query)) {
            String path = entry.path();
            if (!query.trim().isEmpty()) {
                visible.put(path, entry.directory());
                continue;
            }
            if (path.equals(currentPath)) continue;
            String relative = currentPath.isEmpty() ? path : path.substring(currentPath.length() + 1);
            int slash = relative.indexOf('/');
            String child = slash < 0 ? relative : relative.substring(0, slash);
            visible.merge(currentPath.isEmpty() ? child : currentPath + "/" + child,
                    slash >= 0 || entry.directory(), Boolean::logicalOr);
        }
        Map<String, GitHubGitLogic.TreeEntry> known = new HashMap<>();
        for (GitHubGitLogic.TreeEntry entry : tree) known.put(entry.path(), entry);
        rows.clear();
        for (Map.Entry<String, Boolean> e : visible.entrySet()) {
            GitHubGitLogic.TreeEntry entry = known.get(e.getKey());
            rows.add(entry != null ? entry : new GitHubGitLogic.TreeEntry(e.getKey(), e.getValue()));
        }
        rows.sort((a, b) -> a.directory() != b.directory() ? (a.directory() ? -1 : 1)
                : a.path().compareToIgnoreCase(b.path()));
        rowAdapter.clear();
        for (GitHubGitLogic.TreeEntry row : rows) {
            String label = query.trim().isEmpty()
                    ? row.path().substring(row.path().lastIndexOf('/') + 1) : row.path();
            String detail = row.directory() || row.sha().length() < 7 ? ""
                    : "\n      " + GitHubGitLogic.size(row.size()) + " · " + row.sha().substring(0, 7);
            rowAdapter.add((row.directory() ? FOLDER_ROW : FILE_ROW) + label + detail);
        }
    }

    private void openRow(GitHubGitLogic.TreeEntry row) {
        if (!row.directory()) {
            loadFile(row.path());
            return;
        }
        openFolder(row.path());
    }

    private void loadFile(String path) {
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        showStatus(getString(R.string.github_git_loading));
        runIo(() -> {
            GitHubApi.FileContent file = api().readFile(repoName, path, branchName);
            ui(() -> {
                if (!repoName.equals(selectedRepo) || !branchName.equals(selectedBranch)) return;
                if (!isEditableText(file.content())) {
                    showStatus(getString(R.string.github_git_not_text));
                    return;
                }
                showEditor(path, file.sha(), file.content(), file.content());
                showStatus("");
            });
        });
    }

    /** Binary content would be damaged by a text round trip, so it is never opened or pushed. */
    private static boolean isEditableText(String content) {
        return content.length() <= MAX_EDIT_CHARS
                && content.indexOf('\u0000') < 0 && content.indexOf('\uFFFD') < 0;
    }

    private void askPath(int title, String initial, Consumer<String> use) {
        EditText path = field(R.string.github_git_new_path);
        path.setText(initial);
        new AlertDialog.Builder(this).setTitle(title).setView(path)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String value = path.getText().toString().trim();
                    if (isSafeRepoPath(value)) use.accept(value);
                    else showStatus(getString(R.string.github_git_bad_path));
                }).show();
    }

    /** Reads the picked phone files, any type, then asks where to put them. */
    private void onFilesPicked(List<Uri> uris) {
        if (uris == null || uris.isEmpty() || selectedRepo == null) return;
        showStatus(getString(R.string.github_git_reading));
        runIo(() -> {
            if (uris.size() > MAX_UPLOAD_FILES) throw new IOException(getString(R.string.github_git_too_large));
            Map<String, byte[]> files = new LinkedHashMap<>();
            int total = 0;
            for (Uri uri : uris) {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException(getString(R.string.github_git_bad_path));
                    byte[] data = readBytes(in, MAX_UPLOAD_BYTES - total);
                    total += data.length;
                    String name = displayName(uri);
                    if (files.put(name, data) != null) throw new IOException(getString(R.string.github_git_same_name, name));
                }
            }
            ui(() -> {
                showStatus("");
                askUpload(files);
            });
        });
    }

    private byte[] readBytes(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            output.write(buffer, 0, count);
            if (output.size() > limit) throw new IOException(getString(R.string.github_git_too_large));
        }
        return output.toByteArray();
    }

    private void askUpload(Map<String, byte[]> picked) {
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        LinearLayout box = column();
        EditText folder = field(R.string.github_git_folder_hint);
        folder.setText(currentPath);
        EditText message = field(R.string.github_git_commit_hint);
        message.setText("Upload " + (picked.size() == 1 ? picked.keySet().iterator().next() : picked.size() + " files"));
        TextView names = new TextView(this);
        names.setText(String.join("\n", picked.keySet()));
        names.setPadding(dpPx(16), dpPx(8), dpPx(16), 0);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(names);
        box.addView(folder);
        box.addView(message);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, dpPx(140)));
        new AlertDialog.Builder(this).setTitle(repoName + " / " + branchName).setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_action_push, (d, w) -> {
                    String dir = folder.getText().toString().trim();
                    if (dir.endsWith("/")) dir = dir.substring(0, dir.length() - 1);
                    Map<String, byte[]> files = new LinkedHashMap<>();
                    int replaced = 0;
                    for (Map.Entry<String, byte[]> e : picked.entrySet()) {
                        String path = dir.isEmpty() ? e.getKey() : dir + "/" + e.getKey();
                        if (!isSafeRepoPath(path)) {
                            showStatus(getString(R.string.github_git_bad_path));
                            return;
                        }
                        for (GitHubGitLogic.TreeEntry entry : tree) if (entry.path().equals(path)) replaced++;
                        files.put(path, e.getValue());
                    }
                    String text = message.getText().toString().trim();
                    if (text.isEmpty()) text = "Upload files";
                    confirmUpload(repoName, branchName, files, text, replaced);
                }).show();
    }

    private void confirmUpload(String repoName, String branchName, Map<String, byte[]> files,
                               String message, int replaced) {
        Runnable send = () -> {
            showStatus(getString(R.string.github_git_loading));
            runIo(() -> {
                api().commitFiles(repoName, branchName, files, message);
                ui(() -> {
                    if (repoName.equals(selectedRepo) && branchName.equals(selectedBranch)) {
                        loadTree(getString(R.string.github_git_push_done, files.size() == 1
                                ? files.keySet().iterator().next() : files.size() + " files"));
                    }
                });
            });
        };
        if (replaced == 0) {
            send.run();
            return;
        }
        new AlertDialog.Builder(this).setMessage(getString(R.string.github_git_replace_confirm, replaced))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_overwrite, (d, w) -> send.run())
                .show();
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {}
        return "upload.txt";
    }

    private void onDownloadTarget(Uri uri) {
        if (uri == null) return;
        String content = editor.getText().toString();
        runIo(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException(getString(R.string.github_git_bad_path));
                out.write(content.getBytes(StandardCharsets.UTF_8));
            }
            ui(() -> showStatus(getString(R.string.ai_saved)));
        });
    }

    // ---------------------------------------------------------------- commit

    private void askCommit() {
        if (pushing || filePath == null) return;
        final String path = filePath;
        EditText message = field(R.string.github_git_commit_hint);
        message.setText("Update " + path.substring(path.lastIndexOf('/') + 1));
        new AlertDialog.Builder(this).setTitle(selectedRepo + " / " + selectedBranch).setView(message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_action_push, (d, w) ->
                        push(path, fileSha, editor.getText().toString(), message.getText().toString()))
                .show();
    }

    private void push(String path, String sha, String content, String message) {
        if (pushing) return;
        pushing = true;
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        showStatus(getString(R.string.github_git_loading));
        runIo(() -> {
            try {
                String newSha = api().writeFile(repoName, path, branchName, content, sha, message);
                ui(() -> {
                    if (path.equals(filePath)) {
                        fileSha = newSha;
                        loadedContent = content;
                    }
                    loadTree(getString(R.string.github_git_push_done, path));
                });
            } catch (GitHubApi.GitHubApiException e) {
                if (!GitHubGitLogic.isShaConflictStatus(e.statusCode())) throw e;
                ui(() -> showConflict(path, content, message));
            } finally {
                ui(() -> pushing = false);
            }
        });
    }

    private void showConflict(String path, String content, String message) {
        if (!path.equals(filePath)) return;
        new AlertDialog.Builder(this)
                .setMessage(R.string.github_git_conflict)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_action_pull, (d, w) -> loadFile(path))
                .setNeutralButton(R.string.github_git_overwrite, (d, w) -> overwrite(path, content, message))
                .show();
    }

    /** Asks once more, then pushes on top of whatever SHA is latest. */
    private void overwrite(String path, String content, String message) {
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.github_git_force_confirm, path))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_overwrite, (d, w) -> runIo(() -> {
                    String latest = api().readFile(repoName, path, branchName).sha();
                    ui(() -> push(path, latest, content, message));
                }))
                .show();
    }

    // ---------------------------------------------------------------- helpers

    private boolean isSafeRepoPath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.indexOf('\\') >= 0) return false;
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) return false;
        }
        return true;
    }

    private GitHubApi api() {
        String token = new GitHubTokenStore(this).getToken();
        if (token.isEmpty()) throw new IllegalStateException(getString(R.string.github_git_no_token));
        return new GitHubApi(token);
    }

    @FunctionalInterface
    private interface IoTask {
        void run() throws Exception;
    }

    private void runIo(IoTask task) {
        io.execute(() -> {
            try { task.run(); }
            catch (Exception e) {
                ui(() -> showStatus(String.valueOf(e.getMessage())));
            }
        });
    }

    private void ui(Runnable action) {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) action.run();
        });
    }

    private void showStatus(String message) {
        status.setText(message);
    }

    private android.content.SharedPreferences prefs() {
        return getSharedPreferences("darkmp_github_git", MODE_PRIVATE);
    }

    private TextWatcher watcher(Runnable changed) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { changed.run(); }
            @Override public void afterTextChanged(Editable s) {}
        };
    }

    private EditText field(int hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setPadding(dpPx(16), dpPx(10), dpPx(16), dpPx(10));
        return field;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private Button flatButton(View.OnClickListener click) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setAllCaps(false);
        button.setSingleLine(true);
        button.setOnClickListener(click);
        return button;
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        builds.shutdown();
        editor.release();
        super.onDestroy();
    }
}
