package io.github.abdurazaaqmohammed.feature.js.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class AiChatTest {
    private static AiChat.Turn user(String text) {
        return new AiChat.Turn("user", text);
    }

    @Test public void recentKeepsNewestTurnsAndStartsWithUser() {
        List<AiChat.Turn> all = Arrays.asList(user("aaaaaaaaaa"),
                new AiChat.Turn("assistant", "bbbb"), user("cc"));
        assertEquals(Arrays.asList(user("cc")), AiChat.recent(all, 8));
        assertEquals(all, AiChat.recent(all, 100));
        assertEquals(1, AiChat.recent(all, 1).size());
    }

    @Test public void sliceNumbersLinesAndClampsTheRange() {
        assertEquals("File: a.smali (lines 2-3)\n```\n2: two\n3: three\n```\n",
                AiChat.slice("a.smali", "one\ntwo\nthree", 2, 99));
    }

    @Test public void sliceSaysWhenItWasCut() {
        String line = "x".repeat(5000);
        String out = AiChat.slice("big", line + "\n" + line + "\n" + line, 1, 3);
        assertTrue(out.contains("(cut at line 2 to fit)"));
    }

    @Test public void codeReturnsOnlyTheBlocks() {
        assertEquals("a\n\nb\n", AiChat.code("x\n```java\na\n```\ny\n```\nb\n```"));
        assertEquals("", AiChat.code("no code"));
    }

    @Test public void chatReplyKeepsFencesAndNotesACutOff() {
        String body = "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"```\\nx\"}}]}";
        String reply = AiRequests.parseChat(AiProvider.CLOUDFLARE, 200, body);
        assertTrue(reply.startsWith("```"));
        assertTrue(reply.contains("cut off"));
    }
}
