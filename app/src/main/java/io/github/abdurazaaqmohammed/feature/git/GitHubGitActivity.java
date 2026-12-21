package io.github.abdurazaaqmohammed.feature.git;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Standalone, non-AI GitHub repository browser and mobile Contents API editor. */
public final class GitHubGitActivity extends AppCompatActivity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<GitHubGitLogic.Repository> repositories = new ArrayList<>();
    private final List<GitHubGitLogic.TreeEntry> tree = new ArrayList<>();
    private LinearLayout repoRows, treeRows;
    private EditText repoSearch, pathSearch, editor, commitMessage;
    private Spinner branchSpinner;
    private TextView status, fileTitle;
    private Button upButton;
    private String selectedRepo, selectedBranch, currentPath = "", currentFilePath, currentFileSha;
    private boolean ignoreBranchSelection;
    private ActivityResultLauncher<String[]> openLocalFile;
    private ActivityResultLauncher<String> createDownloadFile;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        openLocalFile = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::openLocalFilePicked);
        createDownloadFile = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/plain"), this::onDownloadTarget);
        buildScreen();
        String lastRepo = prefs().getString("last_repo", "");
        if (!lastRepo.isEmpty()) selectedRepo = lastRepo;
        loadRepositories();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle(R.string.github_git_title);
        toolbar.setNavigationIcon(android.R.drawable.ic_media_previous);
        toolbar.setNavigationOnClickListener(v -> finish());
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(56)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(8), dp(14), dp(24));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        label(body, "Repository");
        repoSearch = input(R.string.github_git_repo_search, false);
        body.addView(repoSearch);
        repoRows = column();
        body.addView(repoRows);
        repoSearch.addTextChangedListener(watcher(this::renderRepositories));

        label(body, "Branch");
        branchSpinner = new Spinner(this);
        body.addView(branchSpinner);
        branchSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (ignoreBranchSelection || position < 0 || position >= parent.getCount()) return;
                Object value = parent.getItemAtPosition(position);
                String next = String.valueOf(value);
                if (!next.equals(selectedBranch)) {
                    selectedBranch = next;
                    prefs().edit().putString("last_branch_" + selectedRepo, selectedBranch).apply();
                    currentPath = "";
                    currentFilePath = null;
                    currentFileSha = null;
                    editor.setText("");
                    fileTitle.setText("No file selected");
                    loadTree();
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        label(body, "Repository files");
        LinearLayout pathRow = new LinearLayout(this);
        pathRow.setOrientation(LinearLayout.HORIZONTAL);
        upButton = button("Up", v -> {
            if (currentPath.isEmpty()) return;
            int slash = currentPath.lastIndexOf('/');
            currentPath = slash < 0 ? "" : currentPath.substring(0, slash);
            renderTree();
        });
        pathRow.addView(upButton, new LinearLayout.LayoutParams(dp(64), -2));
        pathSearch = input(R.string.github_git_path_search, false);
        pathRow.addView(pathSearch, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(pathRow);
        treeRows = column();
        body.addView(treeRows);
        pathSearch.addTextChangedListener(watcher(this::renderTree));

        label(body, "Selected file");
        fileTitle = new TextView(this);
        fileTitle.setText("No file selected");
        body.addView(fileTitle);
        editor = input(0, false);
        editor.setHint("Tap a file above or create a new file");
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setSingleLine(false);
        editor.setMinLines(9);
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        body.addView(editor, new LinearLayout.LayoutParams(-1, dp(260)));

        commitMessage = input(R.string.github_git_commit_hint, false);
        body.addView(commitMessage);

        actionRow(body,
                button(getString(R.string.github_git_action_refresh), v -> refresh()),
                button(getString(R.string.github_git_action_pull), v -> pullCurrentFile()));
        actionRow(body,
                button(getString(R.string.github_git_action_new), v -> createNewFile()),
                button(getString(R.string.github_git_action_upload), v -> openLocalFile.launch(new String[]{"text/*", "application/json", "application/xml", "application/javascript", "application/x-yaml"})));
        actionRow(body,
                button(getString(R.string.github_git_action_download), v -> downloadCurrentFile()),
                button(getString(R.string.github_git_action_push), v -> pushCurrentFile()));
        status = new TextView(this);
        status.setPadding(0, dp(10), 0, 0);
        body.addView(status);
        setContentView(root);
    }

    private void loadRepositories() {
        showStatus("Loading repositories…");
        runIo(() -> {
            List<GitHubGitLogic.Repository> result = api().listRepositories();
            runOnUiThread(() -> {
                repositories.clear();
                repositories.addAll(result);
                renderRepositories();
                if (repositories.isEmpty()) showStatus(getString(R.string.github_git_no_repos));
                else {
                    GitHubGitLogic.Repository preferred = null;
                    for (GitHubGitLogic.Repository r : repositories) {
                        if (r.fullName().equals(selectedRepo)) preferred = r;
                    }
                    if (preferred == null) preferred = repositories.get(0);
                    selectRepository(preferred);
                }
            });
        });
    }

    private void renderRepositories() {
        if (repoRows == null) return;
        repoRows.removeAllViews();
        List<GitHubGitLogic.Repository> filtered =
                GitHubGitLogic.filterRepositories(repositories, repoSearch.getText().toString());
        for (GitHubGitLogic.Repository repo : filtered) {
            String title = repo.fullName() + (repo.isPrivate() ? "  •  Private" : "");
            Button row = button(title, v -> selectRepository(repo));
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            repoRows.addView(row);
        }
    }

    private void selectRepository(GitHubGitLogic.Repository repo) {
        selectedRepo = repo.fullName();
        selectedBranch = repo.defaultBranch();
        currentPath = "";
        currentFilePath = null;
        currentFileSha = null;
        if (editor != null) editor.setText("");
        if (fileTitle != null) fileTitle.setText("No file selected");
        final String repoName = selectedRepo;
        prefs().edit().putString("last_repo", repoName).apply();
        showStatus("Loading branches for " + repoName + "…");
        runIo(() -> {
            List<String> branches = api().listBranches(repoName);
            String remembered = prefs().getString("last_branch_" + repoName, repo.defaultBranch());
            String chosen = branches.contains(remembered) ? remembered
                    : branches.contains(repo.defaultBranch()) ? repo.defaultBranch()
                    : branches.isEmpty() ? repo.defaultBranch() : branches.get(0);
            runOnUiThread(() -> {
                if (!repoName.equals(selectedRepo)) return;
                selectedBranch = chosen;
                ignoreBranchSelection = true;
                branchSpinner.setAdapter(new ArrayAdapter<>(this,
                        android.R.layout.simple_spinner_dropdown_item, branches));
                int index = branches.indexOf(chosen);
                if (index >= 0) branchSpinner.setSelection(index);
                ignoreBranchSelection = false;
                prefs().edit().putString("last_branch_" + repoName, selectedBranch).apply();
                loadTree();
            });
        });
    }

    private void loadTree() {
        if (selectedRepo == null || selectedBranch == null) return;
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        showStatus("Refreshing " + repoName + " / " + branchName + "…");
        runIo(() -> {
            List<GitHubGitLogic.TreeEntry> result = api().listTree(repoName, branchName);
            runOnUiThread(() -> {
                if (!repoName.equals(selectedRepo) || !branchName.equals(selectedBranch)) return;
                tree.clear();
                tree.addAll(result);
                renderTree();
                showStatus(result.size() + " repository paths loaded");
            });
        });
    }

    private void renderTree() {
        if (treeRows == null) return;
        treeRows.removeAllViews();
        if (upButton != null) upButton.setEnabled(!currentPath.isEmpty());
        String query = pathSearch == null ? "" : pathSearch.getText().toString();
        List<GitHubGitLogic.TreeEntry> filtered = GitHubGitLogic.filterTree(tree, currentPath, query);
        LinkedHashMap<String, Boolean> visible = new LinkedHashMap<>();
        for (GitHubGitLogic.TreeEntry entry : filtered) {
            String path = entry.path();
            if (query.trim().isEmpty()) {
                String relative = currentPath.isEmpty() ? path : path.substring(Math.min(path.length(), currentPath.length() + 1));
                if (relative.isEmpty()) continue;
                int slash = relative.indexOf('/');
                String child = slash < 0 ? relative : relative.substring(0, slash);
                String full = currentPath.isEmpty() ? child : currentPath + "/" + child;
                boolean directory = slash >= 0 || entry.directory();
                visible.put(full, directory);
            } else {
                visible.put(path, entry.directory());
            }
        }
        if (visible.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.github_git_no_files);
            treeRows.addView(empty);
            return;
        }
        for (String path : visible.keySet()) {
            boolean directory = visible.get(path);
            String name = path.substring(path.lastIndexOf('/') + 1);
            Button row = button((directory ? "📁  " : "📄  ") + name, v -> {
                if (directory) {
                    currentPath = path;
                    renderTree();
                } else {
                    loadFile(path);
                }
            });
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            treeRows.addView(row);
        }
    }

    private void loadFile(String path) {
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        showStatus("Pulling " + path + "…");
        runIo(() -> {
            GitHubApi.FileContent file = api().readFile(repoName, path, branchName);
            runOnUiThread(() -> {
                if (!repoName.equals(selectedRepo) || !branchName.equals(selectedBranch)) return;
                currentFilePath = path;
                currentFileSha = file.sha();
                fileTitle.setText(path);
                editor.setText(file.content());
                showStatus(getString(R.string.github_git_file_loaded, path));
            });
        });
    }

    private void pullCurrentFile() {
        if (currentFilePath == null) {
            showStatus("Select a repository file first.");
            return;
        }
        loadFile(currentFilePath);
    }

    private void createNewFile() {
        EditText path = input(R.string.github_git_new_path, false);
        new AlertDialog.Builder(this).setTitle(R.string.github_git_action_new)
                .setView(path)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Create", (d, w) -> {
                    String value = path.getText().toString().trim();
                    if (!isSafeRepoPath(value)) {
                        showStatus("Enter a valid repository-relative file path.");
                        return;
                    }
                    currentFilePath = value;
                    currentFileSha = null;
                    fileTitle.setText(value + "  •  New file");
                    editor.setText("");
                    showStatus("New file ready. Edit it, then Push.");
                }).show();
    }

    private void openLocalFilePicked(Uri uri) {
        if (uri == null) return;
        runIo(() -> {
            String content;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IllegalStateException("Could not open selected file.");
                content = new String(readFully(in), StandardCharsets.UTF_8);
            }
            String name = displayName(uri);
            runOnUiThread(() -> askUploadPath(name, content));
        });
    }

    private byte[] readFully(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toByteArray();
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {}
        String last = uri.getLastPathSegment();
        return last == null ? "upload.txt" : last;
    }

    private void askUploadPath(String name, String content) {
        EditText path = input(R.string.github_git_upload_path, false);
        path.setText(name);
        new AlertDialog.Builder(this).setTitle(R.string.github_git_action_upload)
                .setView(path)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Use path", (d, w) -> {
                    String value = path.getText().toString().trim();
                    if (!isSafeRepoPath(value)) {
                        showStatus("Enter a valid repository-relative file path.");
                        return;
                    }
                    currentFilePath = value;
                    currentFileSha = null;
                    fileTitle.setText(value + "  •  New upload");
                    editor.setText(content);
                    showStatus("Local file loaded. Push to add it to GitHub.");
                }).show();
    }

    private void downloadCurrentFile() {
        if (currentFilePath == null) {
            showStatus("Select or create a file first.");
            return;
        }
        String name = currentFilePath.substring(currentFilePath.lastIndexOf('/') + 1);
        createDownloadFile.launch(name.isEmpty() ? "download.txt" : name);
    }

    private void onDownloadTarget(Uri uri) {
        if (uri == null) return;
        String content = editor.getText().toString();
        runIo(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IllegalStateException("Could not create the device file.");
                out.write(content.getBytes(StandardCharsets.UTF_8));
            }
            runOnUiThread(() -> showStatus("Downloaded edited content to device."));
        });
    }

    private void pushCurrentFile() {
        if (selectedRepo == null || selectedBranch == null || currentFilePath == null) {
            showStatus("Select a repository, branch and file first.");
            return;
        }
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        final String path = currentFilePath;
        final String content = editor.getText().toString();
        final String sha = currentFileSha;
        final String message = commitMessage.getText().toString();
        showStatus("Pushing " + path + "…");
        runIo(() -> {
            try {
                api().writeFile(repoName, path, branchName, content, sha, message);
                GitHubApi.FileContent saved = api().readFile(repoName, path, branchName);
                runOnUiThread(() -> {
                    if (!repoName.equals(selectedRepo) || !branchName.equals(selectedBranch)
                            || !path.equals(currentFilePath)) return;
                    currentFileSha = saved.sha();
                    showStatus(getString(R.string.github_git_push_done, path));
                    loadTree();
                });
            } catch (GitHubApi.GitHubApiException e) {
                if (GitHubGitLogic.isShaConflictStatus(e.statusCode())) {
                    runOnUiThread(() -> {
                        if (repoName.equals(selectedRepo) && branchName.equals(selectedBranch)
                                && path.equals(currentFilePath)) showShaConflict(path, content);
                    });
                } else throw e;
            }
        });
    }

    private void showShaConflict(String path, String localContent) {
        new AlertDialog.Builder(this)
                .setTitle("SHA conflict")
                .setMessage(R.string.github_git_conflict)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Reload Latest", (d, w) -> loadFile(path))
                .setNeutralButton("Force Overwrite", (d, w) ->
                        new AlertDialog.Builder(this)
                                .setTitle("Confirm overwrite")
                                .setMessage(getString(R.string.github_git_force_confirm, path))
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton("Overwrite", (dialog, which) -> forceOverwrite(path, localContent))
                                .show())
                .show();
    }

    private void forceOverwrite(String path, String localContent) {
        final String repoName = selectedRepo;
        final String branchName = selectedBranch;
        final String message = commitMessage.getText().toString();
        showStatus("Fetching latest SHA before overwrite…");
        runIo(() -> {
            GitHubApi.FileContent latest = api().readFile(repoName, path, branchName);
            api().writeFile(repoName, path, branchName, localContent, latest.sha(), message);
            GitHubApi.FileContent saved = api().readFile(repoName, path, branchName);
            runOnUiThread(() -> {
                if (!repoName.equals(selectedRepo) || !branchName.equals(selectedBranch)) return;
                currentFilePath = path;
                currentFileSha = saved.sha();
                editor.setText(localContent);
                fileTitle.setText(path);
                showStatus(getString(R.string.github_git_push_done, path));
                loadTree();
            });
        });
    }

    private void refresh() {
        if (selectedRepo == null) loadRepositories();
        else {
            loadRepositories();
        }
    }

    private boolean isSafeRepoPath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.indexOf('\\') >= 0) return false;
        for (String segment : path.split("/")) {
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
                runOnUiThread(() -> showStatus(String.valueOf(e.getMessage())));
            }
        });
    }

    private void showStatus(String message) {
        if (status != null) status.setText(message == null ? "" : message);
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

    private EditText input(int hint, boolean password) {
        EditText field = new EditText(this);
        if (hint != 0) field.setHint(hint);
        field.setSingleLine(true);
        field.setPadding(dp(12), dp(8), dp(12), dp(8));
        if (password) field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return field;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void label(LinearLayout parent, String value) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(14);
        label.setPadding(0, dp(12), 0, dp(4));
        parent.addView(label);
    }

    private Button button(String title, View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setMinHeight(dp(44));
        button.setOnClickListener(click);
        return button;
    }

    private void actionRow(LinearLayout parent, Button first, Button second) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(first, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(second, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
