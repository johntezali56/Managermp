package modder.hub.dexeditor.utils;

import com.googlecode.d2j.dex.Dex2jar;
import com.android.tools.r8.D8;
import com.android.tools.r8.D8Command;
import com.android.tools.r8.OutputMode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;

import org.eclipse.jdt.core.compiler.batch.BatchCompiler;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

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
        if (JavaSourceLayout.isPseudoJavaFallback(javaSource)) {
            throw new IllegalArgumentException("This is Darknet's readable JADX fallback, not compilable Java. "
                    + "The class can still be viewed and edited in Smali mode, but Java-to-Smali requires "
                    + "successful JADX decompilation.");
        }
        JavaSourceLayout.Layout sourceLayout = JavaSourceLayout.analyze(javaSource, internalName);
        if (sourceLayout.sourceInternalName == null || sourceLayout.sourceInternalName.isEmpty()) {
            throw new IllegalArgumentException("No top-level Java class, interface, enum, record, or annotation "
                    + "declaration was found.");
        }

        File workspace = new File(cacheDir, "java-to-smali-" + System.nanoTime());
        File sourceRoot = new File(workspace, "src");
        File classOutput = new File(workspace, "classes");
        File dexOutput = new File(workspace, "dex");
        File packageDir = new File(sourceRoot, sourceLayout.packagePath);
        if (!packageDir.mkdirs() && !packageDir.isDirectory()) {
            throw new IllegalStateException("Unable to create the temporary Java workspace.");
        }
        if (!classOutput.mkdirs() || !dexOutput.mkdirs()) {
            deleteRecursively(workspace);
            throw new IllegalStateException("Unable to create compiler output folders.");
        }

        File sourceFile = new File(packageDir, sourceLayout.sourceFileName);
        Files.write(sourceFile.toPath(), javaSource.getBytes(StandardCharsets.UTF_8));
        // ECJ otherwise reports Android javax.net.ssl types as split between
        // the unnamed module (android.jar) and java.base on the host runtime.
        // This ECJ 3.39 option preserves Android platform resolution.
        File ecjProperties = new File(workspace, "ecj.properties");
        Files.write(ecjProperties.toPath(),
                "org.eclipse.jdt.core.compiler.ignoreUnnamedModuleForSplitPackage=enabled\n"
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

        // JADX may legally emit a different Java top-level name than the original
        // DEX descriptor (especially for obfuscated/renamed classes). Re-map the
        // compiled class and its nested classes before D8 so the selected DEX
        // identity is preserved. This does not touch project DEX-to-JAR creation.
        remapCompiledClasses(classOutput, sourceLayout.sourceInternalName, internalName);

        // R8/D8 rejects a directory as an input ("Unsupported source file type"),
        // so hand it the individual .class files.
        List<File> classFiles = new ArrayList<>();
        collectClassFiles(classOutput, classFiles);
        if (classFiles.isEmpty()) {
            deleteRecursively(workspace);
            throw new IllegalStateException("The Java compiler produced no class files.");
        }
        List<java.nio.file.Path> programPaths = new ArrayList<>(classFiles.size());
        for (File classFile : classFiles) programPaths.add(classFile.toPath());
        D8Command.Builder d8 = D8Command.builder()
                .addProgramFiles(programPaths)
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
        if (projectClasses != null) {
            List<File> libraryFiles = new ArrayList<>();
            collectLibraryFiles(projectClasses, libraryFiles);
            for (File libraryFile : libraryFiles) d8.addLibraryFiles(libraryFile.toPath());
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

    static void remapCompiledClasses(File classOutput, String sourceInternalName,
                                     String targetInternalName) throws Exception {
        if (sourceInternalName.equals(targetInternalName)) return;
        File remappedRoot = new File(classOutput.getParentFile(), "remapped-classes");
        if (!remappedRoot.mkdirs() && !remappedRoot.isDirectory()) {
            throw new IllegalStateException("Unable to create remapped class output.");
        }
        final String sourcePrefix = sourceInternalName + "$";
        final String targetPrefix = targetInternalName + "$";
        final Remapper remapper = new Remapper() {
            @Override
            public String map(String internalName) {
                if (sourceInternalName.equals(internalName)) return targetInternalName;
                if (internalName.startsWith(sourcePrefix)) {
                    return targetPrefix + internalName.substring(sourcePrefix.length());
                }
                return internalName;
            }
        };
        List<File> classFiles = new ArrayList<>();
        collectClassFiles(classOutput, classFiles);
        if (classFiles.isEmpty()) {
            deleteRecursively(remappedRoot);
            throw new IllegalArgumentException("ECJ produced no class files for the selected Java type.");
        }
        for (File input : classFiles) {
            byte[] bytes = Files.readAllBytes(input.toPath());
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(0);
            reader.accept(new ClassRemapper(writer, remapper), 0);
            String relative = classOutput.toPath().relativize(input.toPath()).toString();
            String mappedRelative = relative;
            String sourcePath = sourceInternalName.replace('/', File.separatorChar);
            String targetPath = targetInternalName.replace('/', File.separatorChar);
            if (mappedRelative.equals(sourcePath + ".class")) {
                mappedRelative = targetPath + ".class";
            } else if (mappedRelative.startsWith(sourcePath + "$")) {
                mappedRelative = targetPath + mappedRelative.substring(sourcePath.length());
            }
            File output = new File(remappedRoot, mappedRelative);
            File parent = output.getParentFile();
            if (!parent.mkdirs() && !parent.isDirectory()) {
                throw new IllegalStateException("Unable to create remapped package directory.");
            }
            Files.write(output.toPath(), writer.toByteArray());
        }
        deleteRecursively(classOutput);
        if (!classOutput.mkdirs()) {
            throw new IllegalStateException("Unable to recreate compiler output directory.");
        }
        copyDirectory(remappedRoot, classOutput);
        deleteRecursively(remappedRoot);
    }

    /** Jars and .class files under {@code root}; D8 does not accept directories as library input. */
    private static void collectLibraryFiles(File root, List<File> result) {
        if (root.isFile()) {
            result.add(root);
            return;
        }
        File[] children = root.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) collectLibraryFiles(child, result);
            else {
                String name = child.getName();
                if (name.endsWith(".jar") || name.endsWith(".class")) result.add(child);
            }
        }
    }

    private static void collectClassFiles(File root, List<File> result) {
        File[] children = root.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) collectClassFiles(child, result);
            else if (child.getName().endsWith(".class")) result.add(child);
        }
    }

    private static void copyDirectory(File source, File target) throws Exception {
        File[] children = source.listFiles();
        if (children == null) return;
        for (File child : children) {
            File destination = new File(target, child.getName());
            if (child.isDirectory()) {
                if (!destination.mkdirs() && !destination.isDirectory()) {
                    throw new IllegalStateException("Unable to copy remapped class directory.");
                }
                copyDirectory(child, destination);
            } else {
                Files.copy(child.toPath(), destination.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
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
