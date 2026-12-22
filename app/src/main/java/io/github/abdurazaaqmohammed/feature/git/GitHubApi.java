package io.github.abdurazaaqmohammed.feature.git;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Small synchronous GitHub REST client. Call it only from a worker thread. */
public final class GitHubApi {
    private static final String API = "https://api.github.com";
    private final String token;

    public GitHubApi(String token) {
        if (!GitHubTokenStore.isValidTokenFormat(token)) throw new IllegalArgumentException("A valid GitHub PAT is required.");
        this.token = token.trim();
    }

    public record FileContent(String content, String sha) {}

    public String testConnection() throws IOException {
        try {
            return request("GET", "/user", null).getString("login");
        } catch (JSONException e) {
            throw new IOException("GitHub user response did not contain a login.", e);
        }
    }

    public List<GitHubGitLogic.Repository> listRepositories() throws IOException {
        JSONArray array = requestArray("GET", "/user/repos?sort=updated&per_page=100&affiliation=owner,collaborator,organization_member", null);
        List<GitHubGitLogic.Repository> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            result.add(new GitHubGitLogic.Repository(item.optString("full_name"),
                    item.optString("default_branch", "main"), item.optBoolean("private")));
        }
        return result;
    }

    public List<String> listBranches(String repo) throws IOException {
        JSONArray array = requestArray("GET", repoPath(repo) + "/branches?per_page=100", null);
        List<String> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null) result.add(item.optString("name"));
        }
        return result;
    }

    public List<GitHubGitLogic.TreeEntry> listTree(String repo, String branch) throws IOException {
        JSONObject commit = request("GET", repoPath(repo) + "/commits/" + segment(branch), null);
        JSONObject commitData = commit.optJSONObject("commit");
        JSONObject treeData = commitData == null ? null : commitData.optJSONObject("tree");
        String treeSha = treeData == null ? "" : treeData.optString("sha");
        if (treeSha.isEmpty()) throw new IOException("Could not resolve the selected branch tree SHA.");
        JSONObject response = request("GET", repoPath(repo) + "/git/trees/" + segment(treeSha) + "?recursive=1", null);
        JSONArray tree = response.optJSONArray("tree");
        List<GitHubGitLogic.TreeEntry> result = new ArrayList<>();
        if (tree == null) return result;
        for (int i = 0; i < tree.length(); i++) {
            JSONObject item = tree.optJSONObject(i);
            if (item == null) continue;
            String path = item.optString("path");
            if (!path.isEmpty()) result.add(new GitHubGitLogic.TreeEntry(path, "tree".equals(item.optString("type"))));
        }
        return result;
    }

    /** Latest commits on a branch, newest first, one line each. */
    public List<String> listCommits(String repo, String branch) throws IOException {
        JSONArray array = requestArray("GET", repoPath(repo) + "/commits?per_page=30&sha=" + segment(branch), null);
        List<String> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            JSONObject commit = item == null ? null : item.optJSONObject("commit");
            if (commit == null) continue;
            JSONObject author = commit.optJSONObject("author");
            result.add(GitHubGitLogic.commitLine(item.optString("sha"), commit.optString("message"),
                    author == null ? "" : author.optString("name"),
                    author == null ? "" : author.optString("date")));
        }
        return result;
    }

    /** Creates a branch that starts at the head of an existing one. */
    public void createBranch(String repo, String name, String from) throws IOException {
        JSONObject head = request("GET", repoPath(repo) + "/commits/" + segment(from), null);
        JSONObject body = new JSONObject();
        try {
            body.put("ref", "refs/heads/" + name);
            body.put("sha", head.getString("sha"));
        } catch (JSONException e) {
            throw new IOException("Could not resolve the source branch.", e);
        }
        request("POST", repoPath(repo) + "/git/refs", body);
    }

    public FileContent readFile(String repo, String path, String branch) throws IOException {
        JSONObject response = request("GET", repoPath(repo) + "/contents/" + pathPath(path) + "?ref=" + segment(branch), null);
        String encoded = response.optString("content", "").replace("\n", "").replace("\r", "");
        if (encoded.isEmpty() && response.optLong("size", 0) > 0) throw new IOException("GitHub did not return file content (files over 1 MB need a different download path).");
        byte[] decoded;
        try {
            decoded = Base64.decode(encoded, Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            throw new IOException("GitHub returned invalid Base64 file content.", e);
        }
        return new FileContent(new String(decoded, StandardCharsets.UTF_8), response.optString("sha"));
    }

    public String writeFile(String repo, String path, String branch, String content, String sha, String message) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("message", message == null || message.trim().isEmpty() ? "Update " + path : message.trim());
            body.put("content", Base64.encodeToString(content.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
            body.put("branch", branch);
            if (sha != null && !sha.isEmpty()) body.put("sha", sha);
        } catch (JSONException e) {
            throw new IOException("Could not prepare GitHub commit request.", e);
        }
        JSONObject saved = request("PUT", repoPath(repo) + "/contents/" + pathPath(path), body)
                .optJSONObject("content");
        return saved == null ? null : saved.optString("sha");
    }

    /**
     * Commits several files at once on top of the branch head. The ref is never forced; if someone
     * else pushed in between, the commit is rebuilt on the new head.
     */
    public void commitFiles(String repo, String branch, Map<String, byte[]> files, String message) throws IOException {
        try {
            JSONArray entries = new JSONArray();
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                JSONObject blob = request("POST", repoPath(repo) + "/git/blobs", new JSONObject()
                        .put("content", Base64.encodeToString(file.getValue(), Base64.NO_WRAP))
                        .put("encoding", "base64"));
                entries.put(new JSONObject().put("path", file.getKey())
                        .put("mode", GitHubGitLogic.fileMode(file.getKey()))
                        .put("type", "blob").put("sha", blob.getString("sha")));
            }
            for (int attempt = 1; ; attempt++) {
                String head = request("GET", repoPath(repo) + "/git/ref/heads/" + pathPath(branch), null)
                        .getJSONObject("object").getString("sha");
                String baseTree = request("GET", repoPath(repo) + "/git/commits/" + segment(head), null)
                        .getJSONObject("tree").getString("sha");
                String tree = request("POST", repoPath(repo) + "/git/trees",
                        new JSONObject().put("base_tree", baseTree).put("tree", entries)).getString("sha");
                String commit = request("POST", repoPath(repo) + "/git/commits", new JSONObject()
                        .put("message", message).put("tree", tree)
                        .put("parents", new JSONArray().put(head))).getString("sha");
                try {
                    request("PATCH", repoPath(repo) + "/git/refs/heads/" + pathPath(branch),
                            new JSONObject().put("sha", commit).put("force", false));
                    return;
                } catch (GitHubApiException e) {
                    if (e.statusCode() != 422 || attempt == 3) throw e;
                }
            }
        } catch (JSONException e) {
            throw new IOException("Unexpected GitHub response while committing.", e);
        }
    }

    private JSONObject request(String method, String path, JSONObject body) throws IOException {
        HttpURLConnection connection = open(method, path, body);
        try {
            int code = connection.getResponseCode();
            String response = readAll(code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream());
            if (code < 200 || code >= 300) throw new GitHubApiException(code, response);
            try { return response.isEmpty() ? new JSONObject() : new JSONObject(response); }
            catch (JSONException e) { throw new IOException("Invalid GitHub API response.", e); }
        } finally {
            connection.disconnect();
        }
    }

    private JSONArray requestArray(String method, String path, JSONObject body) throws IOException {
        HttpURLConnection connection = open(method, path, body);
        try {
            int code = connection.getResponseCode();
            String response = readAll(code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream());
            if (code < 200 || code >= 300) throw new GitHubApiException(code, response);
            try { return new JSONArray(response); }
            catch (JSONException e) { throw new IOException("Invalid GitHub API response.", e); }
        } finally {
            connection.disconnect();
        }
    }

    private HttpURLConnection open(String method, String path, JSONObject body) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(API + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        connection.setRequestProperty("User-Agent", "Darknet-MP-Git");
        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
        }
        return connection;
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream input = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = input.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String repoPath(String repo) {
        String[] parts = repo.split("/", 2);
        if (parts.length != 2) throw new IllegalArgumentException("Repository must be owner/name.");
        return "/repos/" + segment(parts[0]) + "/" + segment(parts[1]);
    }

    private static String pathPath(String path) {
        String[] parts = path.split("/");
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (out.length() > 0) out.append('/');
            out.append(segment(part));
        }
        return out.toString();
    }

    private static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static final class GitHubApiException extends IOException {
        private final int statusCode;
        public GitHubApiException(int statusCode, String response) {
            super("GitHub API " + statusCode + (response == null || response.isEmpty() ? "" : ": " + response));
            this.statusCode = statusCode;
        }
        public int statusCode() { return statusCode; }
    }
}
