package io.github.abdurazaaqmohammed.feature.git;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pure filtering and conflict rules shared by the Git screen and unit tests. */
public final class GitHubGitLogic {
    private GitHubGitLogic() {}

    public record Repository(String fullName, String defaultBranch, boolean isPrivate) {}
    public record TreeEntry(String path, boolean directory) {}

    public static List<Repository> filterRepositories(List<Repository> source, String query) {
        String q = normalize(query);
        List<Repository> result = new ArrayList<>();
        if (source == null) return result;
        for (Repository repo : source) {
            if (repo != null && (q.isEmpty() || normalize(repo.fullName()).contains(q))) result.add(repo);
        }
        return result;
    }

    public static List<TreeEntry> filterTree(List<TreeEntry> source, String basePath, String query) {
        String base = basePath == null ? "" : basePath;
        String q = normalize(query);
        List<TreeEntry> result = new ArrayList<>();
        if (source == null) return result;
        for (TreeEntry entry : source) {
            if (entry == null || entry.path() == null) continue;
            if (!base.isEmpty() && !(entry.path().equals(base) || entry.path().startsWith(base + "/"))) continue;
            if (q.isEmpty() || normalize(entry.path()).contains(q)) result.add(entry);
        }
        return result;
    }

    public static boolean isShaConflictStatus(int statusCode) {
        return statusCode == 409;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
