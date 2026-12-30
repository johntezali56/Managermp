package io.github.johntezali56.app;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Process;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.johntezali56.MPManager.BuildConfig;

/**
 * Minimal service locator (convention only, no DI framework per user choice).
 * Features fetch repositories here instead of `new`-ing utils everywhere.
 * Backed by existing utils classes until data/repo/* facades land.
 */
public final class ServiceLocator {

    private static volatile ServiceLocator instance;
    private static volatile String diagState = "unknown";

    private final Context appContext;

    private ServiceLocator(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static ServiceLocator init(Context context) {
        checkDiag(context);
        if (instance == null) {
            synchronized (ServiceLocator.class) {
                if (instance == null) instance = new ServiceLocator(context);
            }
        }
        return instance;
    }

    public static ServiceLocator get() {
        if (instance == null) throw new IllegalStateException("ServiceLocator.init() not called");
        return instance;
    }

    public Context appContext() {
        return appContext;
    }

    /**
     * Darknet Shield status for display in Settings: "protected" once this
     * process has confirmed its own signing certificate against the one
     * baked in at build time (BuildConfig.DIAG_SEED / DIAG_TAG — see
     * app/build.gradle), "dev" on a debug build or one built without the
     * real signing secrets (nothing to compare against), or "unknown"
     * before the first check has run.
     */
    public static String shieldStatus() {
        return diagState;
    }

    // Runs on every call, not just the first: cheap, and a second,
    // independently written copy of the same check lives in
    // SettingsAutoBackupManager.init so there is no single line that
    // disables this by itself.
    private static void checkDiag(Context context) {
        if (BuildConfig.DEBUG) {
            diagState = "dev";
            return;
        }
        String expected = recombine(BuildConfig.DIAG_SEED, BuildConfig.DIAG_TAG);
        if (expected == null || expected.isEmpty()) {
            diagState = "dev";
            return;
        }
        boolean ok;
        try {
            ok = runningCertHashes(context).stream().anyMatch(expected::equalsIgnoreCase);
        } catch (Throwable t) {
            ok = false;
        }
        if (!ok) {
            Process.killProcess(Process.myPid());
            System.exit(1);
            return;
        }
        diagState = "protected";
    }

    private static String recombine(String seedHex, String tagHex) {
        if (seedHex == null || tagHex == null || seedHex.isEmpty() || tagHex.isEmpty()
                || seedHex.length() != tagHex.length()) {
            return "";
        }
        byte[] seed = hexToBytes(seedHex);
        byte[] tag = hexToBytes(tagHex);
        byte[] out = new byte[seed.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) (seed[i] ^ tag[i]);
        }
        return toHex(out);
    }

    private static List<String> runningCertHashes(Context context) throws Exception {
        List<String> out = new ArrayList<>();
        PackageManager pm = context.getPackageManager();
        String pkg = context.getPackageName();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageInfo info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
            android.content.pm.SigningInfo signingInfo = info.signingInfo;
            if (signingInfo == null) return out;
            Signature[] sigs = signingInfo.hasMultipleSigners()
                    ? signingInfo.getApkContentsSigners()
                    : signingInfo.getSigningCertificateHistory();
            if (sigs != null) for (Signature s : sigs) out.add(sha256Hex(s.toByteArray()));
        } else {
            @SuppressWarnings("deprecation")
            PackageInfo info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
            @SuppressWarnings("deprecation")
            Signature[] sigs = info.signatures;
            if (sigs != null) for (Signature s : sigs) out.add(sha256Hex(s.toByteArray()));
        }
        return out;
    }

    private static String sha256Hex(byte[] data) throws Exception {
        return toHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static byte[] hexToBytes(String hex) {
        int n = hex.length() / 2;
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static String toHex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format(Locale.ROOT, "%02x", b));
        return sb.toString();
    }
}
