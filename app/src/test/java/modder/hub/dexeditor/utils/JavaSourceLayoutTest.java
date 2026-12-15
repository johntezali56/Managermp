package modder.hub.dexeditor.utils;

import org.junit.Test;
import static org.junit.Assert.*;

public class JavaSourceLayoutTest {
    @Test public void usesPublicTypeNameInsteadOfObfuscatedDexName() {
        JavaSourceLayout.Layout layout = JavaSourceLayout.analyze(
                "package com.example; public final class C0000 {}",
                "com/example/ʻ");
        assertEquals("com/example", layout.packagePath);
        assertEquals("C0000.java", layout.sourceFileName);
        assertEquals("com/example/C0000", layout.sourceInternalName);
    }

    @Test public void usesFirstTopLevelTypeWhenNoPublicTypeExists() {
        JavaSourceLayout.Layout layout = JavaSourceLayout.analyze(
                "package sample; final class Helper {} class Other {}",
                "sample/Obfuscated");
        assertEquals("Helper.java", layout.sourceFileName);
        assertEquals("sample/Helper", layout.sourceInternalName);
    }

    @Test public void ignoresFakeDeclarationsInsideCommentsAndStrings() {
        JavaSourceLayout.Layout layout = JavaSourceLayout.analyze(
                "/* public class Fake {} */ package sample; "
                        + "class Real { String text = \"public class Nope {}\"; }",
                "sample/Real");
        assertEquals("Real.java", layout.sourceFileName);
    }

    @Test public void supportsUnicodeJavaIdentifiers() {
        JavaSourceLayout.Layout layout = JavaSourceLayout.analyze(
                "package sample; public class ʻClass {}",
                "sample/ʻ");
        assertEquals("ʻClass.java", layout.sourceFileName);
    }

    @Test public void detectsReadableJadxFallbackAsNonCompilable() {
        assertTrue(JavaSourceLayout.isPseudoJavaFallback(
                "// Fallback structured view (JADX could not decompile cleanly)\nclass Example {}"));
        assertFalse(JavaSourceLayout.isPseudoJavaFallback("package sample; class Example {}"));
    }

    @Test public void reportsMissingTopLevelType() {
        try {
            JavaSourceLayout.analyze("package sample; // no type", "sample/NoType");
            fail("Expected missing type diagnostic");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("top-level"));
        }
    }
}
