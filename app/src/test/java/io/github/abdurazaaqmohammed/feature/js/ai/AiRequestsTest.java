package io.github.abdurazaaqmohammed.feature.js.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONObject;
import org.junit.Test;

public class AiRequestsTest {
    @Test
    public void cloudflareUsesAccountUrlAndBearer() throws Exception {
        AiConfig c = new AiConfig(AiProvider.CLOUDFLARE, "acc123", "tok", "");
        AiRequests.Request r = AiRequests.build(c, "sys", "code");
        assertEquals("https://api.cloudflare.com/client/v4/accounts/acc123/ai/v1/chat/completions", r.url);
        assertEquals("Bearer tok", r.headers.get("Authorization"));
        JSONObject b = new JSONObject(r.body);
        assertEquals(AiProvider.CLOUDFLARE.defaultModel, b.getString("model"));
        assertEquals("code", b.getJSONArray("messages").getJSONObject(1).getString("content"));
    }

    @Test
    public void grokUsesXaiEndpoint() throws Exception {
        AiConfig c = new AiConfig(AiProvider.GROK, "", "k", "grok-x");
        AiRequests.Request r = AiRequests.build(c, "sys", "code");
        assertEquals("https://api.x.ai/v1/chat/completions", r.url);
        assertEquals("grok-x", new JSONObject(r.body).getString("model"));
    }

    @Test
    public void geminiKeepsKeyOutOfUrl() throws Exception {
        AiConfig c = new AiConfig(AiProvider.GEMINI, "", "secretkey", "gemini-2.5-flash");
        AiRequests.Request r = AiRequests.build(c, "sys", "code");
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent", r.url);
        assertFalse(r.url.contains("secretkey"));
        assertEquals("secretkey", r.headers.get("x-goog-api-key"));
        assertEquals("code", new JSONObject(r.body).getJSONArray("contents").getJSONObject(0)
                .getJSONArray("parts").getJSONObject(0).getString("text"));
    }

    @Test
    public void completeNeedsAccountOnlyForCloudflare() {
        assertFalse(new AiConfig(AiProvider.CLOUDFLARE, "", "t", "").isComplete());
        assertTrue(new AiConfig(AiProvider.CLOUDFLARE, "a", "t", "").isComplete());
        assertTrue(new AiConfig(AiProvider.GROK, "", "t", "").isComplete());
        assertFalse(new AiConfig(AiProvider.GEMINI, "", " ", "").isComplete());
    }

    @Test
    public void parsesChatAndGeminiReplies() {
        String chat = "{\"choices\":[{\"message\":{\"content\":\"```js\\nvar a=1;\\n```\"}}]}";
        assertEquals("var a=1;", AiRequests.parse(AiProvider.GROK, 200, chat));
        String gem = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"let x=2;\"}]}}]}";
        assertEquals("let x=2;", AiRequests.parse(AiProvider.GEMINI, 200, gem));
    }

    @Test
    public void errorsAreReadable() {
        expect(429, "{}", "Rate limit");
        expect(401, "{}", "Key rejected");
        expect(500, "{}", "HTTP 500");
        expect(200, "not json", "Unreadable");
        expect(200, "{\"choices\":[{\"message\":{\"content\":\"  \"}}]}", "Empty");
    }

    @Test
    public void blankRequestMeansCleanup() {
        assertEquals(AiRequests.CLEANUP_RULES, AiRequests.systemFor("  "));
        assertEquals("code", AiRequests.userFor("", "code"));
        assertEquals(AiRequests.ASK_RULES, AiRequests.systemFor("explain"));
        assertEquals("Request: explain\n\nFile:\ncode", AiRequests.userFor(" explain ", "code"));
    }

    @Test
    public void cutOffRepliesAreRejected() {
        expect(200, "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"var a\"}}]}",
                "cut off");
    }

    private static void expect(int code, String body, String part) {
        try {
            AiRequests.parse(AiProvider.GROK, code, body);
            fail("expected failure");
        } catch (AiRequests.AiException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(part));
        }
    }
}
