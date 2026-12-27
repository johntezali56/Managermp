package io.github.johntezali56.feature.sdk;

import static org.junit.Assert.assertEquals;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class SdkScannerTest {
    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    private void write(String path, String text) throws IOException {
        File file = new File(temp.getRoot(), path);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void separatesTheSdkFromItsCallers() throws IOException {
        write("smali/classes/com/bytedance/sdk/Ad.smali", ".class Lcom/bytedance/sdk/Ad;\n");
        write("smali/classes/com/game/Main.smali",
                ".class Lcom/game/Main;\n    invoke-static {}, Lcom/bytedance/sdk/Ad;->init()V\n"
                        + "    const-string v0, \"com.bytedance.sdk.Ad\"\n");
        write("AndroidManifest.xml", "<provider android:name=\"com.bytedance.sdk.Provider\"/>\n");
        write("lib/arm64-v8a/libpangle.so", "x");

        SdkScanner.Report report = SdkScanner.scan(temp.getRoot(), "com.bytedance, pangle");

        assertEquals(2, report.callers.size());
        assertEquals(2, report.callers.get(0).line);
        assertEquals(1, report.manifest.size());
        assertEquals(Integer.valueOf(1), report.folders.get("smali/classes/com/bytedance"));
        assertEquals("lib/arm64-v8a/libpangle.so", report.files.get(0));
    }
}
