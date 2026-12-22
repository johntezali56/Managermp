package io.github.abdurazaaqmohammed.feature.js.ai;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Sends one prepared request and returns the reply text. Blocking: call it off the main thread. */
public final class AiClient {
    private AiClient() {}

    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build();

    public static String ask(AiConfig config, String system, String user) {
        return send(config, AiRequests.build(config, system, user), false);
    }

    public static String chat(AiConfig config, String system, java.util.List<AiChat.Turn> turns) {
        return send(config, AiRequests.chat(config, system, turns), true);
    }

    private static String send(AiConfig config, AiRequests.Request r, boolean chat) {
        Request.Builder rb = new Request.Builder().url(r.url)
                .post(RequestBody.create(r.body, MediaType.parse("application/json")));
        for (Map.Entry<String, String> h : r.headers.entrySet()) rb.header(h.getKey(), h.getValue());
        try (Response resp = HTTP.newCall(rb.build()).execute()) {
            String body = resp.body() == null ? "" : resp.body().string();
            return chat ? AiRequests.parseChat(config.provider, resp.code(), body)
                    : AiRequests.parse(config.provider, resp.code(), body);
        } catch (IOException e) {
            throw new AiRequests.AiException("Network error: " + e.getClass().getSimpleName());
        }
    }
}
