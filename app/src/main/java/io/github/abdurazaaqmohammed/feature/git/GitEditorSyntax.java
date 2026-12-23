package io.github.abdurazaaqmohammed.feature.git;

import android.content.Context;

import org.eclipse.tm4e.core.registry.IThemeSource;

import java.util.Locale;

import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver;
import io.github.rosemoe.sora.widget.CodeEditor;

/** Syntax colours for the Git editor, from the grammars and themes already in the app assets. */
final class GitEditorSyntax {
    private GitEditorSyntax() {}

    private static boolean ready;

    /** TextMate scope for a file name, or an empty string for plain text. */
    static String scopeFor(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        String ext = name.substring(name.lastIndexOf('.') + 1);
        return switch (ext) {
            case "js", "mjs", "cjs", "jsx", "ts", "tsx" -> "source.js";
            case "java", "kt", "gradle" -> "source.java";
            case "json" -> "source.json";
            case "xml", "svg" -> "text.xml";
            case "html", "htm" -> "text.html.basic";
            case "css" -> "source.css";
            case "md" -> "text.html.markdown";
            case "py" -> "source.python";
            case "sh", "gradlew" -> "source.shell";
            case "c", "h" -> "source.c";
            case "cpp", "hpp", "cc" -> "source.cpp";
            case "rs" -> "source.rust";
            case "lua" -> "source.lua";
            case "smali" -> "source.smali";
            case "properties", "prop" -> "source.prop";
            default -> "";
        };
    }

    /** Colouring is optional: any failure leaves the file readable as plain text. */
    static void apply(CodeEditor editor, String path) {
        Context context = editor.getContext().getApplicationContext();
        try {
            if (!ready) {
                FileProviderRegistry.getInstance().addFileProvider(new AssetsFileResolver(context.getAssets()));
                GrammarRegistry.getInstance().loadGrammars("languages.json");
                ready = true;
            }
            String theme = ThemeRegistry.isDarkTheme(editor.getContext()) ? "dark.json" : "light.json";
            io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry themes =
                    io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry.getInstance();
            themes.loadTheme(IThemeSource.fromInputStream(
                    context.getAssets().open("themes/" + theme), theme, null));
            themes.setTheme(theme);
            editor.setColorScheme(TextMateColorScheme.create(themes));
            String scope = scopeFor(path);
            editor.setEditorLanguage(scope.isEmpty() ? new EmptyLanguage()
                    : TextMateLanguage.create(scope, GrammarRegistry.getInstance(), true));
        } catch (Exception e) {
            editor.setEditorLanguage(new EmptyLanguage());
        }
    }
}
