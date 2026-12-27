package io.github.johntezali56.feature.git;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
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

import io.github.johntezali56.MPManager.R;

/** A terminal-style view of one workflow run that refreshes while the run is going. */
final class GitHubRunLog {
    private static final int POLL_SECONDS = 4;
    private static final int LOG_LINES = 300;
    private static final int LOG_ATTEMPTS = 3;
    private static final int TICK_MILLIS = 250;
    private static final String SPINNER = "\u280b\u2819\u2839\u2838\u283c\u2834\u2826\u2827\u2807\u280f";

    private static final int BACKGROUND = Color.rgb(13, 17, 23);
    private static final int PLAIN = Color.rgb(201, 209, 217);
    private static final int TITLE = Color.rgb(88, 166, 255);
    private static final int GOOD = Color.rgb(63, 185, 80);
    private static final int BAD = Color.rgb(248, 81, 73);
    private static final int BUSY = Color.rgb(210, 153, 34);
    private static final int WAITING = Color.rgb(110, 118, 129);

    private final AppCompatActivity activity;
    private final GitHubBuilds.Host host;
    private ScheduledExecutorService poller;
    private final Handler main = new Handler(Looper.getMainLooper());

    /** The latest answer from GitHub. Written and read on the main thread only. */
    private static final class Snapshot {
        String[] state;
        List<GitHubApi.Job> jobs;
        Map<Long, String> logs;
        boolean finished;
        long at;
        boolean failing;
        /** The step the view last scrolled to, so the reader's own scrolling is left alone. */
        String followed = "";
        int runningAt = -1;
        String running = "";
        int frame;
    }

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
        Snapshot snapshot = new Snapshot();
        Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing()) return;
                if (snapshot.state != null
                        && activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
                    update(scroll, text, snapshot);
                    if (snapshot.finished) {
                        if (run.label().startsWith("\u23f3")) {
                            dialog.setTitle(GitHubGitLogic.statusMark(snapshot.state[0], snapshot.state[1])
                                    + run.label().substring(1));
                        }
                        return;
                    }
                }
                main.postDelayed(this, TICK_MILLIS);
            }
        };
        dialog.setOnDismissListener(d -> {
            mine.shutdownNow();
            main.removeCallbacks(tick);
        });
        dialog.show();
        // Copy keeps the view open.
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText(run.label(), text.getText().toString()));
        });

        main.post(tick);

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
                Map<Long, String> copy = new HashMap<>(logs);
                main.post(() -> {
                    snapshot.state = state;
                    snapshot.jobs = jobs;
                    snapshot.logs = copy;
                    snapshot.finished = finished;
                    snapshot.failing = false;
                    snapshot.at = SystemClock.elapsedRealtime();
                });
                if (finished) mine.shutdown();
            } catch (Exception e) {
                // Keep what is on screen, say so in the view, and try again on the next turn.
                String message = String.valueOf(e.getMessage());
                main.post(() -> {
                    snapshot.failing = true;
                    if (snapshot.state == null && dialog.isShowing()) text.setText(message);
                });
            }
        }, 0, POLL_SECONDS, TimeUnit.SECONDS);
    }

    private void update(ScrollView scroll, TextView text, Snapshot snapshot) {
        // Replacing the text would drop what the reader is selecting.
        if (text.hasSelection()) return;
        CharSequence screen = render(snapshot);
        text.setText(screen);
        String follow = snapshot.finished ? "end" : snapshot.running;
        if (follow.isEmpty() || follow.equals(snapshot.followed)) return;
        snapshot.followed = follow;
        int offset = snapshot.finished ? screen.length() : snapshot.runningAt;
        scroll.post(() -> {
            if (text.getLayout() == null || offset < 0 || offset > text.length()) return;
            int y = text.getLayout().getLineTop(text.getLayout().getLineForOffset(offset));
            scroll.smoothScrollTo(0, Math.max(0, y - scroll.getHeight() / 2));
        });
    }

    private CharSequence render(Snapshot snapshot) {
        long now = System.currentTimeMillis();
        String spin = String.valueOf(SPINNER.charAt(snapshot.frame++ % SPINNER.length()));
        snapshot.running = "";
        snapshot.runningAt = -1;
        SpannableStringBuilder out = new SpannableStringBuilder();
        for (GitHubApi.Job job : snapshot.jobs) {
            add(out, "$ " + job.name() + "\n", TITLE);
            List<GitHubApi.Step> steps = job.steps();
            if (!"completed".equals(job.status()) && !steps.isEmpty()) {
                int done = 0;
                for (GitHubApi.Step step : steps) if ("completed".equals(step.status())) done++;
                long total = GitHubGitLogic.secondsBetween(steps.get(0).startedAt(), "", now);
                add(out, activity.getString(R.string.github_git_log_step, Math.min(done + 1, steps.size()),
                        steps.size(), total < 0 ? "" : GitHubGitLogic.clock(total)) + "\n", TITLE);
            }
            for (GitHubApi.Step step : steps) {
                boolean running = "in_progress".equals(step.status());
                boolean pending = !running && !"completed".equals(step.status());
                if (running) {
                    snapshot.running = job.id() + ":" + step.name();
                    snapshot.runningAt = out.length();
                }
                String mark = running ? spin : pending ? "\u00b7"
                        : GitHubGitLogic.statusMark(step.status(), step.conclusion());
                long took = pending ? -1 : GitHubGitLogic.secondsBetween(step.startedAt(),
                        running ? "" : step.completedAt(), now);
                add(out, "  " + mark + " " + step.name()
                        + (took < 0 ? "" : "  " + GitHubGitLogic.clock(took)) + "\n",
                        pending ? WAITING : color(step.status(), step.conclusion()));
            }
            String log = snapshot.logs.get(job.id());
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
        long age = (SystemClock.elapsedRealtime() - snapshot.at) / 1000;
        String[] state = snapshot.state;
        add(out, snapshot.finished
                ? GitHubGitLogic.statusMark(state[0], state[1]) + " " + state[1]
                : activity.getString(snapshot.failing ? R.string.github_git_log_slow
                        : R.string.github_git_log_updated, age),
                color(state[0], state[1]));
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
