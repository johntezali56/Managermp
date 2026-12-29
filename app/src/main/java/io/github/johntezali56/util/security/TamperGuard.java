/*
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU General Public License as published by
 *   the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 */
package io.github.johntezali56.util.security;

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
 * Anti-tamper check: refuses to run a release build whose running signing
 * certificate does not match the one this build was compiled and signed
 * with ({@link BuildConfig#EXPECTED_RELEASE_CERT_SHA256}, baked in at build
 * time from the signing keystore — see app/build.gradle).
 * <p>
 * This exists so that a modified copy of the app (code edited, a lock
 * removed, etc.), which can only be installed after being re-signed with a
 * different key, fails to launch instead of running with the change intact.
 * It does not stop anyone from decompiling or editing the code; it only
 * stops the result from passing itself off as a genuine build at runtime.
 * <p>
 * Skips the check entirely on debug builds and on any build where the
 * expected hash could not be baked in (e.g. a release built without the
 * real signing secrets configured), so it never blocks ordinary development.
 */
public final class TamperGuard {

    private TamperGuard() {
    }

    /** Call as the very first line of {@code Application#onCreate()}. */
    public static void verifyOrDie(Context context) {
        if (BuildConfig.DEBUG) {
            return;
        }
        String expected = BuildConfig.EXPECTED_RELEASE_CERT_SHA256;
        if (expected == null || expected.isEmpty()) {
            return;
        }
        boolean ok;
        try {
            ok = currentCertSha256List(context).stream().anyMatch(expected::equalsIgnoreCase);
        } catch (Throwable t) {
            // Reading our own signing certificate should never fail on a
            // genuine, untouched install; treat a failure here the same as
            // a mismatch rather than letting the app continue unverified.
            ok = false;
        }
        if (!ok) {
            die();
        }
    }

    private static void die() {
        Process.killProcess(Process.myPid());
        System.exit(1);
    }

    private static List<String> currentCertSha256List(Context context) throws Exception {
        List<String> out = new ArrayList<>();
        PackageManager pm = context.getPackageManager();
        String pkg = context.getPackageName();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageInfo info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
            android.content.pm.SigningInfo signingInfo = info.signingInfo;
            if (signingInfo == null) {
                return out;
            }
            Signature[] sigs = signingInfo.hasMultipleSigners()
                    ? signingInfo.getApkContentsSigners()
                    : signingInfo.getSigningCertificateHistory();
            if (sigs != null) {
                for (Signature s : sigs) {
                    out.add(sha256Hex(s.toByteArray()));
                }
            }
        } else {
            @SuppressWarnings("deprecation")
            PackageInfo info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
            @SuppressWarnings("deprecation")
            Signature[] sigs = info.signatures;
            if (sigs != null) {
                for (Signature s : sigs) {
                    out.add(sha256Hex(s.toByteArray()));
                }
            }
        }
        return out;
    }

    private static String sha256Hex(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format(Locale.ROOT, "%02x", b));
        }
        return sb.toString();
    }
}
