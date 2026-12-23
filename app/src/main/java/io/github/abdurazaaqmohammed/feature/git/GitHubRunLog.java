package io.github.abdurazaaqmohammed.feature.git;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;

/** A terminal-style view of one workflow run that refreshes while the run is going. */
final class GitHubRunLog {
    private static final int POLL_SECONDS = 4;
    private static final int LOG_LINES = 300;
    private static final int LOG_ATTEMPTS = 3;

    private static final int BACKGROUND = Color.rgb(13, 17, 23);
    private static final int PLAIN = Color.rgb(201, 209, 217);
    private static final int TITLE = Color.rgb(88, 166, 255);
    private static final int GOOD = Color.rgb(63, 185, 80);
    private static final int BAD = Color.rgb(248, 81, 73);
    private static final int BUSY = Color.rgb(210, 153, 34);

    private final AppCompatActivity activity;
    private final GitHubBuilds.Host host;
    private ScheduledExecutorService poller;

    GitHubRunLog(AppCompatActivity activity, GitHubBuilds.Host host) {
        this.activity = activity;
        this.host = host;
    }

    void shutdown() {
        if (poller != null) poller.shutdownNow();
        poller = null;
    }

    void show(String repo, GitHubApi.Item run, Runnable artifacts) {
        shutdown();
        TextView text = new TextView(activity);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(11);
        text.setTextColor(PLAIN);
        text.setTextIsSelectable(true);
        int pad = (int) (12 * activity.getResources().getDisplayMetrics().density);
        text.setPadding(pad, pad, pad, pad);
        text.setText(R.string.github_git_loading);
        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(BACKGROUND);
        scroll.setFillViewport(true);
        scroll.addView(text);

        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(run.label()).setView(scroll)
                .setPositiveButton(R.string.github_git_artifacts, (d, w) -> artifacts.run())
                .setNeutralButton(android.R.string.copy, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        ScheduledExecutorService mine = Executors.newSingleThreadScheduledExecutor();
        poller = mine;
        dialog.setOnDismissListener(d -> mine.shutdownNow());
        dialog.show();
        // Copy keeps the view open.
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText(run.label(), text.getText().toString()));
        });

        GitHubApi api = host.api();
        // Both maps are only touched on the polling thread.
        Map<Long, String> logs = new HashMap<>();
        Map<Long, Integer> attempts = new HashMap<>();
        mine.scheduleWithFixedDelay(() -> {
            if (!activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) return;
            try {
                String[] state = api.runState(repo, run.id());
                List<GitHubApi.Job> jobs = api.listJobs(repo, run.id());
                boolean waiting = false;
                for (GitHubApi.Job job : jobs) {
                    if (!"completed".equals(job.status()) || "skipped".equals(job.conclusion())
                            || logs.containsKey(job.id())) {
                        continue;
                    }
                    try {
                        logs.put(job.id(), api.jobLog(repo, job.id(), LOG_LINES));
                    } catch (Exception e) {
                        int tried = attempts.merge(job.id(), 1, Integer::sum);
                        if (tried >= LOG_ATTEMPTS) logs.put(job.id(), String.valueOf(e.getMessage()));
                        else waiting = true;
                    }
                }
                boolean finished = "completed".equals(state[0]) && !waiting;
                CharSequence screen = render(state, jobs, logs, finished);
                activity.runOnUiThread(() -> update(dialog, scroll, text, screen));
                if (finished) mine.shutdown();
            } catch (Exception e) {
                // Keep what is on screen and try again on the next turn.
                String message = String.valueOf(e.getMessage());
                activity.runOnUiThread(() -> {
                    if (dialog.isShowing()) host.status(message);
                });
            }
        }, 0, POLL_SECONDS, TimeUnit.SECONDS);
    }

    private void update(AlertDialog dialog, ScrollView scroll, TextView text, CharSequence screen) {
        if (!dialog.isShowing()) return;
        // Follow new output only if the reader has not scrolled up.
        boolean atEnd = scroll.getScrollY() + scroll.getHeight() >= text.getHeight() - scroll.getHeight() / 4;
        text.setText(screen);
        if (atEnd) scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    private CharSequence render(String[] state, List<GitHubApi.Job> jobs, Map<Long, String> logs,
                                boolean finished) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        for (GitHubApi.Job job : jobs) {
            add(out, "$ " + job.name() + "\n", TITLE);
            String log = logs.get(job.id());
            for (GitHubApi.Step step : job.steps()) {
                add(out, "  " + GitHubGitLogic.statusMark(step.status(), step.conclusion()) + " "
                        + step.name() + "\n", color(step.status(), step.conclusion()));
            }
            if (log != null) {
                add(out, "\n", PLAIN);
                for (String line : log.split("\n")) {
                    add(out, line + "\n", GitHubGitLogic.isErrorLine(line) ? BAD : PLAIN);
                }
            } else if (!"completed".equals(job.status())) {
                add(out, activity.getString(R.string.github_git_log_later) + "\n", BUSY);
            }
            add(out, "\n", PLAIN);
        }
        add(out, finished
                ? GitHubGitLogic.statusMark(state[0], state[1]) + " " + state[1]
                : activity.getString(R.string.github_git_log_live), color(state[0], state[1]));
        return out;
    }

    private static int color(String status, String conclusion) {
        if (!"completed".equals(status)) return BUSY;
        if ("success".equals(conclusion)) return GOOD;
        return "failure".equals(conclusion) || "timed_out".equals(conclusion) ? BAD : PLAIN;
    }

    private static void add(SpannableStringBuilder out, String text, int color) {
        int start = out.length();
        out.append(text);
        out.setSpan(new ForegroundColorSpan(color), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
