package io.github.abdurazaaqmohammed.feature.git;

import android.text.InputType;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Open issues and pull requests: read the thread, comment, and merge after a confirmation. */
final class GitHubIssues {
    private final AppCompatActivity activity;
    private final GitHubBuilds.Host host;

    GitHubIssues(AppCompatActivity activity, GitHubBuilds.Host host) {
        this.activity = activity;
        this.host = host;
    }

    void show(String repo) {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            List<GitHubApi.Item> issues = host.api().listIssues(repo);
            host.ui(() -> {
                host.status(issues.isEmpty() ? activity.getString(R.string.github_git_no_issues) : "");
                if (issues.isEmpty()) return;
                String[] labels = issues.stream().map(GitHubApi.Item::label).toArray(String[]::new);
                new AlertDialog.Builder(activity).setTitle(R.string.github_git_issues)
                        .setItems(labels, (d, w) -> open(repo, issues.get(w)))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    /** For issues the item's id is the issue number and asset marks a pull request. */
    private void open(String repo, GitHubApi.Item issue) {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            String thread = host.api().issueThread(repo, issue.id());
            host.ui(() -> {
                host.status("");
                AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                        .setTitle(issue.label()).setMessage(thread)
                        .setPositiveButton(R.string.github_git_comment, (d, w) -> askComment(repo, issue))
                        .setNegativeButton(android.R.string.cancel, null);
                if (issue.asset()) {
                    dialog.setNeutralButton(R.string.github_git_merge, (d, w) -> confirmMerge(repo, issue));
                }
                dialog.show();
            });
        });
    }

    private void askComment(String repo, GitHubApi.Item issue) {
        EditText text = new EditText(activity);
        text.setHint(R.string.github_git_comment_hint);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        text.setMaxLines(8);
        new AlertDialog.Builder(activity).setTitle(R.string.github_git_comment).setView(text)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String body = text.getText().toString().trim();
                    if (body.isEmpty()) return;
                    host.io(() -> {
                        host.api().comment(repo, issue.id(), body);
                        host.ui(() -> open(repo, issue));
                    });
                }).show();
    }

    private void confirmMerge(String repo, GitHubApi.Item issue) {
        new AlertDialog.Builder(activity)
                .setMessage(activity.getString(R.string.github_git_merge_confirm, issue.label()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.github_git_merge, (d, w) -> {
                    host.status(activity.getString(R.string.github_git_loading));
                    host.io(() -> {
                        host.api().merge(repo, issue.id());
                        host.ui(() -> host.status(activity.getString(R.string.github_git_merged)));
                    });
                }).show();
    }
}
