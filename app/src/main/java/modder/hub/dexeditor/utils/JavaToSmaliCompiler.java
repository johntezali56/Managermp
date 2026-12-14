package modder.hub.dexeditor.utils;

import com.android.tools.r8.D8;
import com.android.tools.r8.D8Command;
import com.android.tools.r8.OutputMode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;

import org.eclipse.jdt.core.compiler.batch.BatchCompiler;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.PrintWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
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
        ByteArrayOutputStream compilerOutput = new ByteArrayOutputStream();
        StringBuilder command = new StringBuilder("-17 -proc:none -encoding UTF-8 -d ")
                .append(quote(classOutput.getAbsolutePath()));

        List<String> classpathEntries = new ArrayList<>();
        if (classpath != null) {
            for (File entry : classpath) {
                if (entry != null && entry.isFile()) classpathEntries.add(entry.getAbsolutePath());
            }
        }
        if (androidJar != null && androidJar.isFile()) {
            classpathEntries.add(androidJar.getAbsolutePath());
        }
        if (!classpathEntries.isEmpty()) {
            command.append(" -classpath ").append(quote(join(classpathEntries)));
        }
        command.append(' ').append(quote(sourceFile.getAbsolutePath()));

        boolean compiled;
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(compilerOutput, StandardCharsets.UTF_8), true);
             PrintWriter err = new PrintWriter(compilerOutput, true, StandardCharsets.UTF_8)) {
            compiled = BatchCompiler.compile(command.toString(), out, err, null);
        }
        String diagnostics = new String(compilerOutput.toByteArray(), StandardCharsets.UTF_8);
        if (!compiled) {
            deleteRecursively(workspace);
            throw new IllegalArgumentException(diagnostics.isEmpty()
                    ? "Java compilation failed. Check the source and its classpath."
                    : diagnostics);
        }

        D8Command.Builder d8 = D8Command.builder()
                .addProgramFiles(classOutput.toPath())
                .setMinApiLevel(MIN_ANDROID_API)
                .setOutput(dexOutput.toPath(), OutputMode.DexIndexed);
        if (androidJar != null && androidJar.isFile()) {
            d8.addLibraryFiles(androidJar.toPath());
        }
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
