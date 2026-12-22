package io.github.abdurazaaqmohammed.feature.js.ai;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The one conversation, kept while the app is running so leaving the screen loses nothing.
 * Touch it from the main thread only.
 */
final class AiChatSession {
    static final List<AiChat.Turn> turns = new ArrayList<>();
    static boolean waiting;
    static String error = "";
    static String unsent = "";
    static Runnable listener;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static int generation;

    private AiChatSession() {}

    static void send(AiConfig config, String text) {
        turns.add(new AiChat.Turn("user", text));
        waiting = true;
        error = "";
        List<AiChat.Turn> request = AiChat.recent(turns, AiChat.MAX_HISTORY_CHARS);
        int mine = generation;
        IO.execute(() -> {
            String reply = null;
            String failure = "";
            try {
                reply = AiClient.chat(config, AiChat.SYSTEM, request);
            } catch (RuntimeException e) {
                failure = String.valueOf(e.getMessage());
            }
            String answer = reply;
            String problem = failure;
            MAIN.post(() -> {
                if (mine != generation) return;
                waiting = false;
                if (answer != null) {
                    turns.add(new AiChat.Turn("assistant", answer));
                } else {
                    // Give the question back so it can be sent again.
                    unsent = turns.remove(turns.size() - 1).text();
                    error = problem;
                }
                if (listener != null) listener.run();
            });
        });
    }

    static void clear() {
        generation++;
        turns.clear();
        waiting = false;
        error = "";
        unsent = "";
    }
}
