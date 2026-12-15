package modder.hub.dexeditor.utils;

import org.eclipse.jdt.core.compiler.batch.BatchCompiler;
import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.*;
import static org.junit.Assert.*;

public class JavaToSmaliClasspathTest {
    private static final String[] REQUIRED = {
        "java/lang/Object.class", "java/lang/String.class", "java/lang/Error.class",
        "javax/net/ssl/HostnameVerifier.class", "javax/net/ssl/SSLSession.class"
    };

    private File createFixture(File root, String name) throws Exception {
        File compressed = new File(root, name);
        try (GZIPOutputStream gzip = new GZIPOutputStream(new FileOutputStream(compressed));
             ZipOutputStream zip = new ZipOutputStream(gzip)) {
            for (String entry : REQUIRED) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(new byte[] {0});
                zip.closeEntry();
            }
        }
        return compressed;
    }

    private File createRawFixture(File root, String name) throws Exception {
        File raw = new File(root, name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(raw))) {
            for (String entry : REQUIRED) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(new byte[] {0});
                zip.closeEntry();
            }
        }
        return raw;
    }

    @Test public void provisionsMissingPlatformJarAndCachesIt() throws Exception {
        File root = Files.createTempDirectory("darknet-classpath").toFile();
        File compressed = createFixture(root, "fixture.gz");
        File installed = AndroidPlatformClasspath.provision(root, new FileInputStream(compressed));
        assertTrue(AndroidPlatformClasspath.isValid(installed));
        long length = installed.length();
        File cached = AndroidPlatformClasspath.provision(root, new ByteArrayInputStream(new byte[0]));
        assertEquals(installed.getCanonicalFile(), cached.getCanonicalFile());
        assertEquals(length, cached.length());
    }

    @Test public void provisionsRawAndroidAssetAndCachesIt() throws Exception {
        File root = Files.createTempDirectory("darknet-classpath-raw").toFile();
        File raw = createRawFixture(root, "android.jar");
        File installed = AndroidPlatformClasspath.provision(root, new FileInputStream(raw));
        assertTrue(AndroidPlatformClasspath.isValid(installed));
        assertEquals(raw.length(), installed.length());
    }

    @Test public void replacesCorruptCachedPlatformJar() throws Exception {
        File root = Files.createTempDirectory("darknet-classpath-corrupt").toFile();
        File directory = new File(root, "java-classpath");
        assertTrue(directory.mkdirs());
        Files.write(new File(directory, "android.jar").toPath(), "bad".getBytes(StandardCharsets.UTF_8));
        File compressed = createFixture(root, "valid.gz");
        assertTrue(AndroidPlatformClasspath.isValid(AndroidPlatformClasspath.provision(root,
                new FileInputStream(compressed))));
    }

    @Test public void dex2jarHasAsmCommonsRuntimeDependency() throws Exception {
        assertNotNull(Class.forName("org.objectweb.asm.commons.ClassRemapper"));
    }

    @Test public void ecjCompilesAndroidSslApiWithoutJdkModuleConflicts() throws Exception {
        File platform = new File(System.getProperty("darknet.android.platform.jar"));
        assertTrue("compileSdk android.jar missing or invalid", AndroidPlatformClasspath.isValid(platform));
        File root = Files.createTempDirectory("darknet-ecj-android-api").toFile();
        File output = new File(root, "classes");
        assertTrue(output.mkdirs());
        File source = new File(root, "PlatformSslProbe.java");
        String code = "package test;\n"
                + "import javax.net.ssl.HostnameVerifier;\n"
                + "import javax.net.ssl.SSLSession;\n"
                + "public final class PlatformSslProbe implements HostnameVerifier { "
                + "public boolean verify(String host, SSLSession session) { return host != null && session != null; } }\n";
        Files.write(source.toPath(), code.getBytes(StandardCharsets.UTF_8));
        File ecjProperties = new File(root, "ecj.properties");
        Files.write(ecjProperties.toPath(),
                "org.eclipse.jdt.core.compiler.ignoreUnnamedModuleForSplitPackage=enabled\n"
                        .getBytes(StandardCharsets.UTF_8));
        StringWriter diagnostics = new StringWriter();
        boolean success;
        try (PrintWriter out = new PrintWriter(diagnostics); PrintWriter err = new PrintWriter(diagnostics)) {
            String command = "-properties \"" + ecjProperties.getAbsolutePath()
                    + "\" -17 -proc:none -encoding UTF-8 -classpath \"" + platform.getAbsolutePath()
                    + "\" -d \"" + output.getAbsolutePath() + "\" \"" + source.getAbsolutePath() + "\"";
            success = BatchCompiler.compile(command, out, err, null);
        }
        assertTrue("ECJ diagnostics: " + diagnostics, success);
        assertTrue(new File(output, "test/PlatformSslProbe.class").isFile());
    }

    @Test public void discoverClasspathFindsValidPlatformAndDependencyJars() throws Exception {
        File root = Files.createTempDirectory("darknet-discovery").toFile();
        File classpathDir = new File(root, "java-classpath");
        assertTrue(classpathDir.mkdirs());
        File androidJar = new File(classpathDir, "android.jar");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(androidJar))) {
            for (String entry : REQUIRED) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(new byte[] {0});
                zip.closeEntry();
            }
        }
        File dependency = new File(classpathDir, "project-dependency.jar");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(dependency))) {
            zip.putNextEntry(new ZipEntry("com/offline/server/Dependency.class"));
            zip.write(new byte[] {0});
            zip.closeEntry();
        }
        Files.write(new File(classpathDir, "broken.jar").toPath(), "not a jar".getBytes(StandardCharsets.UTF_8));

        JavaToSmaliCompiler.Classpath discovered = JavaToSmaliCompiler.discoverClasspath(root);
        assertEquals(androidJar.getCanonicalFile(), discovered.androidJar.getCanonicalFile());
        assertEquals(1, discovered.jars.size());
        assertEquals(dependency.getCanonicalFile(), discovered.jars.get(0).getCanonicalFile());
    }

}
