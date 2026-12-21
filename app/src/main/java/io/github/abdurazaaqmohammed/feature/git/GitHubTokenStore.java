package io.github.abdurazaaqmohammed.feature.git;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.util.security.KeystoreSecretCodec;
import io.github.abdurazaaqmohammed.util.security.SecretCodec;

/** Device-local GitHub PAT vault backed by a non-exportable Android Keystore AES-GCM key. */
public final class GitHubTokenStore {
    private static final String PREFS = "darkmp_github_git";
    private static final String TOKEN = "github_pat";
    private static final String ALIAS = "darkmp_github_pat_v1";
    private final SharedPreferences prefs;
    private SecretCodec codec;

    public GitHubTokenStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private synchronized SecretCodec codec() throws Exception {
        if (codec == null) codec = KeystoreSecretCodec.create(ALIAS);
        return codec;
    }

    public static boolean isValidTokenFormat(String token) {
        if (token == null) return false;
        String value = token.trim();
        return value.length() >= 20 && value.length() <= 512
                && value.matches("[A-Za-z0-9_]+");
    }

    public synchronized boolean save(String token) {
        if (!isValidTokenFormat(token)) return false;
        try {
            String sealed = seal(token.trim(), codec());
            return prefs.edit().putString(TOKEN, sealed).commit();
        } catch (Exception e) {
            return false;
        }
    }

    public synchronized String getToken() {
        String sealed = prefs.getString(TOKEN, null);
        if (sealed == null || sealed.isEmpty()) return "";
        try {
            return unseal(sealed, codec());
        } catch (Exception e) {
            return "";
        }
    }

    public synchronized boolean clear() {
        return prefs.edit().remove(TOKEN).commit();
    }

    public boolean hasToken() {
        return !getToken().isEmpty();
    }

    /** Isolated so storage behavior can be tested with a deterministic codec. */
    static String seal(String token, SecretCodec codec) throws Exception {
        return codec.seal(token.getBytes(StandardCharsets.UTF_8));
    }

    static String unseal(String value, SecretCodec codec) throws Exception {
        return new String(codec.open(value), StandardCharsets.UTF_8);
    }
}
