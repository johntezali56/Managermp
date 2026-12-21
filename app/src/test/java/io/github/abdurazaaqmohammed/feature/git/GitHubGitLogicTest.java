package io.github.abdurazaaqmohammed.feature.git;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class GitHubGitLogicTest {
    @Test public void tokenValidationAcceptsPatCharactersAndRejectsUnsafeValues() {
        assertTrue(GitHubTokenStore.isValidTokenFormat("github_pat_12345678901234567890"));
        assertTrue(GitHubTokenStore.isValidTokenFormat("ghp_123456789012345678901234567890"));
        assertFalse(GitHubTokenStore.isValidTokenFormat(null));
        assertFalse(GitHubTokenStore.isValidTokenFormat("short"));
        assertFalse(GitHubTokenStore.isValidTokenFormat("ghp_12345678901234567890 with-space"));
    }

    @Test public void repositoryFilterIsCaseInsensitive() {
        List<GitHubGitLogic.Repository> repos = List.of(
                new GitHubGitLogic.Repository("alice/Darknet", "main", false),
                new GitHubGitLogic.Repository("alice/Tools", "master", true));
        assertEquals("alice/Darknet", GitHubGitLogic.filterRepositories(repos, "DARK").get(0).fullName());
        assertEquals(1, GitHubGitLogic.filterRepositories(repos, "tools").size());
    }

    @Test public void treeFilterRespectsBasePathAndQuery() {
        List<GitHubGitLogic.TreeEntry> tree = List.of(
                new GitHubGitLogic.TreeEntry("app/src/Main.java", false),
                new GitHubGitLogic.TreeEntry("app/src/Git.java", false),
                new GitHubGitLogic.TreeEntry("README.md", false));
        List<GitHubGitLogic.TreeEntry> filtered = GitHubGitLogic.filterTree(tree, "app/src", "git");
        assertEquals(1, filtered.size());
        assertEquals("app/src/Git.java", filtered.get(0).path());
    }

    @Test public void onlyHttp409IsShaConflict() {
        assertTrue(GitHubGitLogic.isShaConflictStatus(409));
        assertFalse(GitHubGitLogic.isShaConflictStatus(401));
        assertFalse(GitHubGitLogic.isShaConflictStatus(422));
    }
}
