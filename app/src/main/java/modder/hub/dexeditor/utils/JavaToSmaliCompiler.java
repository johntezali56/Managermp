package modder.hub.dexeditor.utils;

import com.googlecode.d2j.dex.Dex2jar;
import com.android.tools.r8.D8;
import com.android.tools.r8.D8Command;
import com.android.tools.r8.OutputMode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;

import org.eclipse.jdt.core.compiler.batch.BatchCompiler;

import java.io.File;
import java.io.FileInputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Converts one edited Java compilation unit to reviewable Smali.
 *
 * This class never mutates the live DEX project. The caller must explicitly
 * stage the returned Smali after the user reviews it.
 */
public final class JavaToSmaliCompiler {
    public static final int MIN_ANDROID_API = 30;

    private JavaToSmaliCompiler() {}

    public static final class Classpath {
        public final List<File> jars;
        public final File androidJar;

        Classpath(List<File> jars, File androidJar) {
            this.jars = jars;
            this.androidJar = androidJar;
        }
    }

    /**
     * Optional compiler libraries belong in <cacheDir>/java-classpath/.
     * Place android.jar there for Android framework symbols and dependency
     * JARs beside it. No files are downloaded or executed from this directory.
     */
    public static Classpath discoverClasspath(File cacheDir) {
        List<File> jars = new ArrayList<>();
        File root = cacheDir == null ? null : new File(cacheDir, "java-classpath");
        File androidJar = root == null ? null : new File(root, "android.jar");
        if (!AndroidPlatformClasspath.isValid(androidJar)) androidJar = null;
        if (root != null && root.isDirectory()) {
            File[] files = root.listFiles();
            if (files != null) {
                Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                for (File file : files) {
                    if (file.isFile() && file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".jar")
                            && !file.getName().equalsIgnoreCase("android.jar") && isJar(file)) {
                        jars.add(file);
                    }
                }
            }
        }
        return new Classpath(jars, androidJar);
    }

    public static final class Result {
        public final String smali;
        public final String diagnostics;
        public final File workspace;

        Result(String smali, String diagnostics, File workspace) {
            this.smali = smali;
            this.diagnostics = diagnostics;
            this.workspace = workspace;
        }
    }

    public static Result convert(File cacheDir, String classDescriptor, String javaSource,
                                 List<File> classpath, File androidJar,
                                 ClassTree classTree) throws Exception {
        if (cacheDir == null || classTree == null) {
            throw new IllegalArgumentException("The DEX project is not available.");
        }
        String internalName = toInternalName(classDescriptor);
        String simpleName = internalName.substring(internalName.lastIndexOf('/') + 1);
        if (simpleName.isEmpty() || javaSource == null || javaSource.trim().isEmpty()) {
            throw new IllegalArgumentException("The Java source is empty or the class name is invalid.");
        }

        File workspace = new File(cacheDir, "java-to-smali-" + System.nanoTime());
        File sourceRoot = new File(workspace, "src");
        File classOutput = new File(workspace, "classes");
        File dexOutput = new File(workspace, "dex");
        File packageDir = new File(sourceRoot, internalName.contains("/")
                ? internalName.substring(0, internalName.lastIndexOf('/')) : "");
        if (!packageDir.mkdirs() && !packageDir.isDirectory()) {
            throw new IllegalStateException("Unable to create the temporary Java workspace.");
        }
        if (!classOutput.mkdirs() || !dexOutput.mkdirs()) {
            deleteRecursively(workspace);
            throw new IllegalStateException("Unable to create compiler output folders.");
        }

        File sourceFile = new File(packageDir, simpleName + ".java");
        Files.write(sourceFile.toPath(), javaSource.getBytes(StandardCharsets.UTF_8));
        // ECJ otherwise reports Android javax.net.ssl types as split between
        // the unnamed module (android.jar) and java.base on the host runtime.
        // This ECJ 3.39 option preserves Android platform resolution.
        File ecjProperties = new File(workspace, "ecj.properties");
        Files.write(ecjProperties.toPath(),
                "org.eclipse.jdt.core.compiler.ignoreUnnamedModuleForSplitPackage=enabled\\n"
                        .getBytes(StandardCharsets.UTF_8));
        StringWriter compilerOutput = new StringWriter();
        StringBuilder command = new StringBuilder("-properties ")
                .append(quote(ecjProperties.getAbsolutePath()))
                .append(" -17 -proc:none -encoding UTF-8 -d ")
                .append(quote(classOutput.getAbsolutePath()));

        // With Java 17 compliance, ECJ requires Android APIs on the regular
        // classpath; -bootclasspath is unsupported for Java 9 and later.
        List<String> classpathEntries = new ArrayList<>();
        if (AndroidPlatformClasspath.isValid(androidJar)) {
            classpathEntries.add(androidJar.getAbsolutePath());
        }
        if (classpath != null) {
            for (File entry : classpath) {
                if (entry != null && entry.isFile() && isJar(entry)) classpathEntries.add(entry.getAbsolutePath());
            }
        }
        File projectClasses = buildProjectDexClasspath(workspace, classTree);
        if (projectClasses != null) classpathEntries.add(projectClasses.getAbsolutePath());
        if (!classpathEntries.isEmpty()) {
            command.append(" -classpath ").append(quote(join(classpathEntries)));
        }
        command.append(' ').append(quote(sourceFile.getAbsolutePath()));

        boolean compiled;
        try (PrintWriter out = new PrintWriter(compilerOutput);
             PrintWriter err = new PrintWriter(compilerOutput)) {
            compiled = BatchCompiler.compile(command.toString(), out, err, null);
            out.flush();
            err.flush();
        }
        String diagnostics = compilerOutput.toString().trim();
        if (!compiled) {
            deleteRecursively(workspace);
            String detail = diagnostics.isEmpty()
                    ? "The Java compiler returned no diagnostic details."
                    : diagnostics;
            if (!AndroidPlatformClasspath.isValid(androidJar)) {
                detail += "\n\nAndroid framework classes are unavailable. Add the matching Android SDK platform android.jar to "
                        + new File(cacheDir, "java-classpath/android.jar").getAbsolutePath() + ".";
            }
            throw new IllegalArgumentException(detail);
        }

        D8Command.Builder d8 = D8Command.builder()
                .addProgramFiles(classOutput.toPath())
                .setMinApiLevel(MIN_ANDROID_API)
                .setOutput(dexOutput.toPath(), OutputMode.DexIndexed);
        if (androidJar != null && androidJar.isFile()) {
            d8.addLibraryFiles(androidJar.toPath());
        }
        if (classpath != null) {
            for (File entry : classpath) {
                if (entry != null && entry.isFile() && !entry.equals(androidJar)) {
                    d8.addLibraryFiles(entry.toPath());
                }
            }
        }
        if (projectClasses != null) d8.addLibraryFiles(projectClasses.toPath());
        try {
            D8.run(d8.build());
        } catch (Throwable error) {
            deleteRecursively(workspace);
            throw error;
        }

        File dexFile = new File(dexOutput, "classes.dex");
        if (!dexFile.isFile()) {
            deleteRecursively(workspace);
            throw new IllegalStateException("D8 completed without producing classes.dex.");
        }

        String expectedDescriptor = "L" + internalName + ";";
        try (FileInputStream input = new FileInputStream(dexFile)) {
            DexBackedDexFile generated = DexBackedDexFile.fromInputStream(Opcodes.getDefault(), input);
            for (ClassDef definition : generated.getClasses()) {
                if (expectedDescriptor.equals(definition.getType())) {
                    String smali = classTree.getSmaliByType(definition);
                    if (smali == null || smali.trim().isEmpty()) {
                        throw new IllegalStateException("Baksmali returned empty output for " + expectedDescriptor);
                    }
                    return new Result(smali, diagnostics, workspace);
                }
            }
        }
        deleteRecursively(workspace);
        throw new IllegalArgumentException("The compiled DEX does not contain " + expectedDescriptor
                + ". Check that the Java package and class name match the selected class.");
    }

    public static void cleanup(Result result) {
        if (result != null && result.workspace != null) deleteRecursively(result.workspace);
    }

    /** Creates no-code JVM class signatures from the active DEX project for ECJ and D8. */
    private static File buildProjectDexClasspath(File workspace, ClassTree classTree) throws Exception {
        if (classTree.paths == null || classTree.paths.isEmpty()) return null;
        File output = new File(workspace, "project-dex-classpath");
        if (!output.mkdirs() && !output.isDirectory()) {
            throw new IllegalStateException("Cannot create temporary project classpath directory.");
        }
        int converted = 0;
        for (String path : classTree.paths) {
            if (path == null || path.trim().isEmpty()) continue;
            File dexFile = new File(path);
            if (!dexFile.isFile()) continue;
            try {
                Dex2jar.from(dexFile).noCode(true).to(output.toPath());
                converted++;
            } catch (Throwable error) {
                deleteRecursively(output);
                throw new IllegalArgumentException("Could not create compile-only project class signatures from "
                        + dexFile.getName() + ": " + error.getMessage(), error);
            }
        }
        return converted == 0 ? null : output;
    }
    private static boolean isJar(File file) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
            return zip.size() > 0;
        } catch (Exception invalid) {
            return false;
        }
    }

    private static String toInternalName(String descriptor) {
        if (descriptor == null) throw new IllegalArgumentException("Missing class descriptor.");
        String value = descriptor.trim();
        if (value.startsWith("L") && value.endsWith(";")) value = value.substring(1, value.length() - 1);
        value = value.replace('.', '/');
        if (value.isEmpty() || value.startsWith("/") || value.contains("..")) {
            throw new IllegalArgumentException("Invalid class descriptor: " + descriptor);
        }
        return value;
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String join(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (result.length() > 0) result.append(File.pathSeparator);
            result.append(value);
        }
        return result.toString();
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        // Best effort cleanup; the workspace is isolated under app cache.
        file.delete();
    }
}
