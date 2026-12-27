package io.github.johntezali56.feature.git;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class GitHubRunClockTest {
    @Test
    public void timesAStepWithEitherKindOfOffset() {
        assertEquals(90, GitHubGitLogic.secondsBetween(
                "2026-12-26T13:00:00Z", "2026-12-26T16:01:30+03:00", 0));
        assertEquals(5, GitHubGitLogic.secondsBetween("1970-01-01T00:00:00Z", "", 5000));
        assertEquals(-1, GitHubGitLogic.secondsBetween("", "", 5000));
        assertEquals("45s", GitHubGitLogic.clock(45));
        assertEquals("3m 05s", GitHubGitLogic.clock(185));
    }
}
