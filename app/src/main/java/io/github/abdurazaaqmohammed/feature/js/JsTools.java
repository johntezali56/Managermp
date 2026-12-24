package io.github.abdurazaaqmohammed.feature.js;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.feature.js.JsTokenizer.Token;

/**
 * JavaScript obfuscator, deobfuscator, beautifier and minifier. There is no full parser, so every
 * rewrite is deliberately conservative: when a rewrite cannot be proven safe it is skipped and the
 * code stays as it was.
 */
public final class JsTools {
    private JsTools() {}

    public static final class Options {
        /** Rename local variables, functions' parameters and inner functions. */
        public boolean renameLocals = true;
        /** Move string literals into an encoded, rotated array. */
        public boolean encodeStrings = true;
        /** Write integer literals in hex. */
        public boolean hexNumbers = true;
        /** Strip comments and extra whitespace. */
        public boolean minify = true;
        /** Make output repeatable (tests); null = random names. */
        public Long seed = null;
        /** Turn obj.prop into obj['prop'] (then string-encoded) for extra noise. */
        public boolean bracketProps = true;
        /** Embed the original source, compressed and encrypted, so DarkMP can restore it exactly. */
        public boolean reversible = true;
        /** Password for the embedded original; null/empty uses the built-in key. */
        public String password = null;
    }

    /** Thrown when no obfuscation level produced output that passed the safety checks. */
    public static final class VerifyException extends RuntimeException {
        public VerifyException(String m) { super(m); }
    }

    // ---------------------------------------------------------------- obfuscate

    /**
     * Obfuscates with every enabled method, then proves the result is safe: brackets balance and,
     * when reversible, restoring the output gives the original back byte for byte. If a check
     * fails the next, gentler level is tried; if every level fails a VerifyException is thrown
     * so the caller never writes broken code.
     */
    public static String obfuscate(String src, Options opt) {
        if (opt == null) opt = new Options();
        if (syntaxError(src) != null) throw new VerifyException("Input has a syntax problem: " + syntaxError(src));
        for (int level = 0; level < 4; level++) {
            Options o = copyOf(opt);
            if (level >= 1) o.bracketProps = false;
            if (level >= 2) o.hexNumbers = false;
            if (level >= 3) { o.encodeStrings = false; }
            try {
                String out = obfuscateCore(src, o);
                if (syntaxError(out) != null) continue;
                String payloadFree = out;
                if (o.reversible) {
                    String withPayload = out + "\n" + embed(src, o.password);
                    String back = restore(withPayload, o.password);
                    if (!src.equals(back)) continue;
                    return withPayload;
                }
                return payloadFree;
            } catch (RuntimeException e) {
                // try the next level
            }
        }
        throw new VerifyException("Could not obfuscate this file safely");
    }

    private static Options copyOf(Options a) {
        Options o = new Options();
        o.renameLocals = a.renameLocals; o.encodeStrings = a.encodeStrings; o.hexNumbers = a.hexNumbers;
        o.minify = a.minify; o.seed = a.seed; o.bracketProps = a.bracketProps;
        o.reversible = a.reversible; o.password = a.password;
        return o;
    }

    // ---------------------------------------------------------------- safety checks and restore

    /** Null when brackets balance and nothing is left open; otherwise a short message. */
    public static String syntaxError(String src) {
        java.util.ArrayDeque<Character> stack = new java.util.ArrayDeque<>();
        try {
            for (Token t : JsTokenizer.tokenize(src)) {
                if (t.type != JsTokenizer.PUNCT) continue;
                String x = t.text;
                if (x.equals("(") || x.equals("[") || x.equals("{")) stack.push(x.charAt(0));
                else if (x.equals(")") || x.equals("]") || x.equals("}")) {
                    if (stack.isEmpty()) return "unexpected " + x;
                    char o = stack.pop();
                    if ((o == '(' && !x.equals(")")) || (o == '[' && !x.equals("]")) || (o == '{' && !x.equals("}")))
                        return "mismatched " + x;
                }
            }
        } catch (RuntimeException e) {
            return String.valueOf(e.getMessage());
        }
        return stack.isEmpty() ? null : "unclosed " + stack.peek();
    }

    private static final String MARK = "/*DMP1:";

