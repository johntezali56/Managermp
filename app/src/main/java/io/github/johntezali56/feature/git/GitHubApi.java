package io.github.johntezali56.feature.git;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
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

    /** A run, workflow or downloadable file. For downloads, asset tells release files from artifacts. */
    public record Item(long id, String label, String fileName, boolean asset) {}

    public List<Item> listRuns(String repo) throws IOException {
        JSONArray runs = list(repoPath(repo) + "/actions/runs?per_page=30", "workflow_runs");
        List<Item> result = new ArrayList<>();
        for (int i = 0; i < runs.length(); i++) {
            JSONObject run = runs.optJSONObject(i);
            if (run == null) continue;
            result.add(new Item(run.optLong("id"),
                    GitHubGitLogic.statusMark(run.optString("status"), run.optString("conclusion"))
                            + " #" + run.optInt("run_number") + "  " + run.optString("display_title")
                            + "\n" + run.optString("name") + " · " + run.optString("head_branch"), "", false));
        }
        return result;
    }

    /** Times are ISO-8601 text, empty until GitHub sets them. */
    public record Step(String name, String status, String conclusion, String startedAt, String completedAt) {}

    public record Job(long id, String name, String status, String conclusion, List<Step> steps) {}

    /** "queued", "in_progress" or "completed", followed by the conclusion once there is one. */
    public String[] runState(String repo, long runId) throws IOException {
        JSONObject run = request("GET", repoPath(repo) + "/actions/runs/" + runId, null);
        return new String[]{run.optString("status"), run.isNull("conclusion") ? "" : run.optString("conclusion")};
    }

    public List<Job> listJobs(String repo, long runId) throws IOException {
        JSONArray jobs = list(repoPath(repo) + "/actions/runs/" + runId + "/jobs?per_page=50", "jobs");
        List<Job> result = new ArrayList<>();
        for (int i = 0; i < jobs.length(); i++) {
            JSONObject job = jobs.optJSONObject(i);
            if (job == null) continue;
            List<Step> steps = new ArrayList<>();
            JSONArray array = job.optJSONArray("steps");
            for (int s = 0; array != null && s < array.length(); s++) {
                JSONObject step = array.optJSONObject(s);
                if (step != null) steps.add(new Step(step.optString("name"), step.optString("status"),
                        step.isNull("conclusion") ? "" : step.optString("conclusion"),
                        step.isNull("started_at") ? "" : step.optString("started_at"),
                        step.isNull("completed_at") ? "" : step.optString("completed_at")));
            }
            result.add(new Job(job.optLong("id"), job.optString("name"), job.optString("status"),
                    job.isNull("conclusion") ? "" : job.optString("conclusion"), steps));
        }
        return result;
    }

    /** The end of a job's log. GitHub serves it through a short-lived link on another host. */
    public String jobLog(String repo, long jobId, int maxLines) throws IOException {
        try (InputStream in = follow(repoPath(repo) + "/actions/jobs/" + jobId + "/logs",
                "application/vnd.github+json")) {
            return GitHubGitLogic.logTail(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)),
                    maxLines);
        }
    }

    public List<Item> listWorkflows(String repo) throws IOException {
        JSONArray workflows = list(repoPath(repo) + "/actions/workflows?per_page=100", "workflows");
        List<Item> result = new ArrayList<>();
        for (int i = 0; i < workflows.length(); i++) {
            JSONObject w = workflows.optJSONObject(i);
            if (w != null) result.add(new Item(w.optLong("id"), w.optString("name"), "", false));
        }
        return result;
    }

    /** GitHub refuses this unless the workflow file has a workflow_dispatch trigger. */
    public void dispatchWorkflow(String repo, long workflowId, String branch) throws IOException {
        try {
            request("POST", repoPath(repo) + "/actions/workflows/" + workflowId + "/dispatches",
                    new JSONObject().put("ref", branch));
        } catch (JSONException e) {
            throw new IOException("Could not build the request.", e);
        }
    }

    /** Artifacts of one run, or the newest of the repository when runId is 0. */
    public List<Item> listArtifacts(String repo, long runId) throws IOException {
        String path = runId == 0 ? "/actions/artifacts" : "/actions/runs/" + runId + "/artifacts";
        JSONArray artifacts = list(repoPath(repo) + path + "?per_page=30", "artifacts");
        List<Item> result = new ArrayList<>();
        for (int i = 0; i < artifacts.length(); i++) {
            JSONObject a = artifacts.optJSONObject(i);
            if (a == null || a.optBoolean("expired")) continue;
            String name = a.optString("name");
            String day = a.optString("created_at");
            result.add(new Item(a.optLong("id"), "Artifact: " + name + "\n"
                    + GitHubGitLogic.size(a.optLong("size_in_bytes")) + " · "
                    + (day.length() > 10 ? day.substring(0, 10) : day), name + ".zip", false));
        }
        return result;
    }

    public List<Item> listReleaseAssets(String repo) throws IOException {
        JSONArray releases = requestArray("GET", repoPath(repo) + "/releases?per_page=15", null);
        List<Item> result = new ArrayList<>();
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            JSONArray assets = release == null ? null : release.optJSONArray("assets");
            for (int a = 0; assets != null && a < assets.length(); a++) {
                JSONObject asset = assets.optJSONObject(a);
                if (asset == null) continue;
                result.add(new Item(asset.optLong("id"), "Release " + release.optString("tag_name") + ": "
                        + asset.optString("name") + "\n" + GitHubGitLogic.size(asset.optLong("size")),
                        asset.optString("name"), true));
            }
        }
        return result;
    }

    /**
     * Opens a file download. GitHub redirects to signed storage, which is followed by hand so the
     * token is never sent to that other host.
     */
    public InputStream openDownload(String repo, Item item) throws IOException {
        return follow(repoPath(repo)
                + (item.asset() ? "/releases/assets/" + item.id() : "/actions/artifacts/" + item.id() + "/zip"),
                item.asset() ? "application/octet-stream" : "application/vnd.github+json");
    }

    /** GET that follows one redirect without sending the token to the other host. */
    private InputStream follow(String path, String accept) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(API + path).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(60000);
        connection.setRequestProperty("Accept", accept);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("User-Agent", "Darknet-MP-Git");
        int code = connection.getResponseCode();
        if (code >= 300 && code < 400) {
            String location = connection.getHeaderField("Location");
            connection.disconnect();
            if (location == null || !location.startsWith("https://")) throw new IOException("Unsafe download redirect.");
            connection = (HttpURLConnection) new URL(location).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(60000);
            code = connection.getResponseCode();
        }
        if (code < 200 || code >= 300) throw new GitHubApiException(code, readAll(connection.getErrorStream()));
        return connection.getInputStream();
    }

    /** GitHub lists pull requests among issues; asset marks them and id is the number. */
    public List<Item> listIssues(String repo) throws IOException {
        JSONArray array = requestArray("GET", repoPath(repo) + "/issues?state=open&per_page=50", null);
        List<Item> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject issue = array.optJSONObject(i);
            if (issue == null) continue;
            boolean pull = issue.has("pull_request");
            result.add(new Item(issue.optLong("number"), (pull ? "PR #" : "Issue #") + issue.optLong("number")
                    + "  " + issue.optString("title"), "", pull));
        }
        return result;
    }

    public String issueThread(String repo, long number) throws IOException {
        StringBuilder out = new StringBuilder(entry(request("GET", repoPath(repo) + "/issues/" + number, null)));
        JSONArray comments = requestArray("GET", repoPath(repo) + "/issues/" + number + "/comments?per_page=50", null);
        for (int i = 0; i < comments.length(); i++) {
            JSONObject comment = comments.optJSONObject(i);
            if (comment != null) out.append("\n\n———\n").append(entry(comment));
        }
        return out.toString();
    }

    private static String entry(JSONObject item) {
        JSONObject user = item.optJSONObject("user");
        String body = item.isNull("body") ? "" : item.optString("body");
        return (user == null ? "" : user.optString("login")) + ":\n" + body;
    }

    public void comment(String repo, long number, String body) throws IOException {
        try {
            request("POST", repoPath(repo) + "/issues/" + number + "/comments", new JSONObject().put("body", body));
        } catch (JSONException e) {
            throw new IOException("Could not build the request.", e);
        }
    }

    public void merge(String repo, long number) throws IOException {
        request("PUT", repoPath(repo) + "/pulls/" + number + "/merge", new JSONObject());
    }

    public record Gist(String id, String label, List<String> files) {}

    public List<Gist> listGists() throws IOException {
        JSONArray array = requestArray("GET", "/gists?per_page=50", null);
        List<Gist> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject gist = array.optJSONObject(i);
            JSONObject files = gist == null ? null : gist.optJSONObject("files");
            if (files == null) continue;
            List<String> names = new ArrayList<>();
            for (java.util.Iterator<String> keys = files.keys(); keys.hasNext(); ) names.add(keys.next());
            String title = gist.isNull("description") ? "" : gist.optString("description");
            if (title.isEmpty() && !names.isEmpty()) title = names.get(0);
            result.add(new Gist(gist.optString("id"), title, names));
        }
        return result;
    }

    /** Refuses truncated files, so saving can never cut a gist short. */
    public String gistFile(String id, String name) throws IOException {
        JSONObject files = request("GET", "/gists/" + segment(id), null).optJSONObject("files");
        JSONObject file = files == null ? null : files.optJSONObject(name);
        if (file == null) throw new IOException("That gist file no longer exists.");
        if (file.optBoolean("truncated")) throw new IOException("This gist file is too large to edit here.");
        return file.optString("content");
    }

    public void createGist(String name, String content) throws IOException {
        try {
            request("POST", "/gists", gistBody(name, content).put("public", false));
        } catch (JSONException e) {
            throw new IOException("Could not build the request.", e);
        }
    }

    public void updateGist(String id, String name, String content) throws IOException {
        try {
            request("PATCH", "/gists/" + segment(id), gistBody(name, content));
        } catch (JSONException e) {
            throw new IOException("Could not build the request.", e);
        }
    }

    private static JSONObject gistBody(String name, String content) throws JSONException {
        return new JSONObject().put("files", new JSONObject().put(name, new JSONObject().put("content", content)));
    }

    public boolean isPrivate(String repo) throws IOException {
        return request("GET", repoPath(repo), null).optBoolean("private");
    }

    public void setPrivate(String repo, boolean isPrivate) throws IOException {
        try {
            request("PATCH", repoPath(repo), new JSONObject().put("private", isPrivate));
        } catch (JSONException e) {
            throw new IOException("Could not build the request.", e);
        }
    }

    private JSONArray list(String path, String key) throws IOException {
        JSONArray array = request("GET", path, null).optJSONArray(key);
        return array == null ? new JSONArray() : array;
    }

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

    public List<GitHubGitLogic.Repository> listStarred() throws IOException {
        JSONArray array = requestArray("GET", "/user/starred?per_page=100", null);
        List<GitHubGitLogic.Repository> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null) result.add(repository(item));
        }
        return result;
    }

    /** Starts with a README, so there is a branch to browse straight away. */
    public GitHubGitLogic.Repository createRepository(String name, boolean isPrivate) throws IOException {
        try {
            return repository(request("POST", "/user/repos",
                    new JSONObject().put("name", name).put("private", isPrivate).put("auto_init", true)));
        } catch (JSONException e) {
            throw new IOException("Could not build the request.", e);
        }
    }

    /** GitHub copies the repository in the background after accepting this. */
    public void fork(String repo) throws IOException {
        request("POST", repoPath(repo) + "/forks", new JSONObject());
    }

    private static GitHubGitLogic.Repository repository(JSONObject item) {
        return new GitHubGitLogic.Repository(item.optString("full_name"),
                item.optString("default_branch", "main"), item.optBoolean("private"));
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
            if (!path.isEmpty()) result.add(new GitHubGitLogic.TreeEntry(path, "tree".equals(item.optString("type")),
                    item.optLong("size"), item.optString("sha")));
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

    /** Reading is safe to repeat, so a slow connection gets two more tries. */
    private static final int READ_ATTEMPTS = 3;

    private JSONObject request(String method, String path, JSONObject body) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try {
                return requestOnce(method, path, body);
            } catch (java.net.SocketTimeoutException e) {
                if (!"GET".equals(method) || attempt >= READ_ATTEMPTS) throw e;
            }
        }
    }

    private JSONObject requestOnce(String method, String path, JSONObject body) throws IOException {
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
        for (int attempt = 1; ; attempt++) {
            try {
                return requestArrayOnce(method, path, body);
            } catch (java.net.SocketTimeoutException e) {
                if (!"GET".equals(method) || attempt >= READ_ATTEMPTS) throw e;
            }
        }
    }

    private JSONArray requestArrayOnce(String method, String path, JSONObject body) throws IOException {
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
            super("GitHub API " + statusCode + ": " + GitHubGitLogic.errorText(response));
            this.statusCode = statusCode;
        }
        public int statusCode() { return statusCode; }
    }
}
