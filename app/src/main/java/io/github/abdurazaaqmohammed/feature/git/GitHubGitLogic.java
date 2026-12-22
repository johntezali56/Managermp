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

    /** Short SHA, first line of the message, then author and day. */
    public static String commitLine(String sha, String message, String author, String date) {
        String shortSha = sha.length() > 7 ? sha.substring(0, 7) : sha;
        int newline = message.indexOf('\n');
        String title = newline < 0 ? message : message.substring(0, newline);
        String day = date.length() > 10 ? date.substring(0, 10) : date;
        return shortSha + "  " + title.trim() + "\n" + author + "  " + day;
    }

    /** The common git ref-name rules; GitHub rejects anything rarer with its own message. */
    public static boolean isValidBranchName(String name) {
        if (name == null || name.isEmpty() || name.startsWith("-") || name.endsWith(".")) return false;
        if (name.contains("..") || name.contains("@{") || name.matches(".*[\\s~^:?*\\[\\\\].*")) return false;
        for (String part : name.split("/", -1)) {
            if (part.isEmpty() || part.startsWith(".") || part.endsWith(".lock")) return false;
        }
        return true;
    }

    /** Scripts keep their executable bit so a re-uploaded gradlew still runs in CI. */
    public static String fileMode(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return name.equals("gradlew") || name.endsWith(".sh") ? "100755" : "100644";
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