    private static javax.crypto.SecretKey key(String password, byte[] salt) throws Exception {
        String pw = (password == null || password.isEmpty()) ? "darkmp" : password;
        javax.crypto.SecretKeyFactory f = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] k = f.generateSecret(new javax.crypto.spec.PBEKeySpec(pw.toCharArray(), salt, 10000, 256)).getEncoded();
        return new javax.crypto.spec.SecretKeySpec(k, "AES");
    }

    static String embed(String original, String password) {
        try {
            java.io.ByteArrayOutputStream z = new java.io.ByteArrayOutputStream();
            try (java.util.zip.DeflaterOutputStream d = new java.util.zip.DeflaterOutputStream(z)) {
                d.write(original.getBytes(StandardCharsets.UTF_8));
            }
            SecureRandom r = new SecureRandom();
            byte[] salt = new byte[16], iv = new byte[12];
            r.nextBytes(salt); r.nextBytes(iv);
            javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            c.init(javax.crypto.Cipher.ENCRYPT_MODE, key(password, salt), new javax.crypto.spec.GCMParameterSpec(128, iv));
            byte[] ct = c.doFinal(z.toByteArray());
            byte[] all = new byte[16 + 12 + ct.length];
            System.arraycopy(salt, 0, all, 0, 16);
            System.arraycopy(iv, 0, all, 16, 12);
            System.arraycopy(ct, 0, all, 28, ct.length);
            return MARK + Base64.getEncoder().encodeToString(all) + "*/";
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** True when the text carries a DarkMP restore block. */
    public static boolean hasRestoreBlock(String src) {
        return src != null && src.lastIndexOf(MARK) >= 0;
    }

    /** Original source from a reversible file, or null (no block, wrong password, damaged). */
    public static String restore(String src, String password) {
        if (src == null) return null;
        int a = src.lastIndexOf(MARK);
        if (a < 0) return null;
        int b = src.indexOf("*/", a);
        if (b < 0) return null;
        try {
            byte[] all = Base64.getDecoder().decode(src.substring(a + MARK.length(), b).trim());
            byte[] salt = Arrays.copyOfRange(all, 0, 16), iv = Arrays.copyOfRange(all, 16, 28);
            javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            c.init(javax.crypto.Cipher.DECRYPT_MODE, key(password, salt), new javax.crypto.spec.GCMParameterSpec(128, iv));
            byte[] z = c.doFinal(all, 28, all.length - 28);
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            try (java.util.zip.InflaterInputStream in = new java.util.zip.InflaterInputStream(new java.io.ByteArrayInputStream(z))) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            }
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static String obfuscateCore(String src, Options opt) {
        List<Token> toks = significant(JsTokenizer.tokenize(src));
        SecureRandom rnd = new SecureRandom();
        if (opt.seed != null) rnd = seeded(opt.seed);

        if (opt.renameLocals) rename(toks, rnd);
        if (opt.bracketProps && opt.encodeStrings) bracketProps(toks);
        String directive = null;
        if (opt.encodeStrings) directive = encodeStrings(toks, rnd, opt.hexNumbers);
        if (opt.hexNumbers) hexNumbers(toks);

        String body = opt.minify ? emitMinified(toks) : emitKeepingSpacing(toks);
        if (directive != null) {
            // 'use strict' stays first; the string-array preamble follows it.
            return body;
        }
        return body;
    }

    private static SecureRandom seeded(long seed) {
        try {
            SecureRandom r = SecureRandom.getInstance("SHA1PRNG");
            r.setSeed(seed);
            return r;
        } catch (Exception e) {
            return new SecureRandom();
        }
    }

    private static List<Token> significant(List<Token> all) {
        List<Token> out = new ArrayList<>(all.size());
        for (Token t : all) {
            if (t.type == JsTokenizer.COMMENT) {
                // Keep the line break a comment hides, drop the comment itself.
                continue;
            }
            out.add(t);
        }
        // Re-derive nlBefore across removed comments.
        boolean carry = false;
        int ai = 0;
        for (Token t : all) {
            if (t.type == JsTokenizer.COMMENT) {
                if (t.text.startsWith("//") || t.text.indexOf('\n') >= 0 || t.nlBefore) carry = true;
                continue;
            }
            if (carry) t.nlBefore = true;
            carry = false;
            ai++;
        }
        return out;
    }

    // ----- renaming -----------------------------------------------------------

    private static final Set<String> GLOBAL_NAMES = new HashSet<>(Arrays.asList(
            "window", "document", "console", "module", "exports", "require", "global", "globalThis", "self",
            "process", "Object", "Array", "String", "Number", "Boolean", "Math", "JSON", "Date", "RegExp",
            "Error", "Promise", "Map", "Set", "Symbol", "parseInt", "parseFloat", "isNaN", "isFinite",
            "setTimeout", "setInterval", "clearTimeout", "clearInterval", "fetch", "navigator", "location",
            "localStorage", "sessionStorage", "alert", "Buffer", "__dirname", "__filename", "define",
            "constructor", "prototype", "name", "length", "toString", "valueOf"));

    private static void rename(List<Token> toks, SecureRandom rnd) {
        // Features that make name-based renaming unsafe.
        for (int i = 0; i < toks.size(); i++) {
            Token t = toks.get(i);
            if (t.type == JsTokenizer.IDENT && (t.text.equals("eval") || t.text.equals("with"))) return;
            if (t.type == JsTokenizer.IDENT && t.text.equals("Function") && i + 1 < toks.size()
                    && (toks.get(i + 1).is("(") || toks.get(i - Math.min(i, 1)).is("new"))) return;
        }
        int n = toks.size();
        int[] depth = new int[n];
        int d = 0;
        for (int i = 0; i < n; i++) {
            Token t = toks.get(i);
            if (t.type == JsTokenizer.PUNCT && t.text.equals("}")) d = Math.max(0, d - 1);
            depth[i] = d;
            if (t.type == JsTokenizer.PUNCT && t.text.equals("{")) d++;
        }
        Set<String> candidates = new HashSet<>();
        Set<String> excluded = new HashSet<>();
        // Parameter lists belong to the function body, which sits one level deeper.
        boolean[] inParams = new boolean[n];

        for (int i = 0; i < n; i++) {
            Token t = toks.get(i);
            if (t.type == JsTokenizer.TEMPLATE && t.templateIdents != null) excluded.addAll(t.templateIdents);
            if (t.type != JsTokenizer.IDENT) continue;
            String w = t.text;
            Token prev = i > 0 ? toks.get(i - 1) : null;
            Token next = i + 1 < n ? toks.get(i + 1) : null;

            if (prev != null && (prev.is(".") || prev.is("?."))) {
                excluded.add(w);
                continue;
            }
            // object keys and shorthand properties
            if (next != null && next.is(":") && prev != null && (prev.is("{") || prev.is(","))) excluded.add(w);
            if (prev != null && (prev.is("{") || prev.is(",")) && next != null && (next.is(",") || next.is("}"))) {
                excluded.add(w);
            }
            // method shorthand / class members: name(...) {
            if (next != null && next.is("(") && prev != null
                    && (prev.is("{") || prev.is("}") || prev.is(";") || prev.is("*")
                    || (prev.type == JsTokenizer.IDENT && JsTokenizer.KEYWORDS.contains(prev.text)
                    && !prev.is("function") && !prev.is("new") && !prev.is("return") && !prev.is("typeof")
                    && !prev.is("in") && !prev.is("of") && !prev.is("case") && !prev.is("else")
                    && !prev.is("delete") && !prev.is("void") && !prev.is("throw") && !prev.is("await")
                    && !prev.is("yield") && !prev.is("do")))) {
                int close = matching(toks, i + 1);
                if (close > 0 && close + 1 < n && toks.get(close + 1).is("{")
                        && !(i >= 1 && toks.get(i - 1).is("function"))) excluded.add(w);
            }

            if (w.equals("var") || w.equals("let") || w.equals("const")) {
                collectDeclarators(toks, i + 1, candidates, excluded);
            } else if (w.equals("function")) {
                int k = i + 1;
                if (k < n && toks.get(k).is("*")) k++;
                if (k < n && toks.get(k).type == JsTokenizer.IDENT && !toks.get(k).is("(")) {
                    if (depth[k] > 0) candidates.add(toks.get(k).text);
                    k++;
                }
                if (k < n && toks.get(k).is("(")) collectParams(toks, k, candidates, excluded, inParams);
            } else if (w.equals("catch") && i + 3 < n && toks.get(i + 1).is("(")
                    && toks.get(i + 2).type == JsTokenizer.IDENT && toks.get(i + 3).is(")")) {
                candidates.add(toks.get(i + 2).text);
                inParams[i + 2] = true;
            }
        }
        // arrow functions: x => ..., (a, b) => ...
        for (int i = 0; i < n; i++) {
            if (!toks.get(i).is("=>") || i == 0) continue;
            Token p = toks.get(i - 1);
            if (p.type == JsTokenizer.IDENT) {
                candidates.add(p.text);
                inParams[i - 1] = true;
            } else if (p.is(")")) {
                int open = openingBefore(toks, i - 1);
                if (open >= 0) collectParams(toks, open, candidates, excluded, inParams);
            }
        }

        // A name that shows up at top level (outside any function body) is a global: leave it alone.
        for (int i = 0; i < n; i++) {
            Token t = toks.get(i);
            if (t.type != JsTokenizer.IDENT || !candidates.contains(t.text)) continue;
            if (depth[i] == 0 && !inParams[i]) excluded.add(t.text);
        }

        Set<String> used = new HashSet<>();
        for (Token t : toks) if (t.type == JsTokenizer.IDENT) used.add(t.text);
        Map<String, String> map = new LinkedHashMap<>();
        for (String c : candidates) {
            if (excluded.contains(c) || GLOBAL_NAMES.contains(c) || JsTokenizer.KEYWORDS.contains(c)
                    || c.startsWith("#") || c.indexOf('\\') >= 0) continue;
            String fresh;
            do {
                fresh = "_0x" + Integer.toHexString(0x100000 + rnd.nextInt(0xEFFFFF));
            } while (used.contains(fresh) || map.containsValue(fresh));
            map.put(c, fresh);
        }
        for (int i = 0; i < n; i++) {
            Token t = toks.get(i);
            if (t.type != JsTokenizer.IDENT) continue;
            String to = map.get(t.text);
            if (to == null) continue;
            Token prev = i > 0 ? toks.get(i - 1) : null;
            if (prev != null && (prev.is(".") || prev.is("?."))) continue;
            toks.set(i, copyFlags(t, new Token(JsTokenizer.IDENT, to)));
        }
    }

    private static Token copyFlags(Token from, Token to) {
        to.wsBefore = from.wsBefore;
        to.nlBefore = from.nlBefore;
        return to;
    }

    /** Index of the ')' / ']' / '}' matching the opener at {@code open}, or -1. */
    private static int matching(List<Token> toks, int open) {
        String o = toks.get(open).text;
        String c = o.equals("(") ? ")" : o.equals("[") ? "]" : "}";
        int depth = 0;
        for (int i = open; i < toks.size(); i++) {
            Token t = toks.get(i);
            if (t.type != JsTokenizer.PUNCT) continue;
            if (t.text.equals(o)) depth++;
            else if (t.text.equals(c) && --depth == 0) return i;
        }
        return -1;
    }

    private static int openingBefore(List<Token> toks, int close) {
        int depth = 0;
        for (int i = close; i >= 0; i--) {
            Token t = toks.get(i);
            if (t.type != JsTokenizer.PUNCT) continue;
            if (t.text.equals(")")) depth++;
            else if (t.text.equals("(") && --depth == 0) return i;
        }
        return -1;
    }

    private static void collectParams(List<Token> toks, int open, Set<String> candidates,
                                      Set<String> excluded, boolean[] inParams) {
        int close = matching(toks, open);
        if (close < 0) return;
        boolean simple = true;
        for (int j = open + 1; j < close; j++) {
            Token t = toks.get(j);
            if (!(t.type == JsTokenizer.IDENT || t.is(","))) simple = false;
        }
        for (int j = open + 1; j < close; j++) {
            Token t = toks.get(j);
            if (t.type != JsTokenizer.IDENT) continue;
            if (simple) {
                candidates.add(t.text);
                inParams[j] = true;
            } else {
                excluded.add(t.text);
            }
        }
    }

    private static void collectDeclarators(List<Token> toks, int from, Set<String> candidates, Set<String> excluded) {
        int n = toks.size();
        int i = from;
        while (i < n) {
            Token t = toks.get(i);
            if (t.is("{") || t.is("[")) {
                int close = matching(toks, i);
                if (close < 0) return;
                for (int j = i; j <= close; j++) {
                    if (toks.get(j).type == JsTokenizer.IDENT) excluded.add(toks.get(j).text);
                }
                i = close + 1;
            } else if (t.type == JsTokenizer.IDENT && !JsTokenizer.KEYWORDS.contains(t.text)) {
                candidates.add(t.text);
                i++;
            } else {
                return;
            }
            // skip an initialiser up to the next top-level comma
            int level = 0;
            boolean sawComma = false;
            while (i < n) {
                Token u = toks.get(i);
                if (u.type == JsTokenizer.PUNCT) {
                    String p = u.text;
                    if (p.equals("(") || p.equals("[") || p.equals("{")) level++;
                    else if (p.equals(")") || p.equals("]") || p.equals("}")) {
                        if (level == 0) return;
                        level--;
                    } else if (level == 0 && p.equals(";")) return;
                    else if (level == 0 && p.equals(",")) {
                        i++;
                        sawComma = true;
                        break;
                    }
                }
                if (level == 0 && u.nlBefore && i > from + 1) {
                    Token before = toks.get(i - 1);
                    if (!before.is(",") && !isOperator(before)) return;
                }
                if (level == 0 && u.type == JsTokenizer.IDENT
                        && (u.text.equals("in") || u.text.equals("of")) && !sawComma) return;
                i++;
            }
            if (!sawComma) return;
        }
    }

    private static boolean isOperator(Token t) {
        if (t.type != JsTokenizer.PUNCT) return false;
        switch (t.text) {
            case "=": case "+": case "-": case "*": case "/": case "%": case "&&": case "||": case "??":
            case "?": case ":": case "==": case "===": case "!=": case "!==": case "<": case ">":
            case "<=": case ">=": case "&": case "|": case "^": case "+=": case "-=": case "(": case "[":
            case "=>": case ".":
                return true;
            default:
                return false;
        }
    }

    // ----- string array ---------------------------------------------------------

    /** Returns the 'use strict' directive text if the file starts with one, else null. */
    /** a.b -> a['b'] (skips numbers, spread, and names that follow new/import metadata). */
    private static void bracketProps(List<Token> toks) {
        for (int i = 1; i + 1 < toks.size(); i++) {
            Token d = toks.get(i);
            if (!d.is(".") || d.type != JsTokenizer.PUNCT) continue;
            Token prev = toks.get(i - 1), name = toks.get(i + 1);
            if (name.type != JsTokenizer.IDENT || !name.text.matches("[A-Za-z_$][A-Za-z0-9_$]*")) continue;
            if (prev.type == JsTokenizer.NUMBER || prev.is("new") || prev.is("import")) continue;
            if (prev.type == JsTokenizer.PUNCT && !(prev.is(")") || prev.is("]") || prev.is("}"))) continue;
            if (name.text.equals("target") || name.text.equals("meta")) continue;
            if (i + 2 < toks.size() && toks.get(i + 2).is("=>")) continue;
            Token open = new Token(JsTokenizer.PUNCT, "[");
            Token str = new Token(JsTokenizer.STRING, "'" + name.text + "'");
            Token close = new Token(JsTokenizer.PUNCT, "]");
            toks.set(i, open); toks.set(i + 1, str); toks.add(i + 2, close);
            i += 2;
        }
    }

    private static String encodeStrings(List<Token> toks, SecureRandom rnd, boolean hex) {
        int n = toks.size();
        List<Integer> sites = new ArrayList<>();
        List<String> values = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        List<Integer> siteIndex = new ArrayList<>();

        int firstReal = 0;
        // leading directives such as 'use strict'
        while (firstReal < n && toks.get(firstReal).type == JsTokenizer.STRING
                && (firstReal + 1 >= n || toks.get(firstReal + 1).is(";") || toks.get(firstReal + 1).nlBefore)) {
            firstReal += toks.get(firstReal + 1 < n ? firstReal + 1 : firstReal).is(";") ? 2 : 1;
        }
        for (int i = firstReal; i < n; i++) {
            Token t = toks.get(i);
            if (t.type != JsTokenizer.STRING) continue;
            Token prev = i > 0 ? toks.get(i - 1) : null;
            Token next = i + 1 < n ? toks.get(i + 1) : null;
            if (next != null && next.is(":") && prev != null && (prev.is("{") || prev.is(","))) continue;
            if (prev != null && (prev.is("import") || prev.is("from") || prev.is("export")
                    || prev.is("get") || prev.is("set") || prev.is("static") || prev.is("async"))) continue;
            if (next != null && next.is("(") && prev != null && (prev.is("{") || prev.is(",") || prev.is("}"))) continue;
            if (next != null && next.is(":") && prev != null && (prev.is("case") || prev.is("default"))) { /* fine */ }
            String v = unescape(t.text);
            if (v == null) continue;
            Integer idx = index.get(v);
            if (idx == null) {
                idx = values.size();
                values.add(v);
                index.put(v, idx);
            }
            sites.add(i);
            siteIndex.add(idx);
        }
        if (values.isEmpty()) return null;

        String arr = "_0x" + Integer.toHexString(0x100000 + rnd.nextInt(0xEFFFFF));
        String dec = "_0x" + Integer.toHexString(0x100000 + rnd.nextInt(0xEFFFFF));
        int rot = 1 + rnd.nextInt(Math.max(1, values.size() + 7)) + 3;
        int len = values.size();
        // Runtime performs (rot-1) shift/push steps = rotate left by (rot-1) mod len, so store rotated right.
        int shift = (rot - 1) % len;
        List<String> enc = new ArrayList<>(len);
        for (int i = 0; i < len; i++) {
            String v = values.get((i - shift % len + len + len) % len);
            enc.add(Base64.getEncoder().encodeToString(v.getBytes(StandardCharsets.UTF_8)));
        }
        int offset = rnd.nextInt(0x300);
        // map original indices to stored positions: original value k is at stored position (k + shift) % len
        // after the runtime rotation restores order, so the decoder indexes the restored array directly.
        StringBuilder pre = new StringBuilder();
        pre.append("var ").append(arr).append("=[");
        for (int i = 0; i < len; i++) {
            if (i > 0) pre.append(',');
            pre.append('\'').append(enc.get(i)).append('\'');
        }
        pre.append("];(function(a,n){while(--n){a.push(a.shift());}})(").append(arr).append(',')
                .append(hex ? "0x" + Integer.toHexString(rot) : String.valueOf(rot)).append(");");
        pre.append("var ").append(dec).append("=function(i){var c=").append(dec).append(".c||(")
                .append(dec).append(".c={});i=i-0x").append(Integer.toHexString(offset)).append(";")
                .append("if(c[i]!==undefined)return c[i];var s=").append(arr).append("[i],b='ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/',o='',x=0,y,z,k=0;")
                .append("for(;z=s.charAt(k++);~z&&(y=x%4?y*64+z:z,x++%4)?o+=String.fromCharCode(255&y>>(-2*x&6)):0){z=b.indexOf(z);}")
                .append("var r='';for(k=0;k<o.length;k++){r+='%'+('00'+o.charCodeAt(k).toString(16)).slice(-2);}")
                .append("return c[i]=decodeURIComponent(r);};");

        for (int s = 0; s < sites.size(); s++) {
            int pos = sites.get(s);
            Token old = toks.get(pos);
            int call = siteIndex.get(s) + offset;
            String repl = dec + "(0x" + Integer.toHexString(call) + ")";
            Token tk = new Token(JsTokenizer.IDENT, repl);
            tk.wsBefore = old.wsBefore;
            tk.nlBefore = old.nlBefore;
            toks.set(pos, tk);
        }
        Token pt = new Token(JsTokenizer.IDENT, pre.toString());
        pt.nlBefore = true;
        toks.add(firstReal, pt);
        return firstReal > 0 ? "directive" : null;
    }

    /** Value of a quoted string literal, or null when it uses escapes we do not want to touch. */
    static String unescape(String lit) {
        if (lit.length() < 2) return null;
        char q = lit.charAt(0);
        if (lit.charAt(lit.length() - 1) != q) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < lit.length() - 1; i++) {
            char c = lit.charAt(i);
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (++i >= lit.length() - 1) return null;
            char e = lit.charAt(i);
            switch (e) {
                case 'n': sb.append('\n'); break;
                case 't': sb.append('\t'); break;
                case 'r': sb.append('\r'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'v': sb.append('\u000B'); break;
                case '0':
                    if (i + 1 < lit.length() - 1 && JsTokenizer.isDigit(lit.charAt(i + 1))) return null;
                    sb.append('\0');
                    break;
                case 'x': {
                    if (i + 2 >= lit.length()) return null;
                    try {
                        sb.append((char) Integer.parseInt(lit.substring(i + 1, i + 3), 16));
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                    i += 2;
                    break;
                }
                case 'u': {
                    try {
                        if (lit.charAt(i + 1) == '{') {
                            int end = lit.indexOf('}', i);
                            sb.appendCodePoint(Integer.parseInt(lit.substring(i + 2, end), 16));
                            i = end;
                        } else {
                            sb.append((char) Integer.parseInt(lit.substring(i + 1, i + 5), 16));
                            i += 4;
                        }
                    } catch (RuntimeException ex) {
                        return null;
                    }
                    break;
                }
                case '\n': break;
                case '\r':
                    if (i + 1 < lit.length() - 1 && lit.charAt(i + 1) == '\n') i++;
                    break;
                default:
                    if (e >= '1' && e <= '9') return null;
                    sb.append(e);
            }
        }
        return sb.toString();
    }

    private static void hexNumbers(List<Token> toks) {
        for (int i = 0; i < toks.size(); i++) {
            Token t = toks.get(i);
            if (t.type != JsTokenizer.NUMBER) continue;
            String s = t.text;
            if (s.length() > 15 || !s.matches("[1-9][0-9]*|0")) continue;
            Token prev = i > 0 ? toks.get(i - 1) : null;
            if (prev != null && prev.is(".")) continue;
            Token rep = new Token(JsTokenizer.NUMBER, "0x" + Long.toHexString(Long.parseLong(s)));
            toks.set(i, copyFlags(t, rep));
        }
    }

    // ----- emit -------------------------------------------------------------------

    private static boolean needsSpace(Token a, Token b) {
        String x = a.text;
        String y = b.text;
        if (x.isEmpty() || y.isEmpty()) return false;
        char l = x.charAt(x.length() - 1);
        char f = y.charAt(0);
        if (JsTokenizer.isWordChar(l) && JsTokenizer.isWordChar(f)) return true;
        if ((l == '+' && f == '+') || (l == '-' && f == '-')) return true;
        if (a.type == JsTokenizer.NUMBER && f == '.') return true;
        if (l == '/' && (f == '/' || f == '*')) return true;
        if (a.type == JsTokenizer.REGEX && JsTokenizer.isWordChar(f)) return true;
        if (l == '<' && f == '!') return true;
        return false;
    }

    private static String emitMinified(List<Token> toks) {
        StringBuilder sb = new StringBuilder();
        Token prev = null;
        for (Token t : toks) {
            if (prev != null) {
                boolean breakHere = t.nlBefore && !(prev.is(";") || prev.is("{") || prev.is(",")
                        || prev.is("(") || prev.is("["));
                if (breakHere) sb.append('\n');
                else if (needsSpace(prev, t)) sb.append(' ');
            }
            sb.append(t.text);
            prev = t;
        }
        return sb.toString();
    }

    private static String emitKeepingSpacing(List<Token> toks) {
        StringBuilder sb = new StringBuilder();
        Token prev = null;
        for (Token t : toks) {
            if (prev != null) sb.append(t.nlBefore ? "\n" : (t.wsBefore || needsSpace(prev, t) ? " " : ""));
            sb.append(t.text);
            prev = t;
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- deobfuscate

    /** Exact restore when the file has a DarkMP block and the password fits; else heuristic cleanup. */
    public static String deobfuscate(String src, String password) {
        String exact = restore(src, password);
        return exact != null ? exact : deobfuscate(src);
    }

    public static String deobfuscate(String src) {
        // Files that hide their text in a string table need the structural decoder.
        String problem = null;
        try {
            JsDeobfuscator.Result full = JsDeobfuscator.run(src);
            if (full != null) {
                return "// Decoded by DARKNET: " + full.strings + " strings restored. Names are guesses; "
                        + "original comments and names cannot be recovered.\n"
                        + (full.unresolved > 0
                        ? "// " + full.unresolved + " lookups could not be decoded and were left as they were.\n" : "")
                        + full.code;
            }
        } catch (RuntimeException | StackOverflowError e) {
            if (src.contains("_0x")) {
                String why = e instanceof StackOverflowError ? "the code is nested too deeply"
                        : String.valueOf(e.getMessage()).replaceAll("\\s+", " ");
                problem = "// Full decoding was not possible (" + why + "). Only basic cleanup was applied.\n";
            }
        }
        if (problem == null) {
            try {
                JsConfuserDecoder.Result heavy = JsConfuserDecoder.run(src);
                if (heavy != null && heavy.texts > 0) {
                    return "// Decoded by DARKNET: " + heavy.numbers + " numbers and " + heavy.texts
                            + " texts restored.\n// The order of the steps is still scrambled and original "
                            + "names cannot be recovered.\n" + heavy.code;
                }
            } catch (RuntimeException | StackOverflowError e) {
                // Falls through to basic cleanup, which says that decoding failed.
            }
            if (looksObfuscated(src)) {
                problem = "// DARKNET could not decode this obfuscation. Only basic cleanup was applied.\n";
            }
        }
        String basic = cleanUp(src);
        return problem == null ? basic : problem + basic;
    }

    /** Many escaped characters or machine-made names: more than tidying is needed to read it. */
    private static boolean looksObfuscated(String src) {
        if (src.contains("_0x")) return true;
        int escapes = 0;
        for (int i = src.indexOf("\\x"); i >= 0 && escapes < 100; i = src.indexOf("\\x", i + 2)) escapes++;
        return escapes >= 100;
    }

    private static String cleanUp(String src) {
        List<Token> all = JsTokenizer.tokenize(src);
        List<Token> toks = new ArrayList<>();
        for (Token t : all) toks.add(t);
        List<Token> sig = new ArrayList<>();
        for (Token t : toks) if (t.type != JsTokenizer.COMMENT) sig.add(t);

        resolveStringArrays(sig);
        decodeEscapesAndNumbers(sig);
        simplifyBooleans(sig);
        bracketsToDots(sig);
        foldConcats(sig);
        // comments are re-attached before beautifying so notes in the file are not lost
        List<Token> merged = mergeComments(all, sig);
        return beautifyTokens(merged);
    }

    public static String beautify(String src) {
        return beautifyTokens(JsTokenizer.tokenize(src));
    }

    public static String minify(String src) {
        return emitMinified(significant(JsTokenizer.tokenize(src)));
    }

    /** Puts comments back between tokens that survived rewriting (matching by identity). */
    private static List<Token> mergeComments(List<Token> original, List<Token> rewritten) {
        // Rewritten tokens may be replaced objects, so comments are re-inserted by position among
        // significant tokens: the k-th significant token of the original lines up with ... only when
        // counts match. When rewriting changed the count we drop comments rather than misplace them.
        int sigCount = 0;
        for (Token t : original) if (t.type != JsTokenizer.COMMENT) sigCount++;
        if (sigCount != rewritten.size()) return rewritten;
        List<Token> out = new ArrayList<>();
        int k = 0;
        for (Token t : original) {
            if (t.type == JsTokenizer.COMMENT) out.add(t);
            else out.add(rewritten.get(k++));
        }
        return out;
    }

    private static void decodeEscapesAndNumbers(List<Token> toks) {
        for (int i = 0; i < toks.size(); i++) {
            Token t = toks.get(i);
            if (t.type == JsTokenizer.STRING && t.text.indexOf('\\') >= 0) {
                String v = unescape(t.text);
                if (v != null && printable(v)) {
                    toks.set(i, copyFlags(t, new Token(JsTokenizer.STRING, quote(v, t.text.charAt(0)))));
                }
            } else if (t.type == JsTokenizer.NUMBER) {
                String s = t.text.toLowerCase(Locale.ROOT);
                try {
                    if (s.matches("0x[0-9a-f]{1,13}")) {
                        toks.set(i, copyFlags(t, new Token(JsTokenizer.NUMBER, Long.toString(Long.parseLong(s.substring(2), 16)))));
                    } else if (s.matches("0b[01]{1,50}")) {
                        toks.set(i, copyFlags(t, new Token(JsTokenizer.NUMBER, Long.toString(Long.parseLong(s.substring(2), 2)))));
                    }
                } catch (NumberFormatException ignored) {
                    // keep as written
                }
            }
        }
    }

    private static boolean printable(String v) {
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c < 0x20 && c != '\n' && c != '\t' && c != '\r') return false;
            if (c == 0x7f || (c >= 0xD800 && c <= 0xDFFF && !Character.isSurrogate(c))) return false;
        }
        return true;
    }

    static String quote(String v, char q) {
        StringBuilder sb = new StringBuilder();
        sb.append(q);
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\u2028': sb.append("\\u2028"); break;
                case '\u2029': sb.append("\\u2029"); break;
                default:
                    if (c == q) sb.append('\\').append(c);
                    else sb.append(c);
            }
        }
        sb.append(q);
        return sb.toString();
    }

    private static void simplifyBooleans(List<Token> toks) {
        for (int i = 0; i + 1 < toks.size(); i++) {
            Token a = toks.get(i);
            Token b = toks.get(i + 1);
            Token prev = i > 0 ? toks.get(i - 1) : null;
            if (prev != null && prev.is(".")) continue;
            if (a.is("!") && b.type == JsTokenizer.NUMBER && (b.text.equals("0") || b.text.equals("1"))) {
                Token nx = i + 2 < toks.size() ? toks.get(i + 2) : null;
                if (nx != null && (nx.is(".") || nx.is("(") || nx.is("["))) continue;
                toks.set(i, copyFlags(a, new Token(JsTokenizer.IDENT, b.text.equals("0") ? "true" : "false")));
                toks.remove(i + 1);
            } else if (a.is("void") && b.type == JsTokenizer.NUMBER && b.text.equals("0")) {
                Token nx = i + 2 < toks.size() ? toks.get(i + 2) : null;
                if (nx != null && (nx.is(".") || nx.is("(") || nx.is("["))) continue;
                toks.set(i, copyFlags(a, new Token(JsTokenizer.IDENT, "undefined")));
                toks.remove(i + 1);
            }
        }
        for (int i = 0; i + 3 < toks.size(); i++) {
            if (toks.get(i).is("!") && toks.get(i + 1).is("!") && toks.get(i + 2).is("[") && toks.get(i + 3).is("]")) {
                Token prev = i > 0 ? toks.get(i - 1) : null;
                if (prev != null && prev.is(".")) continue;
                Token nx = i + 4 < toks.size() ? toks.get(i + 4) : null;
                if (nx != null && (nx.is(".") || nx.is("(") || nx.is("["))) continue;
                toks.set(i, copyFlags(toks.get(i), new Token(JsTokenizer.IDENT, "true")));
                for (int k = 0; k < 3; k++) toks.remove(i + 1);
            }
        }
    }

    private static void bracketsToDots(List<Token> toks) {
        for (int i = 1; i + 2 < toks.size(); i++) {
            Token a = toks.get(i);
            if (!a.is("[")) continue;
            Token s = toks.get(i + 1);
            Token c = toks.get(i + 2);
            Token prev = toks.get(i - 1);
            if (s.type != JsTokenizer.STRING || !c.is("]")) continue;
            boolean member = prev.type == JsTokenizer.IDENT && !JsTokenizer.KEYWORDS.contains(prev.text)
                    || prev.is(")") || prev.is("]");
            if (!member) continue;
            String v = unescape(s.text);
            if (v == null || !v.matches("[A-Za-z_$][A-Za-z0-9_$]*")
                    || JsTokenizer.KEYWORDS.contains(v)) continue;
            Token dot = new Token(JsTokenizer.PUNCT, ".");
            dot.wsBefore = false;
            dot.nlBefore = false;
            Token name = new Token(JsTokenizer.IDENT, v);
            toks.set(i, dot);
            toks.set(i + 1, name);
            toks.remove(i + 2);
        }
    }

    private static void foldConcats(List<Token> toks) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i + 2 < toks.size(); i++) {
                Token a = toks.get(i);
                Token op = toks.get(i + 1);
                Token b = toks.get(i + 2);
                if (a.type != JsTokenizer.STRING || b.type != JsTokenizer.STRING || !op.is("+")) continue;
                Token prev = i > 0 ? toks.get(i - 1) : null;
                Token next = i + 3 < toks.size() ? toks.get(i + 3) : null;
                if (prev != null && (prev.is("-") || prev.is("*") || prev.is("/") || prev.is("%")
                        || prev.is("**") || prev.is(".") || prev.is("?.") || prev.is("typeof")
                        || prev.is("!") || prev.is("~"))) continue;
                if (next != null && (next.is("*") || next.is("/") || next.is("%") || next.is("**")
                        || next.is(".") || next.is("?.") || next.is("[") || next.is("("))) continue;
                String va = unescape(a.text);
                String vb = unescape(b.text);
                if (va == null || vb == null) continue;
                toks.set(i, copyFlags(a, new Token(JsTokenizer.STRING, quote(va + vb, a.text.charAt(0)))));
                toks.remove(i + 2);
                toks.remove(i + 1);
                changed = true;
            }
        }
    }

    // ----- string array resolution ---------------------------------------------------

    private static void resolveStringArrays(List<Token> toks) {
        resolvePlainArrays(toks);
        resolveRotatedBase64Arrays(toks);
    }

    /** var a=['x','y']; ... a[0] / a[0x1] -> 'x' (only when the array is never written to). */
    private static void resolvePlainArrays(List<Token> toks) {
        for (int i = 0; i + 3 < toks.size(); i++) {
            if (!(toks.get(i).is("var") || toks.get(i).is("let") || toks.get(i).is("const"))) continue;
            Token name = toks.get(i + 1);
            if (name.type != JsTokenizer.IDENT || !toks.get(i + 2).is("=") || !toks.get(i + 3).is("[")) continue;
            int close = matching(toks, i + 3);
            if (close < 0) continue;
            List<String> vals = literalStrings(toks, i + 3, close);
            if (vals == null || vals.isEmpty()) continue;
            if (close + 1 < toks.size() && toks.get(close + 1).is(".")) continue; // chained call: handled elsewhere
            String nm = name.text;
            int stmtEnd = close + 1 < toks.size() && toks.get(close + 1).is(";") ? close + 2 : close + 1;
            if (!onlyIndexedReads(toks, nm, i, stmtEnd)) continue;
            int replaced = 0;
            for (int j = stmtEnd; j + 3 < toks.size(); j++) {
                Token t = toks.get(j);
                if (t.type == JsTokenizer.IDENT && t.text.equals(nm) && toks.get(j + 1).is("[")
                        && toks.get(j + 2).type == JsTokenizer.NUMBER && toks.get(j + 3).is("]")) {
                    if (j > 0 && toks.get(j - 1).is(".")) continue;
                    int idx = parseIndex(toks.get(j + 2).text);
                    if (idx < 0 || idx >= vals.size()) continue;
                    toks.set(j, copyFlags(t, new Token(JsTokenizer.STRING, quote(vals.get(idx), '\''))));
                    toks.remove(j + 1);
                    toks.remove(j + 1);
                    toks.remove(j + 1);
                    replaced++;
                }
            }
            if (replaced > 0 && !appearsLater(toks, nm, stmtEnd)) {
                for (int k = i; k < stmtEnd; k++) toks.remove(i);
                i--;
            }
        }
    }

    private static boolean onlyIndexedReads(List<Token> toks, String nm, int declStart, int from) {
        for (int j = from; j < toks.size(); j++) {
            Token t = toks.get(j);
            if (t.type != JsTokenizer.IDENT || !t.text.equals(nm)) continue;
            Token prev = toks.get(j - 1);
            if (prev.is(".")) continue;
            if (j + 3 >= toks.size() || !toks.get(j + 1).is("[") || toks.get(j + 2).type != JsTokenizer.NUMBER
                    || !toks.get(j + 3).is("]")) return false;
            if (j + 4 < toks.size() && (toks.get(j + 4).is("=") || toks.get(j + 4).is("++") || toks.get(j + 4).is("--"))) return false;
        }
        return true;
    }

    private static boolean appearsLater(List<Token> toks, String nm, int from) {
        for (int j = from; j < toks.size(); j++) {
            Token t = toks.get(j);
            if (t.type == JsTokenizer.IDENT && t.text.equals(nm) && !(j > 0 && toks.get(j - 1).is("."))) return true;
        }
        return false;
    }

    private static List<String> literalStrings(List<Token> toks, int open, int close) {
        List<String> vals = new ArrayList<>();
        boolean expectValue = true;
        for (int j = open + 1; j < close; j++) {
            Token t = toks.get(j);
            if (expectValue) {
                if (t.type != JsTokenizer.STRING) return null;
                String v = unescape(t.text);
                if (v == null) return null;
                vals.add(v);
                expectValue = false;
            } else {
                if (!t.is(",")) return null;
                expectValue = true;
            }
        }
        return vals;
    }

    private static int parseIndex(String s) {
        try {
            String l = s.toLowerCase(Locale.ROOT);
            return l.startsWith("0x") ? Integer.parseInt(l.substring(2), 16) : Integer.parseInt(l);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * var A=['..base64..',...]; (function(a,n){while(--n){a.push(a.shift())}})(A,N);
     * var D=function(i){ ... i=i-OFFSET ... A[i] ... base64 ... }; then D(0x1f) calls.
     */
    private static void resolveRotatedBase64Arrays(List<Token> toks) {
        for (int i = 0; i + 3 < toks.size(); i++) {
            if (!toks.get(i).is("var")) continue;
            Token nameTok = toks.get(i + 1);
            if (nameTok.type != JsTokenizer.IDENT || !toks.get(i + 2).is("=") || !toks.get(i + 3).is("[")) continue;
            int close = matching(toks, i + 3);
            if (close < 0) continue;
            List<String> vals = literalStrings(toks, i + 3, close);
            if (vals == null || vals.size() < 2) continue;
            String arr = nameTok.text;
            int p = close + 1;
            if (p < toks.size() && toks.get(p).is(";")) p++;
            // rotation call: (function(a,n){...})(ARR,N);
            int rotation = 0;
            int rotEnd = p;
            if (p < toks.size() && toks.get(p).is("(")) {
                int rc = matching(toks, p);
                if (rc > 0 && rc + 1 < toks.size() && toks.get(rc + 1).is("(")) {
                    int ac = matching(toks, rc + 1);
                    if (ac > 0 && ac - rc >= 4 && toks.get(rc + 2).text.equals(arr) && toks.get(rc + 3).is(",")
                            && toks.get(rc + 4).type == JsTokenizer.NUMBER) {
                        String body = joinTokens(toks, p, rc);
                        if (body.contains("push") && body.contains("shift")) {
                            int n = parseIndex(toks.get(rc + 4).text);
                            if (n > 0) rotation = n - 1;
                            rotEnd = ac + 1;
                            if (rotEnd < toks.size() && toks.get(rotEnd).is(";")) rotEnd++;
                        }
                    }
                }
            }
            // decoder function
            int q = rotEnd;
            if (q + 4 >= toks.size() || !toks.get(q).is("var") || toks.get(q + 1).type != JsTokenizer.IDENT
                    || !toks.get(q + 2).is("=") || !toks.get(q + 3).is("function")) continue;
            String dec = toks.get(q + 1).text;
            int paren = q + 4;
            if (!toks.get(paren).is("(")) continue;
            int pc = matching(toks, paren);
            if (pc < 0 || pc + 1 >= toks.size() || !toks.get(pc + 1).is("{")) continue;
            int bc = matching(toks, pc + 1);
            if (bc < 0) continue;
            String body = joinTokens(toks, pc + 1, bc + 1);
            if (!body.contains(arr) || !(body.contains("charCodeAt") || body.contains("fromCharCode") || body.contains("atob"))) continue;
            int declEnd = bc + 1;
            if (declEnd < toks.size() && toks.get(declEnd).is(";")) declEnd++;
            int offset = 0;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("i\\s*=\\s*i\\s*-\\s*0x([0-9a-fA-F]+)|i\\s*=\\s*i\\s*-\\s*(\\d+)").matcher(body);
            if (m.find()) offset = m.group(1) != null ? Integer.parseInt(m.group(1), 16) : Integer.parseInt(m.group(2));

            int len = vals.size();
            String[] restored = new String[len];
            // Runtime rotates LEFT by `rotation`: element at stored position k ends at (k - rotation) mod len.
            for (int k = 0; k < len; k++) restored[((k - rotation) % len + len) % len] = vals.get(k);
            String[] plain = new String[len];
            for (int k = 0; k < len; k++) {
                try {
                    plain[k] = new String(Base64.getDecoder().decode(restored[k]), StandardCharsets.UTF_8);
                } catch (IllegalArgumentException e) {
                    plain[k] = null;
                }
            }
            int replaced = 0;
            for (int j = declEnd; j + 3 < toks.size(); j++) {
                Token t = toks.get(j);
                if (t.type == JsTokenizer.IDENT && t.text.equals(dec) && toks.get(j + 1).is("(")
                        && toks.get(j + 2).type == JsTokenizer.NUMBER && toks.get(j + 3).is(")")) {
                    if (toks.get(j - 1).is(".")) continue;
                    int idx = parseIndex(toks.get(j + 2).text) - offset;
                    if (idx < 0 || idx >= len || plain[idx] == null) continue;
                    toks.set(j, copyFlags(t, new Token(JsTokenizer.STRING, quote(plain[idx], '\''))));
                    toks.remove(j + 1);
                    toks.remove(j + 1);
                    toks.remove(j + 1);
                    replaced++;
                }
            }
            if (replaced > 0 && !appearsLater(toks, dec, declEnd) && !appearsLater(toks, arr, declEnd)) {
                for (int k = i; k < declEnd; k++) toks.remove(i);
                i--;
            }
        }
    }

    private static String joinTokens(List<Token> toks, int from, int to) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < to && i < toks.size(); i++) sb.append(toks.get(i).text).append(' ');
        return sb.toString();
    }

    // ----- beautifier --------------------------------------------------------------

    private static final Set<String> SPACE_AFTER = new HashSet<>(Arrays.asList(
            "return", "typeof", "new", "throw", "case", "var", "let", "const", "in", "of", "instanceof",
            "delete", "void", "await", "yield", "else", "do", "async", "extends", "export", "import", "from",
            "static", "get", "set", "default"));
    private static final Set<String> CONTROL = new HashSet<>(Arrays.asList(
            "if", "for", "while", "switch", "catch", "with"));
    private static final Set<String> BINARY = new HashSet<>(Arrays.asList(
            "=", "==", "===", "!=", "!==", "<", ">", "<=", ">=", "&&", "||", "??", "=>", "+=", "-=", "*=", "/=",
            "%=", "&=", "|=", "^=", "**=", "<<=", ">>=", ">>>=", "&&=", "||=", "??=", "*", "/", "%", "**",
            "|", "&", "^", "<<", ">>", ">>>", "?"));

    private static String beautifyTokens(List<Token> in) {
        StringBuilder sb = new StringBuilder();
        int indent = 0;
        int paren = 0;
        boolean lineStart = true;
        Token prev = null; // previous significant token
        List<Token> toks = in;
        int n = toks.size();
        Deque<Boolean> unusedStack = null;
        for (int i = 0; i < n; i++) {
            Token t = toks.get(i);
            if (t.type == JsTokenizer.COMMENT) {
                if (!lineStart) {
                    if (t.nlBefore) newline(sb, indent);
                    else sb.append(' ');
                } else if (sb.length() > 0 && t.nlBefore && !endsWithNewline(sb)) {
                    newline(sb, indent);
                }
                sb.append(t.text);
                if (t.text.startsWith("//") || t.text.startsWith("#!")) {
                    newline(sb, indent);
                    lineStart = true;
                } else {
                    lineStart = false;
                }
                continue;
            }
            Token next = nextSignificant(toks, i + 1);
            String x = t.text;
            if (t.type == JsTokenizer.PUNCT) {
                if (x.equals("}")) {
                    indent = Math.max(0, indent - 1);
                    if (!lineStart) newline(sb, indent);
                    else fixIndent(sb, indent);
                    sb.append('}');
                    lineStart = false;
                    boolean cont = next != null && (next.is(")") || next.is(",") || next.is(";") || next.is(".")
                            || next.is("]") || next.is("else") || next.is("catch") || next.is("finally")
                            || next.is("while") && false || next.is("(") && false);
                    if (next != null && next.is("else") || next != null && (next.is("catch") || next.is("finally"))) {
                        sb.append(' ');
                    } else if (!cont && next != null && !(next.is("}") && false)) {
                        newline(sb, indent);
                        lineStart = true;
                    }
                    prev = t;
                    continue;
                }
                if (x.equals("{")) {
                    if (!lineStart && prev != null && !prev.is("(") && !prev.is("[") && !prev.is("{")) sb.append(' ');
                    else if (lineStart) fixIndent(sb, indent);
                    sb.append('{');
                    indent++;
                    if (next != null && next.is("}")) {
                        // empty block
                        indent--;
                        sb.append('}');
                        i = indexOf(toks, next, i + 1);
                        Token after = nextSignificant(toks, i + 1);
                        lineStart = false;
                        if (after != null && (after.is(")") || after.is(",") || after.is(";") || after.is(".")
                                || after.is("]") || after.is("else") || after.is("catch") || after.is("finally"))) {
                            if (after.is("else") || after.is("catch") || after.is("finally")) sb.append(' ');
                        } else if (after != null) {
                            newline(sb, indent);
                            lineStart = true;
                        }
                        prev = next;
                        continue;
                    }
                    newline(sb, indent);
                    lineStart = true;
                    prev = t;
                    continue;
                }
                if (x.equals("(")) paren++;
                if (x.equals(")")) paren = Math.max(0, paren - 1);
                if (x.equals(";")) {
                    sb.append(';');
                    if (paren > 0) {
                        sb.append(' ');
                    } else {
                        newline(sb, indent);
                        lineStart = true;
                    }
                    prev = t;
                    continue;
                }
            }
            // preserve line breaks where code may rely on automatic semicolon insertion
            if (!lineStart && t.nlBefore && prev != null && paren == 0 && !prev.is("{") && !prev.is(",")
                    && !prev.is(";") && !isOperator(prev) && !(t.type == JsTokenizer.PUNCT
                    && (t.is(".") || t.is("?.") || t.is(")") || t.is("]") || t.is(",") || t.is(":") || t.is("?")
                    || BINARY.contains(t.text)))) {
                newline(sb, indent);
                lineStart = true;
            }
            if (lineStart) {
                fixIndent(sb, indent + (isContinuation(prev, t) ? 1 : 0));
            } else if (prev != null) {
                if (spaceBetween(prev, t, toks, i)) sb.append(' ');
            }
            sb.append(x);
            lineStart = false;
            prev = t;
        }
        String s = sb.toString().replaceAll("[ \\t]+\\n", "\n");
        s = s.replaceAll("\\n{3,}", "\n\n");
        return s.trim() + "\n";
    }

    private interface Deque<T> {}

    private static boolean isContinuation(Token prev, Token t) {
        return false;
    }

    private static int indexOf(List<Token> toks, Token t, int from) {
        for (int i = from; i < toks.size(); i++) if (toks.get(i) == t) return i;
        return from;
    }

    private static Token nextSignificant(List<Token> toks, int from) {
        for (int i = from; i < toks.size(); i++) {
            if (toks.get(i).type != JsTokenizer.COMMENT) return toks.get(i);
        }
        return null;
    }

    private static boolean endsWithNewline(StringBuilder sb) {
        int l = sb.length();
        while (l > 0 && (sb.charAt(l - 1) == ' ')) l--;
        return l == 0 || sb.charAt(l - 1) == '\n';
    }

    private static void newline(StringBuilder sb, int indent) {
        int l = sb.length();
        while (l > 0 && sb.charAt(l - 1) == ' ') {
            sb.setLength(--l);
        }
        if (l > 0 && sb.charAt(l - 1) != '\n') sb.append('\n');
        else if (l == 0) return;
        for (int i = 0; i < indent; i++) sb.append("    ");
    }

    private static void fixIndent(StringBuilder sb, int indent) {
        int l = sb.length();
        while (l > 0 && sb.charAt(l - 1) == ' ') sb.setLength(--l);
        if (l > 0 && sb.charAt(l - 1) != '\n') sb.append('\n');
        for (int i = 0; i < indent; i++) sb.append("    ");
    }

    private static boolean spaceBetween(Token a, Token b, List<Token> toks, int bi) {
        String x = a.text;
        String y = b.text;
        if (a.type == JsTokenizer.PUNCT) {
            if (x.equals("(") || x.equals("[") || x.equals(".") || x.equals("?.") || x.equals("!") || x.equals("~")
                    || x.equals("...")) return false;
            if (x.equals("++") || x.equals("--")) return !isPrefixContext(toks, bi - 1) && JsTokenizer.isWordChar(y.charAt(0)) && false;
            if (x.equals(",") || x.equals(";")) return true;
            if (x.equals(")")) {
                if (b.type == JsTokenizer.PUNCT && (y.equals(")") || y.equals("]") || y.equals(",") || y.equals(";")
                        || y.equals(".") || y.equals("?.") || y.equals("(") || y.equals("[") || y.equals("++") || y.equals("--"))) {
                    return false;
                }
                return true;
            }
            if (x.equals("]")) {
                if (b.type == JsTokenizer.PUNCT && (y.equals(")") || y.equals("]") || y.equals(",") || y.equals(";")
                        || y.equals(".") || y.equals("?.") || y.equals("(") || y.equals("[") || y.equals("++") || y.equals("--"))) {
                    return false;
                }
                return true;
            }
            if (x.equals(":")) return true;
            if ((x.equals("+") || x.equals("-")) && isUnaryAt(toks, bi - 1)) return false;
            if (BINARY.contains(x) || x.equals("+") || x.equals("-")) return true;
            if (x.equals("{")) return true;
            if (x.equals("}")) return true;
        }
        if (b.type == JsTokenizer.PUNCT) {
            if (y.equals(")") || y.equals("]") || y.equals(",") || y.equals(";") || y.equals(".") || y.equals("?.")
                    || y.equals("[")) return false;
            if (y.equals("(")) {
                if (a.type == JsTokenizer.IDENT) {
                    if (CONTROL.contains(x) || x.equals("function") && false) return true;
                    if (x.equals("function") || x.equals("return") || x.equals("typeof") || x.equals("await")
                            || x.equals("yield") || x.equals("in") || x.equals("of") || x.equals("case")
                            || x.equals("throw") || x.equals("new") && false || x.equals("delete") || x.equals("void")
                            || x.equals("else") || x.equals("do")) return !x.equals("function") || true;
                    return false;
                }
                return a.type == JsTokenizer.PUNCT && (BINARY.contains(x));
            }
            if (y.equals("++") || y.equals("--")) return false;
            if (y.equals(":")) return isTernaryColon(toks, bi);
            if (y.equals("{")) return true;
            if (BINARY.contains(y) || y.equals("+") || y.equals("-")) {
                if ((y.equals("+") || y.equals("-")) && isUnaryAt(toks, bi)) return a.type == JsTokenizer.IDENT && SPACE_AFTER.contains(x);
                return true;
            }
            if (y.equals("!") || y.equals("~")) return a.type == JsTokenizer.IDENT || a.type == JsTokenizer.PUNCT && BINARY.contains(x);
        }
        if (a.type == JsTokenizer.IDENT && SPACE_AFTER.contains(x)) return true;
        return true;
    }

    private static boolean isPrefixContext(List<Token> toks, int idx) {
        return true;
    }

    private static boolean isTernaryColon(List<Token> toks, int colonIdx) {
        // object keys / labels / case: no space before ':'; ternary: space before.
        int depth = 0;
        for (int i = colonIdx - 1; i >= 0; i--) {
            Token t = toks.get(i);
            if (t.type != JsTokenizer.PUNCT) {
                if (t.type == JsTokenizer.IDENT && (t.text.equals("case") || t.text.equals("default")) && depth == 0) return false;
                continue;
            }
            String p = t.text;
            if (p.equals(")") || p.equals("]") || p.equals("}")) depth++;
            else if (p.equals("(") || p.equals("[") || p.equals("{")) {
                if (depth == 0) return false;
                depth--;
            } else if (depth == 0 && p.equals("?")) return true;
            else if (depth == 0 && (p.equals(";") || p.equals(","))) return false;
        }
        return false;
    }

    /** True when the + or - at {@code idx} is a sign, not an arithmetic operator. */
    private static boolean isUnaryAt(List<Token> toks, int idx) {
        int j = idx - 1;
        while (j >= 0 && toks.get(j).type == JsTokenizer.COMMENT) j--;
        if (j < 0) return true;
        Token p = toks.get(j);
        switch (p.type) {
            case JsTokenizer.NUMBER: case JsTokenizer.STRING: case JsTokenizer.TEMPLATE: case JsTokenizer.REGEX:
                return false;
            case JsTokenizer.IDENT:
                return JsTokenizer.KEYWORDS.contains(p.text) && !(p.text.equals("this") || p.text.equals("true")
                        || p.text.equals("false") || p.text.equals("null") || p.text.equals("undefined")
                        || p.text.equals("super") || p.text.equals("arguments"));
            default:
                return !(p.is(")") || p.is("]") || p.is("}") || p.is("++") || p.is("--"));
        }
    }
}
