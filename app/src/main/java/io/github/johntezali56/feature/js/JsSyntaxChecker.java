package io.github.johntezali56.feature.js;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import io.github.johntezali56.feature.js.JsTokenizer.Token;

/**
 * Finds syntax mistakes in a JavaScript file without running it: unclosed or curly quotes,
 * open comments, templates and regular expressions, unbalanced brackets, then whatever the
 * parser cannot read. It catches common mistakes, not everything an engine would reject.
 */
public final class JsSyntaxChecker {
    private JsSyntaxChecker() {}

    private static final int MAX_ISSUES = 20;
    private static final int MAX_SHOWN = 120;

    public static final class Issue {
        public final int line;
        public final int column;
        public final String message;
        /** The part of the line around the problem. */
        public final String code;
        /** Position of the problem inside {@link #code}. */
        public final int caret;

        private Issue(String src, int offset, String message) {
            this.message = message;
            int at = Math.max(0, Math.min(offset, src.length()));
            int l = 1;
            int start = 0;
            for (int i = 0; i < at; i++) {
                char c = src.charAt(i);
                if (c == '\n' || (c == '\r' && (i + 1 >= src.length() || src.charAt(i + 1) != '\n'))) {
                    l++;
                    start = i + 1;
                }
            }
            int end = start;
            while (end < src.length() && src.charAt(end) != '\n' && src.charAt(end) != '\r') end++;
            line = l;
            column = at - start + 1;
            int from = Math.max(start, at - MAX_SHOWN / 2);
            code = src.substring(from, Math.max(from, Math.min(end, from + MAX_SHOWN))).replace('\t', ' ');
            caret = at - from;
        }
    }

    /** An empty list means nothing was found. */
    public static List<Issue> check(String source) {
        String src = source.startsWith("\uFEFF") ? source.substring(1) : source;
        List<Issue> out = new ArrayList<>();
        List<Token> tokens = JsTokenizer.tokenize(src);
        for (Token t : tokens) {
            String problem = broken(t);
            if (problem != null) out.add(new Issue(src, t.start, problem));
            if (t.type == JsTokenizer.IDENT) {
                for (int i = 0; i < t.text.length(); i++) {
                    if ("\u2018\u2019\u201C\u201D".indexOf(t.text.charAt(i)) >= 0) {
                        out.add(new Issue(src, t.start + i,
                                "Curly quote " + t.text.charAt(i) + " used; replace it with ' or \""));
                        break;
                    }
                }
            }
            if (out.size() >= MAX_ISSUES) break;
        }
        // A broken quote or comment swallows what follows, so later checks would only mislead.
        if (!out.isEmpty()) return out;

        ArrayDeque<Token> open = new ArrayDeque<>();
        for (Token t : tokens) {
            if (t.type != JsTokenizer.PUNCT) continue;
            int closer = ")]}".indexOf(t.text);
            if (t.text.equals("(") || t.text.equals("[") || t.text.equals("{")) {
                open.push(t);
            } else if (t.text.length() == 1 && closer >= 0) {
                if (open.isEmpty()) {
                    out.add(new Issue(src, t.start, "Extra " + t.text + " with nothing to close"));
                    return out;
                }
                Token o = open.pop();
                if ("([{".indexOf(o.text) != closer) {
                    out.add(new Issue(src, t.start, "Found " + t.text + " but the " + o.text
                            + " on line " + new Issue(src, o.start, "").line + " is still open"));
                    return out;
                }
            }
        }
        if (!open.isEmpty()) {
            Token o = open.peek();
            out.add(new Issue(src, o.start, "This " + o.text + " is never closed"));
            return out;
        }

        try {
            JsParser.parse(src);
        } catch (JsParser.ParseException e) {
            out.add(new Issue(src, e.offset < 0 ? src.length() : e.offset, e.getMessage()));
        } catch (RuntimeException e) {
            out.add(new Issue(src, 0, "The checker could not read this file"));
        }
        return out;
    }

    /** What is wrong with a token that runs off its line or off the file; null when it is fine. */
    private static String broken(Token t) {
        String s = t.text;
        switch (t.type) {
            case JsTokenizer.STRING:
                return closedAt(s, s.charAt(0)) == s.length() - 1 ? null
                        : "String opened with " + s.charAt(0) + " is not closed on this line";
            case JsTokenizer.TEMPLATE:
                return s.length() > 1 && s.charAt(s.length() - 1) == '`' && !escapedAt(s, s.length() - 1)
                        ? null : "Template string (`) is never closed";
            case JsTokenizer.COMMENT:
                return s.startsWith("/*") && (s.length() < 4 || !s.endsWith("*/"))
                        ? "Comment /* is never closed" : null;
            case JsTokenizer.REGEX: {
                boolean inClass = false;
                for (int i = 1; i < s.length(); i++) {
                    char c = s.charAt(i);
                    if (c == '\\') i++;
                    else if (c == '[') inClass = true;
                    else if (c == ']') inClass = false;
                    else if (c == '/' && !inClass) return null;
                }
                return "Regular expression (or a stray /) is not closed on this line";
            }
            default:
                return null;
        }
    }

    private static int closedAt(String s, char quote) {
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) == '\\') i++;
            else if (s.charAt(i) == quote) return i;
        }
        return -1;
    }

    private static boolean escapedAt(String s, int index) {
        int slashes = 0;
        while (index - 1 - slashes >= 0 && s.charAt(index - 1 - slashes) == '\\') slashes++;
        return slashes % 2 == 1;
    }
}
