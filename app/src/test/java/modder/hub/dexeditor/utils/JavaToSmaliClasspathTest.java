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
        File gzipFile = new File(root, name);
        try (GZIPOutputStream gzip = new GZIPOutputStream(new FileOutputStream(gzipFile));
             ZipOutputStream zip = new ZipOutputStream(gzip)) {
            for (String entry : REQUIRED) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(new byte[] {0});
                zip.closeEntry();
            }
        }
        return gzipFile;
    }

    @Test public void provisionsMissingPlatformJarAndCachesIt() throws Exception {
        File root = Files.createTempDirectory("darknet-classpath").toFile();
        File compressed = createFixture(root, "fixture.jar.gz");
        File installed = AndroidPlatformClasspath.provision(root, new FileInputStream(compressed));
        assertTrue(AndroidPlatformClasspath.isValid(installed));
        long length = installed.length();
        File cached = AndroidPlatformClasspath.provision(root, new ByteArrayInputStream(new byte[0]));
        assertEquals(installed.getCanonicalFile(), cached.getCanonicalFile());
        assertEquals(length, cached.length());
    }

    @Test public void replacesCorruptCachedPlatformJar() throws Exception {
        File root = Files.createTempDirectory("darknet-classpath-corrupt").toFile();
        File directory = new File(root, "java-classpath");
        assertTrue(directory.mkdirs());
        Files.write(new File(directory, "android.jar").toPath(), "bad".getBytes(StandardCharsets.UTF_8));
        File compressed = createFixture(root, "valid.gz");
        File installed = AndroidPlatformClasspath.provision(root, new FileInputStream(compressed));
        assertTrue(AndroidPlatformClasspath.isValid(installed));
    }

    @Test public void ecjCompilesOfflineServerInnerClassWithSslSymbols() throws Exception {
        File platform = new File(System.getProperty("darknet.android.platform.jar"));
        assertTrue("compileSdk android.jar missing or invalid", AndroidPlatformClasspath.isValid(platform));
        File root = Files.createTempDirectory("darknet-ecj-offline-server").toFile();
        File source = new File(root, "OfflineServer$2.java");
        File output = new File(root, "classes");
        assertTrue(output.mkdirs());
        String code = "package com.offline.server;\n"
            + "import javax.net.ssl.HostnameVerifier;\n"
            + "import javax.net.ssl.SSLSession;\n"
            + "final class OfflineServer { static boolean trusted(String host) { return host != null; } }\n"
            + "class OfflineServer$2 implements HostnameVerifier { public boolean verify(String host, SSLSession session) { return OfflineServer.trusted(host); } }\n";
        Files.write(source.toPath(), code.getBytes(StandardCharsets.UTF_8));
        StringWriter diagnostics = new StringWriter();
        boolean success;
        try (PrintWriter out = new PrintWriter(diagnostics); PrintWriter err = new PrintWriter(diagnostics)) {
            String command = "-17 -proc:none -encoding UTF-8 -classpath \"" + platform.getAbsolutePath()
                + "\" -d \"" + output.getAbsolutePath() + "\" \"" + source.getAbsolutePath() + "\"";
            success = BatchCompiler.compile(command, out, err, null);
        }
        assertTrue("ECJ diagnostics: " + diagnostics, success);
        assertTrue(new File(output, "com/offline/server/OfflineServer$2.class").isFile());
    }
}
