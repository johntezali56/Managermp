package io.github.johntezali56.feature.sdk;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lists where an SDK sits in a decompiled APK folder: its own files, and the manifest,
 * strings and app code that mention it. It only reads; removing is left to the person.
 */
public final class SdkScanner {
    private SdkScanner() {}

    public static final int MAX_HITS = 300;

    /** One line that mentions the SDK. */
    public static final class Hit {
        public final File file;
        public final String path;
        public final int line;
        public final String text;

        Hit(File file, String path, int line, String text) {
            this.file = file;
            this.path = path;
            this.line = line;
            this.text = text;
        }
    }

    public static final class Report {
        /** App code outside the SDK that refers to it: look here before deleting anything. */
        public final List<Hit> callers = new ArrayList<>();
        public final List<Hit> manifest = new ArrayList<>();
        public final List<Hit> strings = new ArrayList<>();
        /** SDK folder to number of smali files in it. */
        public final Map<String, Integer> folders = new TreeMap<>();
        /** Other files named after the SDK, such as libraries and assets. */
        public final List<String> files = new ArrayList<>();
        public int smaliScanned;
        /** True when a list stopped at {@link #MAX_HITS}. */
        public boolean cut;
    }

    /**
     * @param terms package names (with a dot, such as com.bytedance) or plain words
     *              (such as pangle), separated by commas or spaces
     */
    public static Report scan(File root, String terms) throws IOException {
        List<String> packages = new ArrayList<>();
        List<String> words = new ArrayList<>();
        for (String term : terms.toLowerCase(Locale.ROOT).split("[,\\s]+")) {
            if (term.indexOf('.') > 0) packages.add(term.replace('.', '/'));
            else if (term.length() > 2) words.add(term);
        }
        Report report = new Report();
        if (!packages.isEmpty() || !words.isEmpty()) walk(root, "", packages, words, report);
        return report;
    }

    private static void walk(File dir, String prefix, List<String> packages, List<String> words,
                             Report report) throws IOException {
        File[] children = dir.listFiles();
        if (children == null) return;
        Arrays.sort(children);
        for (File file : children) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
            String path = prefix + file.getName();
            if (file.isDirectory()) {
                if (!Files.isSymbolicLink(file.toPath())) walk(file, path + "/", packages, words, report);
                continue;
            }
            String lower = path.toLowerCase(Locale.ROOT);
            String sdkFolder = sdkFolder(lower, packages);
            if (lower.endsWith(".smali")) {
                report.smaliScanned++;
                if (sdkFolder != null) {
                    report.folders.merge(path.substring(0, sdkFolder.length()), 1, Integer::sum);
                } else {
                    search(file, path, packages, words, true, report.callers, report);
                }
            } else if (lower.equals("androidmanifest.xml") || lower.equals("androidmanifest.xml.json")) {
                search(file, path, packages, words, false, report.manifest, report);
            } else if (lower.endsWith("/strings.xml")) {
                search(file, path, packages, words, false, report.strings, report);
            } else if (sdkFolder != null || containsAny(file.getName().toLowerCase(Locale.ROOT), words)) {
                if (report.files.size() < MAX_HITS) report.files.add(path);
                else report.cut = true;
            }
        }
    }

    /** The part of the path up to and including the SDK package, or null. */
    private static String sdkFolder(String path, List<String> packages) {
        String slashed = "/" + path;
        for (String p : packages) {
            int at = slashed.indexOf("/" + p + "/");
            if (at >= 0) return path.substring(0, at + p.length() + 1);
        }
        return null;
    }

    private static void search(File file, String path, List<String> packages, List<String> words,
                               boolean code, List<Hit> out, Report report) throws IOException {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(Files.newInputStream(file.toPath()), StandardCharsets.UTF_8))) {
            int number = 0;
            for (String line; (line = in.readLine()) != null; ) {
                number++;
                String lower = line.toLowerCase(Locale.ROOT);
                boolean found = false;
                for (String p : packages) {
                    String dotted = p.replace('/', '.');
                    // In code: a type reference, or a class name looked up by reflection.
                    found |= code ? lower.contains("l" + p + "/") || lower.contains("\"" + dotted + ".")
                            : lower.contains(dotted) || lower.contains(p);
                }
                if (!code) found |= containsAny(lower, words);
                if (!found) continue;
                if (out.size() >= MAX_HITS) {
                    report.cut = true;
                    return;
                }
                String text = line.trim();
                out.add(new Hit(file, path, number, text.length() > 160 ? text.substring(0, 160) : text));
            }
        }
    }

    private static boolean containsAny(String value, List<String> words) {
        for (String w : words) if (value.contains(w)) return true;
        return false;
    }
}
