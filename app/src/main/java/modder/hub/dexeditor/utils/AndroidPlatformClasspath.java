package modder.hub.dexeditor.utils;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Installs and validates the SDK platform signatures used by the on-device ECJ compiler. */
public final class AndroidPlatformClasspath {
    private static final String[] REQUIRED = {
        "java/lang/Object.class",
        "java/lang/String.class",
        "java/lang/Error.class",
        "javax/net/ssl/HostnameVerifier.class",
        "javax/net/ssl/SSLSession.class"
    };

    private AndroidPlatformClasspath() {}

    /**
     * Installs the Android platform archive from the APK asset. AAPT2 expands
     * generated .gz assets and removes the suffix, so production APKs contain
     * a raw android.jar. Accept gzip too for compatibility with direct callers
     * and tests that provide the pre-packaging generated asset.
     */
    public static File provision(File cacheDir, InputStream bundledAsset) throws IOException {
        if (cacheDir == null || bundledAsset == null) {
            throw new IOException("The bundled Android platform classpath is unavailable.");
        }
        File root = new File(cacheDir, "java-classpath");
        if (!root.isDirectory() && !root.mkdirs()) {
            throw new IOException("Cannot create Java compiler classpath directory: " + root);
        }
        File destination = new File(root, "android.jar");
        if (isValid(destination)) return destination;

        File temporary = new File(root, "android.jar.tmp");
        if (temporary.exists() && !temporary.delete()) {
            throw new IOException("Cannot remove an incomplete Android classpath file.");
        }
        try (BufferedInputStream buffered = new BufferedInputStream(bundledAsset);
             FileOutputStream output = new FileOutputStream(temporary)) {
            buffered.mark(2);
            int first = buffered.read();
            int second = buffered.read();
            buffered.reset();
            InputStream source = first == 0x1f && second == 0x8b
                    ? new GZIPInputStream(buffered) : buffered;
            byte[] buffer = new byte[32768];
            int count;
            while ((count = source.read(buffer)) != -1) output.write(buffer, 0, count);
            output.getFD().sync();
            if (source != buffered) source.close();
        } catch (IOException error) {
            temporary.delete();
            throw new IOException("Unable to install the bundled Android platform classpath: "
                    + error.getMessage(), error);
        }
        if (!isValid(temporary)) {
            temporary.delete();
            throw new IOException("Bundled android.jar is invalid or lacks required Java/Android API signatures.");
        }
        if (destination.exists() && !destination.delete()) {
            temporary.delete();
            throw new IOException("Cannot replace the invalid cached android.jar.");
        }
        if (!temporary.renameTo(destination)) {
            temporary.delete();
            throw new IOException("Cannot install android.jar into " + destination.getAbsolutePath());
        }
        return destination;
    }

    public static boolean isValid(File jar) {
        if (jar == null || !jar.isFile() || jar.length() < 64) return false;
        try (ZipFile zip = new ZipFile(jar)) {
            for (String required : REQUIRED) {
                ZipEntry entry = zip.getEntry(required);
                if (entry == null || entry.isDirectory()) return false;
            }
            return true;
        } catch (IOException invalidArchive) {
            return false;
        }
    }
}
