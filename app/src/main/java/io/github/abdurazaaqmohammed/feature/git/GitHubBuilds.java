package io.github.abdurazaaqmohammed.feature.git;

import android.os.Environment;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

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
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;

/** GitHub Actions runs, workflow dispatch, and release/artifact downloads, shown as dialogs. */
final class GitHubBuilds {
    private static final long MONITOR_INTERVAL_SECONDS = 3;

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
    private final ScheduledExecutorService monitorTimer = Executors.newSingleThreadScheduledExecutor();
    private volatile boolean closed;

    GitHubBuilds(AppCompatActivity activity, Host host) {
        this.activity = activity;
        this.host = host;
    }

    void shutdown() {
        closed = true;
        monitorTimer.shutdownNow();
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

    /** Opens a monitor that refreshes run and job/step state until closed or completed. */
    private void showRun(String repo, GitHubApi.Item selected) {
        TextView output = new TextView(activity);
        output.setTextSize(13);
        output.setTextIsSelectable(true);
        output.setPadding(24, 16, 24, 16);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(output);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(selected.label())
                .setView(scroll)
                .setPositiveButton(R.string.github_git_artifacts, (d, w) -> showArtifacts(repo, selected.id()))
                .setNeutralButton("Cancel run", null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        Monitor monitor = new Monitor(repo, selected.id(), output, scroll, dialog);
        dialog.setOnDismissListener(d -> monitor.stop());
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                    cancelRun(repo, selected.id(), output));
            monitor.refresh();
        });
        dialog.show();
    }

    private final class Monitor {
        final String repo;
        final long runId;
        final TextView output;
        final ScrollView scroll;
        final AlertDialog dialog;
        volatile boolean stopped;
        volatile boolean inFlight;
        ScheduledFuture<?> next;

        Monitor(String repo, long runId, TextView output, ScrollView scroll, AlertDialog dialog) {
            this.repo = repo;
            this.runId = runId;
            this.output = output;
            this.scroll = scroll;
            this.dialog = dialog;
        }

        void refresh() {
            if (stopped || closed || inFlight || !dialog.isShowing()) return;
            inFlight = true;
            try {
                host.io(() -> {
                    try {
                        GitHubApi.Run run = host.api().getRun(repo, runId);
                        String steps = host.api().runSteps(repo, runId);
                        String summary = "Run #" + run.id()
                                + "\nStatus: " + run.status()
                                + (run.conclusion().isEmpty() ? "" : " (" + run.conclusion() + ")")
                                + "\nBranch: " + run.branch()
                                + "\nUpdated: " + run.updatedAt()
                                + (run.htmlUrl().isEmpty() ? "" : "\n" + run.htmlUrl())
                                + "\n\n" + steps;
                        host.ui(() -> {
                            if (stopped || !dialog.isShowing()) return;
                            output.setText(summary);
                            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
                            if ("completed".equals(run.status())) stop();
                        });
                    } catch (Exception e) {
                        host.ui(() -> {
                            if (!stopped && dialog.isShowing()) {
                                output.setText("Unable to refresh run #" + runId + "\n" + e.getMessage());
                                scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
                            }
                        });
                    } finally {
                        inFlight = false;
                        scheduleNext();
                    }
                });
            } catch (RejectedExecutionException e) {
                inFlight = false;
                stop();
            }
        }

        private void scheduleNext() {
            if (stopped || closed) return;
            try {
                next = monitorTimer.schedule(this::refresh, MONITOR_INTERVAL_SECONDS, TimeUnit.SECONDS);
            } catch (RejectedExecutionException ignored) {
                stop();
            }
        }

        void stop() {
            stopped = true;
            if (next != null) next.cancel(false);
        }
    }

    private void cancelRun(String repo, long runId, TextView output) {
        host.status(activity.getString(R.string.github_git_loading));
        host.io(() -> {
            try {
                host.api().cancelRun(repo, runId);
                host.ui(() -> {
                    host.status("");
                    output.setText("Cancellation requested for run #" + runId + ". Waiting for GitHub to update its status…");
                });
            } catch (Exception e) {
                host.ui(() -> {
                    host.status("");
                    output.setText("Unable to cancel run #" + runId + "\n" + e.getMessage());
                });
            }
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
