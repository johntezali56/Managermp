package io.github.abdurazaaqmohammed.feature.git;

import org.junit.Test;

import javax.crypto.KeyGenerator;

import io.github.abdurazaaqmohammed.util.security.AesGcmSecretCodec;
import io.github.abdurazaaqmohammed.util.security.SecretCodec;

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

    @Test public void tokenVaultEncryptsAndRestoresThePat() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        SecretCodec codec = new AesGcmSecretCodec(generator.generateKey());
        String token = "github_pat_12345678901234567890";
        String sealed = GitHubTokenStore.seal(token, codec);
        assertNotEquals(token, sealed);
        assertTrue(sealed.startsWith("v1:"));
        assertEquals(token, GitHubTokenStore.unseal(sealed, codec));
    }

    @Test public void onlyHttp409IsShaConflict() {
        assertTrue(GitHubGitLogic.isShaConflictStatus(409));
        assertFalse(GitHubGitLogic.isShaConflictStatus(401));
        assertFalse(GitHubGitLogic.isShaConflictStatus(422));
    }

    @Test public void commitLineShowsShortShaTitleAuthorAndDay() {
        assertEquals("abcdef1  Fix bug\nAli  2026-12-22",
                GitHubGitLogic.commitLine("abcdef1234", "Fix bug\n\nbody", "Ali", "2026-12-22T05:00:00Z"));
    }

    @Test public void scriptsStayExecutable() {
        assertEquals("100755", GitHubGitLogic.fileMode("gradlew"));
        assertEquals("100755", GitHubGitLogic.fileMode("tools/build.sh"));
        assertEquals("100644", GitHubGitLogic.fileMode("src/Main.java"));
    }

    @Test public void errorsShowTheGitHubMessage() {
        assertEquals("Not Found", GitHubGitLogic.errorText("{\"message\":\"Not Found\",\"status\":\"404\"}"));
        assertEquals("plain", GitHubGitLogic.errorText("plain"));
    }

    @Test public void downloadNamesStayInTheFolder() {
        assertEquals("_.._etc", GitHubGitLogic.safeFileName("../../etc"));
        assertEquals("app-release.apk", GitHubGitLogic.safeFileName("app-release.apk"));
        assertEquals("download", GitHubGitLogic.safeFileName(".."));
    }

    @Test public void forkAcceptsNamesAndLinks() {
        assertEquals("a/b", GitHubGitLogic.parseRepoRef("https://github.com/a/b.git"));
        assertEquals("a/b", GitHubGitLogic.parseRepoRef(" a/b/ "));
        assertEquals(null, GitHubGitLogic.parseRepoRef("just-a-name"));
        assertFalse(GitHubGitLogic.isValidRepoName("bad name"));
    }

    @Test public void branchNamesFollowGitRules() {
        assertTrue(GitHubGitLogic.isValidBranchName("feature/git-history"));
        for (String bad : new String[]{"", "-x", "a b", "a..b", "a/", "/a", "a.lock", ".a", "a\\b", "a[1", "a~1"}) {
            assertFalse(bad, GitHubGitLogic.isValidBranchName(bad));
        }
    }

    @Test public void logTailDropsTimestampsAndKeepsTheEnd() throws java.io.IOException {
        String raw = "2026-12-23T08:00:00.1234567Z first\n2026-12-23T08:00:01.0Z ##[group]Build\n"
                + "##[endgroup]\n2026-12-23T08:00:02.0Z \u001B[31mBUILD FAILED\u001B[0m\n";
        String tail = GitHubGitLogic.logTail(new java.io.BufferedReader(new java.io.StringReader(raw)), 2);
        assertEquals("> Build\nBUILD FAILED", tail);
        assertTrue(GitHubGitLogic.isErrorLine("BUILD FAILED"));
    }
}
