package modder.hub.dexeditor.utils;

import java.io.File;
import java.io.FileInputStream;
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

    public static File provision(File cacheDir, InputStream compressedAsset) throws IOException {
        if (cacheDir == null || compressedAsset == null) {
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
        try (InputStream input = new GZIPInputStream(compressedAsset);
             FileOutputStream output = new FileOutputStream(temporary)) {
            byte[] buffer = new byte[32768];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.getFD().sync();
        } catch (IOException error) {
            temporary.delete();
            throw new IOException("Unable to unpack the bundled Android platform classpath: "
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
        if (jar == null || !jar.isFile() || jar.length() < 1024) return false;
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
