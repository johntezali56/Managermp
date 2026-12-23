package io.github.abdurazaaqmohammed.feature.js.ai;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.util.security.KeystoreSecretCodec;
import io.github.abdurazaaqmohammed.util.security.SecretCodec;

/**
 * Saves AI provider settings on this phone only. Every value is sealed with a Keystore key before
 * it reaches disk, so nothing is stored in plain text and nothing is built into the APK.
 */
public final class AiSettingsStore {
    private static final String PREFS = "js_ai_settings";
    private static final String ALIAS = "darkmp_js_ai_v1";
    private static final String ACTIVE = "active";

    private final SharedPreferences prefs;
    private SecretCodec codec;

    public AiSettingsStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private SecretCodec codec() throws Exception {
        if (codec == null) codec = KeystoreSecretCodec.create(ALIAS);
        return codec;
    }

    private String read(String key) {
        String sealed = prefs.getString(key, null);
        if (sealed == null) return "";
        try {
            return new String(codec().open(sealed), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private void write(SharedPreferences.Editor ed, String key, String value) throws Exception {
        if (value == null || value.isEmpty()) ed.remove(key);
        else ed.putString(key, codec().seal(value.getBytes(StandardCharsets.UTF_8)));
    }

    public AiConfig load(AiProvider p) {
        return new AiConfig(p, read(p.id + ".account"), read(p.id + ".key"), read(p.id + ".model"));
    }

    /** Returns false when the Keystore refused the write. */
    public boolean save(AiConfig c) {
        try {
            SharedPreferences.Editor ed = prefs.edit();
            write(ed, c.provider.id + ".account", c.accountId);
            write(ed, c.provider.id + ".key", c.apiKey);
            write(ed, c.provider.id + ".model", c.model);
            return ed.commit();
        } catch (Exception e) {
            return false;
        }
    }

    public void setActive(AiProvider p) {
        prefs.edit().putString(ACTIVE, p == null ? "" : p.id).apply();
    }

    public AiProvider active() {
        return AiProvider.fromId(prefs.getString(ACTIVE, ""));
    }

    /** The chosen provider's settings when they are complete, else null. */
    public AiConfig activeConfig() {
        AiProvider p = active();
        if (p == null) return null;
        AiConfig c = load(p);
        return c.isComplete() ? c : null;
    }
}
