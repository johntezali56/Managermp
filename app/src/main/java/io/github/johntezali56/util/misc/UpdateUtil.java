package io.github.johntezali56.util.misc;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;


import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.johntezali56.MPManager.R;
import io.github.codehasan.colorpicker.extensions.Extensions;

public class UpdateUtil {

    public static final String PREF_LAST_VER_CHECKED = "lastVerChecked";
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    /** Tag that names an app version: "1.0.9" or "v1.0.9". */
    private static final Pattern VERSION_TAG =
            Pattern.compile("^v?(\\d+(?:\\.\\d+)*)$");

    /** The app's own APK asset, e.g. Darknet.1.0.9.apk. */
    private static final String APP_APK_PREFIX = "darknet-";

    /** An Darknet release: newest first, tag, APK asset and changelog. */
    private static final class AppRelease {
        String version;
        String tag;
        String apkName;
        String apkUrl;
        String changelog;
        String title;
        String apkDigest;
    }

    public static void checkForUpdates(boolean toast, AppCompatActivity context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String lastVerChecked = prefs.getString(PREF_LAST_VER_CHECKED, null);
        AppExecutors.io().execute(() -> {
            try {
                android.util.Log.i("DarknetUpdate", "checking");
                String json = read(getHttpURLConnection());
                String currentVer;
                try {
                    currentVer = (context).getPackageManager().getPackageInfo((context).getPackageName(), 0).versionName;
                } catch (Exception e) {
                    currentVer = null;
                }
                AppRelease release = latestAppRelease(json);
                if (release == null) {
                    if (toast) Extensions.showMessage(context, R.string.no_update_found);
                    return;
                }
                String installedVersion = TextUtils.isEmpty(currentVer) ? "0" : currentVer;
                boolean newVer = compareVersions(release.version, installedVersion) > 0;
                android.util.Log.i("DarknetUpdate", "latest " + release.version
                        + ", installed " + installedVersion);
                if (!newVer) {
                    if (toast) Extensions.showMessage(context, R.string.no_update_found);
                    return;
                }
                if (!toast && !TextUtils.isEmpty(lastVerChecked) && lastVerChecked.equals(release.version)) {
                    return;
                }
                MAIN_HANDLER.post(() -> {
                    if (context.isFinishing() || context.isDestroyed()) return;
                    UpdateDialog.show(context, installedVersion, release.version, release.title,
                            release.changelog, release.tag, release.apkName, release.apkUrl,
                            release.apkDigest, () -> prefs.edit()
                                    .putString(PREF_LAST_VER_CHECKED, release.version).apply());
                });
            } catch (Exception e) {
                android.util.Log.w("DarknetUpdate", "update check failed", e);
                if (toast) Extensions.showMessage(context, R.string.failed_to_check_for_update);
            }
        });
    }

    /**
     * Newest release that is actually the app: a version tag plus an
     * Darknet.*.apk asset. The repo also hosts distribution releases
     * (tool-packs, native-tools) that share this API but are not app
     * updates, so they must not be offered as one.
     */
    private static AppRelease latestAppRelease(String json) throws Exception {
        JSONArray releases = new JSONArray(json);
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null) continue;
            String tag = release.optString("tag_name", "").trim();
            Matcher tagMatcher = VERSION_TAG.matcher(tag);
            if (!tagMatcher.find()) continue;
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) continue;
            for (int j = 0; j < assets.length(); j++) {
                JSONObject asset = assets.optJSONObject(j);
                if (asset == null) continue;
                String name = asset.optString("name", "");
                String url = asset.optString("browser_download_url", "");
                if (!name.toLowerCase().startsWith(APP_APK_PREFIX) || url.isEmpty()) continue;
                AppRelease out = new AppRelease();
                out.version = tagMatcher.group(1);
                out.tag = tag;
                out.apkName = name;
                out.apkUrl = url;
                out.changelog = release.optString("body", "");
                out.title = release.optString("name", "");
                out.apkDigest = asset.optString("digest", "");
                return out;
            }
        }
        return null;
    }

    /** Compare dotted numeric versions without collapsing multi-digit components. */
    private static int compareVersions(String left, String right) {
        String[] a = left.split("\\.");
        String[] b = right.split("\\.");
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            long av = i < a.length ? parseVersionPart(a[i]) : 0;
            long bv = i < b.length ? parseVersionPart(b[i]) : 0;
            if (av != bv) return Long.compare(av, bv);
        }
        return 0;
    }

    private static long parseVersionPart(String value) {
        try { return Long.parseLong(value); } catch (NumberFormatException ignored) { return 0; }
    }
    private static String read(HttpURLConnection conn) throws IOException {
        try (InputStream inputStream = conn.getInputStream();
             InputStreamReader in = new InputStreamReader(inputStream);
             BufferedReader reader = new BufferedReader(in)) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            return sb.toString();
        }
    }

    @NonNull
    private static HttpURLConnection getHttpURLConnection() throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL("https://api.github.com/repos/johntezali56/Managermp/releases").openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36 Edg/128.0.0.0");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        return conn;
    }
}