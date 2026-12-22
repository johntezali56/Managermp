package io.github.abdurazaaqmohammed.feature.git;

import android.os.Environment;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.abdurazaaqmohammed.MPManager.R;

/** GitHub Actions runs, workflow dispatch, and release/artifact downloads, shown as dialogs. */
final class GitHubBuilds {
    /** What the screen lends to these dialogs. */
    interface Host {
        GitHubApi api();
        void io(IoTask task);
        void ui(Runnable action);
        void status(String message);
    }

    interface IoTask {
        void run() throws Exception;
    }

    private final AppCompatActivity activity;
    private final Host host;
    private final ExecutorService downloads = Executors.newSingleThreadExecutor();

    GitHubBuilds(AppCompatActivity activity, Host host) {
        this.activity = activity;
        this.host = host;
    }

    void shutdown() {
        downloads.shutdownNow();
    }

    void showRuns(String repo, String branch) {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            List<GitHubApi.Item> runs = host.api().listRuns(repo);
            host.ui(() -> {
                host.status(runs.isEmpty() ? activity.getString(R.string.github_git_no_runs) : "");
                new AlertDialog.Builder(activity).setTitle(R.string.github_git_actions)
                        .setItems(labels(runs), (d, w) -> showRun(repo, runs.get(w)))
                        .setPositiveButton(R.string.github_git_run_workflow, (d, w) -> pickWorkflow(repo, branch))
                        .setNeutralButton(R.string.github_git_action_refresh, (d, w) -> showRuns(repo, branch))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    /** Jobs and their steps, which is enough to see where a build failed. */
    private void showRun(String repo, GitHubApi.Item run) {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            String steps = host.api().runSteps(repo, run.id());
            host.ui(() -> {
                host.status("");
                new AlertDialog.Builder(activity).setTitle(run.label()).setMessage(steps)
                        .setPositiveButton(R.string.github_git_artifacts, (d, w) -> showArtifacts(repo, run.id()))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    private void pickWorkflow(String repo, String branch) {
        host.io(() -> {
            List<GitHubApi.Item> workflows = host.api().listWorkflows(repo);
            host.ui(() -> new AlertDialog.Builder(activity)
                    .setTitle(activity.getString(R.string.github_git_run_on, branch))
                    .setItems(labels(workflows), (d, w) -> host.io(() -> {
                        host.api().dispatchWorkflow(repo, workflows.get(w).id(), branch);
                        host.ui(() -> host.status(activity.getString(R.string.github_git_run_started)));
                    }))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show());
        });
    }

    void showReleasesAndArtifacts(String repo) {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            List<GitHubApi.Item> files = new ArrayList<>(host.api().listArtifacts(repo, 0));
            files.addAll(host.api().listReleaseAssets(repo));
            host.ui(() -> showFiles(repo, files));
        });
    }

    private void showArtifacts(String repo, long runId) {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            List<GitHubApi.Item> files = host.api().listArtifacts(repo, runId);
            host.ui(() -> showFiles(repo, files));
        });
    }

    private void showFiles(String repo, List<GitHubApi.Item> files) {
        host.status(files.isEmpty() ? activity.getString(R.string.github_git_no_downloads) : "");
        if (files.isEmpty()) return;
        new AlertDialog.Builder(activity).setTitle(R.string.github_git_releases)
                .setItems(labels(files), (d, w) -> download(repo, files.get(w)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Saves into the phone's Download folder without ever replacing an existing file. */
    private void download(String repo, GitHubApi.Item item) {
        host.status(activity.getString(R.string.github_git_downloading, 0));
        downloads.execute(() -> {
            File part = null;
            try {
                File folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException(folder.getPath());
                part = File.createTempFile("github", ".part", folder);
                try (InputStream in = host.api().openDownload(repo, item);
                     OutputStream out = Files.newOutputStream(part.toPath())) {
                    byte[] buffer = new byte[65536];
                    long total = 0, shown = 0;
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
                        out.write(buffer, 0, count);
                        total += count;
                        if (total - shown >= 1 << 20) {
                            shown = total;
                            int megabytes = (int) (total >> 20);
                            host.ui(() -> host.status(activity.getString(R.string.github_git_downloading, megabytes)));
                        }
                    }
                }
                File target = unused(folder, GitHubGitLogic.safeFileName(item.fileName()));
                Files.move(part.toPath(), target.toPath());
                String path = target.getPath();
                host.ui(() -> {
                    host.status("");
                    new AlertDialog.Builder(activity)
                            .setMessage(activity.getString(R.string.github_git_saved_to, path))
                            .setPositiveButton(android.R.string.ok, null).show();
                });
            } catch (Exception e) {
                if (part != null && part.exists() && !part.delete()) part.deleteOnExit();
                host.ui(() -> host.status(String.valueOf(e.getMessage())));
            }
        });
    }

    private static File unused(File folder, String name) {
        File target = new File(folder, name);
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; target.exists(); i++) target = new File(folder, stem + "-" + i + ext);
        return target;
    }

    private static String[] labels(List<GitHubApi.Item> items) {
        return items.stream().map(GitHubApi.Item::label).toArray(String[]::new);
    }
}
