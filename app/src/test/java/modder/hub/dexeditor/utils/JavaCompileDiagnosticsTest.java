package modder.hub.dexeditor.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

/** Plain-language summary of the ECJ output seen when decompiled LSPatch Java was recompiled. */
public class JavaCompileDiagnosticsTest {

    private static final String BUNDLE = " Missing message: r in: org.eclipse.jdt.internal.compiler.messages";
    private static final String FILE = "/cache/src/org/lsposed/lspatch/metaloader/LSPAppComponentFactoryStub.java";

    /** Condensed from a real device log. */
    private static final String LSPATCH_LOG = String.join("\n",
            "----------",
            "1. ERROR in " + FILE + BUNDLE,
            "\tpackage org.lsposed.lspatch.metaloader;",
            "\t^",
            "The type android.content.pm.IPackageManager cannot be resolved. It is indirectly referenced from required type org.lsposed.external.i",
            "----------",
            "2. ERROR in " + FILE + BUNDLE,
            "\timport android.app.ActivityThread;",
            "\t       ^^^^^^^^^^^^^^^^^^^^^^^^^^",
            "The import android.app.ActivityThread cannot be resolved",
            "----------",
            "3. ERROR in " + FILE + BUNDLE,
            "\timport android.content.pm.IPackageManager;",
            "\t       ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^",
            "The import android.content.pm.IPackageManager cannot be resolved",
            "----------",
            "4. ERROR in " + FILE + BUNDLE,
            "\timport android.os.ServiceManager;",
            "\t       ^^^^^^^^^^^^^^^^^^^^^^^^^",
            "The import android.os.ServiceManager cannot be resolved",
            "----------",
            "5. WARNING in " + FILE + BUNDLE,
            "\tpublic static final HashMap a = new HashMap(4);",
            "\t                    ^^^^^^^",
            "HashMap is a raw type. References to generic type HashMap<K,V> should be parameterized",
            "----------",
            "6. ERROR in " + FILE + BUNDLE,
            "\tif (ActivityThread.currentActivityThread() == null) {",
            "\t    ^^^^^^^^^^^^^^",
            "ActivityThread cannot be resolved",
            "----------",
            "7. ERROR in " + FILE + BUNDLE,
            "\tIPackageManager asInterface = IPackageManager.Stub.asInterface(ServiceManager.getService(\"package\"));",
            "\t^^^^^^^^^^^^^^^",
            "IPackageManager cannot be resolved to a type",
            "----------",
            "8. ERROR in " + FILE + BUNDLE,
            "\tc2 = c3;",
            "\t     ^^",
            "c3 cannot be resolved to a variable",
            "----------",
            "9. ERROR in " + FILE + BUNDLE,
            "\tth.addSuppressed(th5);",
            "\t^^",
            "th cannot be resolved",
            "----------",
            "9 problems (8 errors, 1 warning)");

    @Test
    public void recognisesHiddenAndroidClassesAndDecompilerVariables() {
        JavaCompileDiagnostics.Summary s = JavaCompileDiagnostics.summarize(LSPATCH_LOG);
        assertEquals(8, s.errors);
        assertEquals(Arrays.asList("android.app.ActivityThread", "android.content.pm.IPackageManager",
                "android.os.ServiceManager"), s.platformTypes);
        assertEquals(Arrays.asList("c3", "th"), s.undeclaredVariables);
        // simple names already explained by a qualified import are not repeated
        assertTrue(s.otherUnresolved.isEmpty());
    }

    @Test
    public void errorTextDropsWarningsBoilerplateAndSummaryLine() {
        String text = JavaCompileDiagnostics.summarize(LSPATCH_LOG).errorText;
        assertFalse(text.contains("Missing message"));
        assertFalse(text.contains("WARNING"));
        assertFalse(text.contains("HashMap is a raw type"));
        assertFalse(text.contains("problems ("));
        assertTrue(text.startsWith("1. ERROR in " + FILE));
        assertTrue(text.contains("c3 cannot be resolved to a variable"));
    }

    @Test
    public void explanationIsActionable() {
        String e = JavaCompileDiagnostics.summarize(LSPATCH_LOG).explain();
        assertTrue(e.contains("8 errors"));
        assertTrue(e.contains("android.app.ActivityThread"));
        assertTrue(e.contains("c3, th"));
        assertTrue(e.contains("Nothing was changed"));
        assertTrue(e.contains("Smali tab"));
    }

    @Test
    public void listsOtherMissingClassesAndCapsLongLists() {
        StringBuilder log = new StringBuilder("----------\n");
        for (int i = 1; i <= 9; i++) {
            log.append(i).append(". ERROR in A.java").append(BUNDLE).append("\n\timport com.x.C").append(i)
                    .append(";\n\t^^\nThe import com.x.C").append(i).append(" cannot be resolved\n----------\n");
        }
        log.append("9 problems (9 errors, 0 warnings)");
        JavaCompileDiagnostics.Summary s = JavaCompileDiagnostics.summarize(log.toString());
        assertEquals(9, s.otherUnresolved.size());
        assertTrue(s.platformTypes.isEmpty());
        assertTrue(s.explain().contains("and 3 more"));
    }

    @Test
    public void toleratesNullAndEmptyInput() {
        assertEquals(0, JavaCompileDiagnostics.summarize(null).errors);
        assertEquals("", JavaCompileDiagnostics.summarize("").errorText);
    }
}
