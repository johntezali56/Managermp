package io.github.abdurazaaqmohammed.feature.git;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Personal gists: list, view, create, edit and copy. */
final class GitHubGists {
    private final AppCompatActivity activity;
    private final GitHubBuilds.Host host;

    GitHubGists(AppCompatActivity activity, GitHubBuilds.Host host) {
        this.activity = activity;
        this.host = host;
    }

    void show() {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            List<GitHubApi.Gist> gists = host.api().listGists();
            host.ui(() -> {
                host.status("");
                String[] labels = gists.stream().map(GitHubApi.Gist::label).toArray(String[]::new);
                new AlertDialog.Builder(activity).setTitle(R.string.github_git_gists)
                        .setItems(labels, (d, w) -> pickFile(gists.get(w)))
                        .setPositiveButton(R.string.github_git_new_gist, (d, w) -> askNew())
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    private void pickFile(GitHubApi.Gist gist) {
        List<String> files = gist.files();
        if (files.isEmpty()) return;
        if (files.size() == 1) {
            open(gist.id(), files.get(0));
            return;
        }
        new AlertDialog.Builder(activity).setTitle(gist.label())
                .setItems(files.toArray(new String[0]), (d, w) -> open(gist.id(), files.get(w)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void open(String id, String file) {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            String content = host.api().gistFile(id, file);
            host.ui(() -> {
                host.status("");
                EditText editor = field(0, content, 16);
                new AlertDialog.Builder(activity).setTitle(file).setView(editor)
                        .setPositiveButton(R.string.github_git_save_gist,
                                (d, w) -> save(id, file, editor.getText().toString()))
                        .setNeutralButton(R.string.github_git_copy, (d, w) -> copy(file, editor.getText().toString()))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    private void save(String id, String file, String content) {
        if (content.isEmpty()) return;
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            host.api().updateGist(id, file, content);
            host.ui(() -> host.status(activity.getString(R.string.github_git_gist_saved)));
        });
    }

    private void copy(String file, String content) {
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText(file, content));
        host.status(activity.getString(R.string.github_git_copied));
    }

    /** New gists are always secret; they can be made public on the web. */
    private void askNew() {
        EditText name = field(R.string.github_git_gist_name, "", 1);
        EditText content = field(R.string.github_git_gist_content, "", 10);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.addView(name);
        form.addView(content);
        new AlertDialog.Builder(activity).setTitle(R.string.github_git_new_gist).setView(form)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String file = name.getText().toString().trim();
                    String text = content.getText().toString();
                    if (file.isEmpty() || text.isEmpty()) return;
                    host.status(activity.getString(R.string.github_git_loading));
                    host.io(() -> {
                        host.api().createGist(file, text);
                        host.ui(this::show);
                    });
                }).show();
    }

    private EditText field(int hint, String text, int lines) {
        EditText field = new EditText(activity);
        if (hint != 0) field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (lines > 1 ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        if (lines > 1) field.setMaxLines(lines);
        field.setText(text);
        return field;
    }
}
