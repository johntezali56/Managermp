package modder.hub.dexeditor.utils;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the compilation-unit package and top-level type without being fooled
 * by declarations inside comments, strings, character literals, or nested types.
 */
final class JavaSourceLayout {
    static final class Layout {
        final String packagePath;
        final String sourceFileName;
        final String sourceInternalName;

        Layout(String packagePath, String sourceFileName, String sourceInternalName) {
            this.packagePath = packagePath;
            this.sourceFileName = sourceFileName;
            this.sourceInternalName = sourceInternalName;
        }
    }

    private JavaSourceLayout() {}

    static boolean isPseudoJavaFallback(String source) {
        return source != null && source.contains("Fallback structured view (JADX could not decompile cleanly)");
    }

    static Layout analyze(String source, String selectedInternalName) {
        if (source == null) throw new IllegalArgumentException("Java source is missing.");
        List<String> tokens = tokenize(source);
        String packageName = "";
        for (int i = 0; i < tokens.size(); i++) {
            if ("package".equals(tokens.get(i))) {
                StringBuilder name = new StringBuilder();
                for (int j = i + 1; j < tokens.size() && !";".equals(tokens.get(j)); j++) {
                    name.append(tokens.get(j));
                }
                packageName = name.toString();
                break;
            }
        }

        String firstType = null;
        String publicType = null;
        int depth = 0;
        int declarationSegmentStart = 0;
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if (depth == 0) {
                boolean annotationType = "@".equals(token) && i + 2 < tokens.size()
                        && "interface".equals(tokens.get(i + 1));
                boolean typeKeyword = "class".equals(token) || "interface".equals(token)
                        || "enum".equals(token) || "record".equals(token) || annotationType;
                if (typeKeyword) {
                    int nameIndex = annotationType ? i + 2 : i + 1;
                    if (nameIndex < tokens.size() && isIdentifier(tokens.get(nameIndex))) {
                        String name = tokens.get(nameIndex);
                        if (firstType == null) firstType = name;
                        boolean isPublic = false;
                        for (int j = declarationSegmentStart; j < i; j++) {
                            if ("public".equals(tokens.get(j))) {
                                isPublic = true;
                                break;
                            }
                        }
                        if (isPublic && publicType == null) publicType = name;
                    }
                }
                if (";".equals(token) || "}".equals(token)) declarationSegmentStart = i + 1;
            }
            if ("{".equals(token)) depth++;
            else if ("}".equals(token) && depth > 0) depth--;
        }

        String typeName = publicType != null ? publicType : firstType;
        if (typeName == null) {
            throw new IllegalArgumentException("No top-level Java type declaration was found.");
        }
        if (!isIdentifier(typeName)) {
            throw new IllegalArgumentException("The declared Java type name is not a valid Java identifier: " + typeName);
        }
        String packagePath = packageName.replace('.', '/');
        String sourceInternalName = packagePath.isEmpty() ? typeName : packagePath + "/" + typeName;
        return new Layout(packagePath, typeName + ".java", sourceInternalName);
    }

    private static boolean isIdentifier(String value) {
        if (value == null || value.isEmpty()) return false;
        int offset = 0;
        int first = value.codePointAt(offset);
        if (!Character.isJavaIdentifierStart(first)) return false;
        offset += Character.charCount(first);
        while (offset < value.length()) {
            int cp = value.codePointAt(offset);
            if (!Character.isJavaIdentifierPart(cp)) return false;
            offset += Character.charCount(cp);
        }
        return true;
    }

    private static List<String> tokenize(String source) {
        List<String> result = new ArrayList<>();
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
                i += 2;
                while (i < source.length() && source.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < source.length() && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) i++;
                i = Math.min(source.length(), i + 2);
                continue;
            }
            if (c == '"' || c == '\'') {
                char quote = c;
                i++;
                while (i < source.length()) {
                    char current = source.charAt(i++);
                    if (current == '\\' && i < source.length()) i++;
                    else if (current == quote) break;
                }
                result.add("<literal>");
                continue;
            }
            if (Character.isJavaIdentifierStart(c)) {
                int start = i++;
                while (i < source.length() && Character.isJavaIdentifierPart(source.charAt(i))) i++;
                result.add(source.substring(start, i));
                continue;
            }
            result.add(String.valueOf(c));
            i++;
        }
        return result;
    }
}
