package io.github.johntezali56.feature.js;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A small JavaScript lexer: enough to tell strings, template literals, regular expressions,
 * numbers, comments, identifiers and punctuation apart so tools can rewrite code without a
 * full parser. It never throws on odd input; unknown characters become one-character punctuation.
 */
final class JsTokenizer {
    static final int WS = 0, COMMENT = 1, STRING = 2, TEMPLATE = 3, REGEX = 4, NUMBER = 5, IDENT = 6, PUNCT = 7;

    static final class Token {
        final int type;
        final String text;
        /** True for the ) that ends an if, while or for condition: a regex may follow it. */
        boolean endsCondition;
        /** Offset of the first character in the source. */
        int start;
        /** True when whitespace (or a comment) separated this token from the previous one. */
        boolean wsBefore;
        /** True when a line break lies between this token and the previous significant one. */
        boolean nlBefore;
        /** For template tokens: identifiers used inside ${...}. */
        List<String> templateIdents;

        Token(int type, String text) {
            this.type = type;
            this.text = text;
        }

        boolean is(String s) {
            return text.equals(s) && (type == PUNCT || type == IDENT);
        }

        @Override
        public String toString() {
            return text;
        }
    }

    static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            "break", "case", "catch", "class", "const", "continue", "debugger", "default", "delete", "do",
            "else", "enum", "export", "extends", "false", "finally", "for", "function", "if", "import", "in",
            "instanceof", "new", "null", "return", "super", "switch", "this", "throw", "true", "try",
            "typeof", "var", "void", "while", "with", "yield", "let", "static", "await", "async", "of",
            "get", "set", "undefined", "NaN", "Infinity", "arguments", "eval"));

    private static final Set<String> REGEX_AFTER_KEYWORD = new HashSet<>(Arrays.asList(
            "return", "typeof", "instanceof", "in", "of", "new", "delete", "void", "throw", "case", "do",
            "else", "yield", "await"));

    private static final String[] PUNCTS = {
            ">>>=", "...", "===", "!==", "**=", "<<=", ">>=", ">>>", "&&=", "||=", "??=",
            "=>", "==", "!=", "<=", ">=", "&&", "||", "??", "?.", "++", "--", "+=", "-=", "*=", "/=", "%=",
            "&=", "|=", "^=", "**", "<<", ">>"};

    /** Significant tokens only (no whitespace tokens); comments are kept as COMMENT tokens. */
    static List<Token> tokenize(String s) {
        List<Token> out = new ArrayList<>();
        int n = s.length();
        int i = 0;
        boolean ws = false;
        boolean nl = false;
        Token prevSig = null;
        java.util.ArrayDeque<Boolean> parens = new java.util.ArrayDeque<>();
        if (s.startsWith("#!")) {
            int e = s.indexOf('\n');
            if (e < 0) e = n;
            Token t = new Token(COMMENT, s.substring(0, e));
            t.start = 0;
            out.add(t);
            i = e;
        }
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029') {
                ws = true;
                nl = true;
                i++;
                continue;
            }
            if (Character.isWhitespace(c) || c == '\uFEFF' || c == '\u00A0') {
                ws = true;
                i++;
                continue;
            }
            Token t;
            int start = i;
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                while (i < n && s.charAt(i) != '\n' && s.charAt(i) != '\r') i++;
                t = new Token(COMMENT, s.substring(start, i));
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                int e = s.indexOf("*/", i + 2);
                i = e < 0 ? n : e + 2;
                t = new Token(COMMENT, s.substring(start, i));
                if (t.text.indexOf('\n') >= 0) nl = true;
            } else if (c == '"' || c == '\'') {
                i++;
                while (i < n) {
                    char d = s.charAt(i);
                    if (d == '\\') {
                        // A backslash before CRLF continues the line: skip all three.
                        i += s.startsWith("\r\n", i + 1) ? 3 : 2;
                        continue;
                    }
                    i++;
                    if (d == c || d == '\n') break;
                }
                if (i > n) i = n;
                t = new Token(STRING, s.substring(start, i));
            } else if (c == '`') {
                List<String> idents = new ArrayList<>();
                i = scanTemplate(s, i, idents);
                t = new Token(TEMPLATE, s.substring(start, i));
                t.templateIdents = idents;
            } else if (isDigit(c) || (c == '.' && i + 1 < n && isDigit(s.charAt(i + 1)))) {
                i = scanNumber(s, i);
                t = new Token(NUMBER, s.substring(start, i));
            } else if (isIdentStart(c) || c == '#' || c == '\\') {
                i++;
                while (i < n && (isIdentPart(s.charAt(i)) || s.charAt(i) == '\\')) {
                    if (s.charAt(i) == '\\') i++;
                    i++;
                }
                if (i > n) i = n;
                t = new Token(IDENT, s.substring(start, i));
            } else if (c == '/' && regexAllowed(prevSig)) {
                i = scanRegex(s, i);
                t = new Token(REGEX, s.substring(start, i));
            } else {
                String p = null;
                for (String cand : PUNCTS) {
                    if (s.startsWith(cand, i)) {
                        if (cand.equals("?.") && i + 2 < n && isDigit(s.charAt(i + 2))) continue;
                        p = cand;
                        break;
                    }
                }
                if (p == null) p = String.valueOf(c);
                i += p.length();
                t = new Token(PUNCT, p);
            }
            t.start = start;
            t.wsBefore = ws;
            t.nlBefore = nl;
            ws = false;
            if (t.type == COMMENT) {
                // A comment hides the break inside it from the next token only through nl.
                out.add(t);
                ws = true;
                if (t.text.startsWith("//")) nl = true;
                else if (!t.text.contains("\n")) nl = t.nlBefore;
                continue;
            }
            nl = false;
            if (t.is("(")) {
                parens.push(prevSig != null && (prevSig.is("if") || prevSig.is("while")
                        || prevSig.is("for")));
            } else if (t.is(")") && !parens.isEmpty()) {
                t.endsCondition = parens.pop();
            }
            out.add(t);
            prevSig = t;
        }
        return out;
    }

    private static boolean regexAllowed(Token prev) {
        if (prev == null) return true;
        switch (prev.type) {
            case NUMBER: case STRING: case TEMPLATE: case REGEX:
                return false;
            case IDENT:
                return REGEX_AFTER_KEYWORD.contains(prev.text);
            case PUNCT:
                String p = prev.text;
                if (prev.endsCondition) return true;
                return !(p.equals(")") || p.equals("]") || p.equals("}") || p.equals("++") || p.equals("--"));
            default:
                return true;
        }
    }

    private static int scanRegex(String s, int i) {
        int n = s.length();
        i++;
        boolean inClass = false;
        while (i < n) {
            char d = s.charAt(i);
            if (d == '\\') {
                i += 2;
                continue;
            }
            if (d == '\n') break;
            if (d == '[') inClass = true;
            else if (d == ']') inClass = false;
            else if (d == '/' && !inClass) {
                i++;
                break;
            }
            i++;
        }
        while (i < n && isIdentPart(s.charAt(i))) i++;
        return Math.min(i, n);
    }

    private static int scanNumber(String s, int i) {
        int n = s.length();
        if (s.charAt(i) == '0' && i + 1 < n && "xXbBoO".indexOf(s.charAt(i + 1)) >= 0) {
            i += 2;
            while (i < n && (Character.digit(s.charAt(i), 16) >= 0 || s.charAt(i) == '_')) i++;
            if (i < n && s.charAt(i) == 'n') i++;
            return i;
        }
        while (i < n && (isDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
        if (i < n && s.charAt(i) == '.') {
            i++;
            while (i < n && (isDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
        }
        if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            int j = i + 1;
            if (j < n && (s.charAt(j) == '+' || s.charAt(j) == '-')) j++;
            if (j < n && isDigit(s.charAt(j))) {
                i = j;
                while (i < n && isDigit(s.charAt(i))) i++;
            }
        }
        if (i < n && s.charAt(i) == 'n') i++;
        return i;
    }

    /** Returns the index just past the closing backtick; collects identifiers inside ${...}. */
    private static int scanTemplate(String s, int i, List<String> idents) {
        int n = s.length();
        i++;
        while (i < n) {
            char d = s.charAt(i);
            if (d == '\\') {
                i += 2;
                continue;
            }
            if (d == '`') return i + 1;
            if (d == '$' && i + 1 < n && s.charAt(i + 1) == '{') {
                int depth = 1;
                int exprStart = i + 2;
                int j = exprStart;
                while (j < n && depth > 0) {
                    char e = s.charAt(j);
                    if (e == '{') depth++;
                    else if (e == '}') depth--;
                    else if (e == '"' || e == '\'') {
                        j++;
                        while (j < n && s.charAt(j) != e) {
                            if (s.charAt(j) == '\\') j++;
                            j++;
                        }
                    } else if (e == '`') {
                        j = scanTemplate(s, j, idents) - 1;
                    }
                    j++;
                }
                int exprEnd = Math.min(j - 1, n);
                if (exprEnd > exprStart) {
                    for (Token t : tokenize(s.substring(exprStart, exprEnd))) {
                        if (t.type == IDENT) idents.add(t.text);
                        if (t.templateIdents != null) idents.addAll(t.templateIdents);
                    }
                }
                i = j;
                continue;
            }
            i++;
        }
        return n;
    }

    static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    static boolean isIdentStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c == '$' || c > 127;
    }

    static boolean isIdentPart(char c) {
        return isIdentStart(c) || isDigit(c);
    }

    static boolean isWordChar(char c) {
        return isIdentPart(c);
    }
}
