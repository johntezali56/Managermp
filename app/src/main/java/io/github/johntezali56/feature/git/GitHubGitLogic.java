package io.github.johntezali56.feature.git;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pure filtering and conflict rules shared by the Git screen and unit tests. */
public final class GitHubGitLogic {
    private GitHubGitLogic() {}

    public record Repository(String fullName, String defaultBranch, boolean isPrivate) {}
    public record TreeEntry(String path, boolean directory, long size, String sha) {
        public TreeEntry(String path, boolean directory) {
            this(path, directory, 0, "");
        }
    }

    public static boolean isValidRepoName(String name) {
        return name != null && name.matches("[A-Za-z0-9._-]{1,100}") && !name.equals(".") && !name.equals("..");
    }

    /** Accepts "owner/repo" or a pasted github.com address; returns null for anything else. */
    public static String parseRepoRef(String input) {
        if (input == null) return null;
        String value = input.trim().replaceFirst("^(https?://)?(www\\.)?github\\.com/", "")
                .replaceFirst("/+$", "").replaceFirst("\\.git$", "");
        String[] parts = value.split("/", -1);
        return parts.length == 2 && isValidRepoName(parts[0]) && isValidRepoName(parts[1]) ? value : null;
    }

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

    /** The last lines of an Actions log without timestamps, colour codes or group markers. */
    public static String logTail(java.io.BufferedReader log, int maxLines) throws java.io.IOException {
        java.util.ArrayDeque<String> tail = new java.util.ArrayDeque<>();
        String line;
        while ((line = log.readLine()) != null) {
            line = line.replaceFirst("^\\uFEFF?\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z ?", "")
                    .replaceAll("\u001B\\[[0-9;]*[A-Za-z]", "");
            if (line.startsWith("##[endgroup]") || line.trim().isEmpty()) continue;
            if (line.startsWith("##[group]")) line = "> " + line.substring(9);
            if (line.length() > 400) line = line.substring(0, 400) + "...";
            tail.add(line);
            if (tail.size() > maxLines) tail.removeFirst();
        }
        return String.join("\n", tail);
    }

    /** Whether a log line should stand out as a failure. */
    public static boolean isErrorLine(String line) {
        return line.startsWith("##[error]") || line.startsWith("e: ") || line.contains("FAILED")
                || line.contains("error:") || line.contains("Exception:") || line.startsWith("* What went wrong");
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

    /** GitHub sends errors as JSON with a "message" field; anything else is shown as it is. */
    public static String errorText(String response) {
        if (response == null || response.isEmpty()) return "no details";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(response);
        return m.find() ? m.group(1).replace("\\\"", "\"") : response;
    }

    public static String statusMark(String status, String conclusion) {
        if (!"completed".equals(status)) return "⏳";
        if ("success".equals(conclusion)) return "✅";
        if ("skipped".equals(conclusion)) return "⏭";
        if ("cancelled".equals(conclusion)) return "⛔";
        return "❌";
    }

    public static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return bytes / 1024 + " KB";
        return bytes / (1024 * 1024) + " MB";
    }

    /** A download name comes from GitHub, so it must not be able to leave the target folder. */
    public static String safeFileName(String name) {
        String clean = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        while (clean.startsWith(".")) clean = clean.substring(1);
        return clean.isEmpty() ? "download" : clean;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    /** Seconds between two ISO-8601 times; an empty end means now. -1 when there is no start. */
    static long secondsBetween(String start, String end, long nowMillis) {
        try {
            long from = java.time.OffsetDateTime.parse(start).toInstant().toEpochMilli();
            long to = end.isEmpty() ? nowMillis
                    : java.time.OffsetDateTime.parse(end).toInstant().toEpochMilli();
            return Math.max(0, (to - from) / 1000);
        } catch (java.time.format.DateTimeParseException e) {
            return -1;
        }
    }

    static String clock(long seconds) {
        return seconds < 60 ? seconds + "s"
                : String.format(java.util.Locale.ROOT, "%dm %02ds", seconds / 60, seconds % 60);
    }
}
