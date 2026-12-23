package io.github.abdurazaaqmohammed.feature.js;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.feature.js.JsScopes.Binding;

/**
 * Reverses the "string table" style of obfuscation (javascript-obfuscator and relatives): rebuilds
 * and rotates the table, decodes it, inlines the helper objects, straightens shuffled switch blocks,
 * removes the machinery and gives readable names. The input is never executed; only arithmetic,
 * joining of text and the two known decoders are computed here.
 */
final class JsDeobfuscator {
    static final class Result {
        String code;
        int strings;
        int unresolved;
    }

    private static final String ALPHABET =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+/=";
    private static final Pattern GENERATED = Pattern.compile("_0x[0-9a-fA-F]+");
    private static final Object UNKNOWN = new Object();
    private static final long MAX_STEPS = 40_000_000L;

    private static final class Decoder {
        final Table table;
        int offset;
        boolean base64;
        boolean rc4;
        final Map<String, String> cache = new HashMap<>();

        Decoder(Table table) {
            this.table = table;
        }
    }

    private static final class Table {
        final JsNode function;
        final List<String> values = new ArrayList<>();
        int shift;

        Table(JsNode function) {
            this.function = function;
        }
    }

    private final JsNode program;
    private final Result result = new Result();
    private final Map<JsNode, Table> tables = new IdentityHashMap<>();
    private final Map<JsNode, Decoder> decoders = new IdentityHashMap<>();
    /** Decoders, tables and wrappers, removed once nothing uses them. */
    private final Set<JsNode> machinery = Collections.newSetFromMap(new IdentityHashMap<>());
    private JsScopes scopes;
    private long steps;

    private JsDeobfuscator(JsNode program) {
        this.program = program;
    }

    /**
     * Null when the file does not use a string table, so other cleanup should handle it. Throws with
     * a short reason when it does but this decoder cannot finish.
     */
    static Result run(String source) {
        if (!source.contains("function")) return null;
        JsNode program = JsParser.parse(source);
        return new JsDeobfuscator(program).process();
    }

    private Result process() {
        split(program);
        scopes = JsScopes.of(program);
        findTables(program);
        if (tables.isEmpty()) return null;
        findDecoders(program);
        if (decoders.isEmpty()) throw new IllegalStateException("the string decoder was not recognised");
        if (!rotate(program)) throw new IllegalStateException("the table rotation was not recognised");
        for (int round = 0; round < 12; round++) {
            scopes = JsScopes.of(program);
            findWrappers(program);
            boolean changed = simplify(program);
            split(program);
            scopes = JsScopes.of(program);
            changed |= unflatten(program);
            scopes = JsScopes.of(program);
            changed |= removeUnused(program);
            if (!changed) break;
        }
        if (result.strings == 0) throw new IllegalStateException("no lookups could be decoded");
        scopes = JsScopes.of(program);
        countUnresolved(program);
        rename();
        result.code = JsPrinter.print(program);
        return result;
    }

    // ---- layout
    private static int firstStatement(JsNode n) {
        if (n.is("Program") || n.is("Block")) return 0;
        return n.is("Case") ? 1 : -1;
    }

    /** One statement per line: splits comma chains and multiple declarations. */
    private void split(JsNode n) {
        for (JsNode k : n.kids) split(k);
        int from = firstStatement(n);
        if (from < 0) return;
        List<JsNode> out = new ArrayList<>(n.kids.subList(0, from));
        for (JsNode s : n.kids.subList(from, n.kids.size())) {
            if (s.is("ExprStmt") && s.kid(0).is("Seq")) {
                for (JsNode e : s.kid(0).kids) out.add(new JsNode("ExprStmt", null, e));
            } else if (s.is("Var") && s.kids.size() > 1) {
                for (JsNode d : s.kids) out.add(new JsNode("Var", s.value, d));
            } else if (s.is("Return") && !s.kids.isEmpty() && s.kid(0).is("Seq")) {
                List<JsNode> parts = s.kid(0).kids;
                for (JsNode e : parts.subList(0, parts.size() - 1)) out.add(new JsNode("ExprStmt", null, e));
                out.add(new JsNode("Return", null, parts.get(parts.size() - 1)));
            } else if (!s.is("Empty")) {
                out.add(s);
            }
        }
        n.kids.clear();
        n.kids.addAll(out);
    }

    // ---- finding the machinery
    private void findTables(JsNode n) {
        if (n.is("FunctionDecl") && n.kid(1).is("Block")) {
            JsNode array = null;
            boolean replacesItself = false;
            for (JsNode s : n.kid(1).kids) {
                if (s.is("Var") && s.kid(0).kids.size() > 1 && s.kid(0).kid(1).is("Array")) {
                    array = s.kid(0).kid(1);
                } else if (s.is("ExprStmt") && s.kid(0).is("Assign") && s.kid(0).kid(0).is("Id")
                        && s.kid(0).kid(0).value.equals(n.value)) {
                    replacesItself = true;
                }
            }
            if (array != null && replacesItself && !array.kids.isEmpty()
                    && array.kids.stream().allMatch(k -> k.is("Str"))) {
                Table table = new Table(n);
                for (JsNode k : array.kids) table.values.add(k.value);
                tables.put(n, table);
                machinery.add(n);
                return;
            }
        }
        for (JsNode k : n.kids) findTables(k);
    }

    private static boolean any(JsNode n, java.util.function.Predicate<JsNode> test) {
        if (test.test(n)) return true;
        for (JsNode k : n.kids) {
            if (any(k, test)) return true;
        }
        return false;
    }

    private Table tableCalledBy(JsNode n) {
        if (n.is("Call") && n.kid(0).is("Id")) {
            Binding b = scopes.refs.get(n.kid(0));
            if (b != null && tables.containsKey(b.decl)) return tables.get(b.decl);
        }
        for (JsNode k : n.kids) {
            Table t = tableCalledBy(k);
            if (t != null) return t;
        }
        return null;
    }

    private static String memberName(JsNode member) {
        JsNode key = member.kid(1);
        if (!member.flag) return key.value;
        return key.is("Str") ? key.value : null;
    }

    private void findDecoders(JsNode n) {
        if (n.is("FunctionDecl") && !tables.containsKey(n) && !n.kid(0).kids.isEmpty()) {
            Table table = tableCalledBy(n.kid(1));
            // Only the decoder indexes the table; the rotation loop merely passes it around.
            if (table != null && any(n.kid(1), x -> x.is("Return"))) {
                Decoder d = new Decoder(table);
                d.base64 = any(n, x -> x.is("Str") && x.value.equals(ALPHABET));
                d.rc4 = d.base64 && any(n, x -> x.is("Call") && x.kid(0).is("Member")
                        && "charCodeAt".equals(memberName(x.kid(0))) && x.kids.size() > 1
                        && x.kid(1).is("Binary") && x.kid(1).value.equals("%")
                        && x.kid(1).kid(1).is("Member") && "length".equals(memberName(x.kid(1).kid(1))));
                d.offset = offset(n);
                decoders.put(n, d);
                machinery.add(n);
                return;
            }
        }
        for (JsNode k : n.kids) findDecoders(k);
    }

    /** The amount subtracted from the index before the lookup. */
    private int offset(JsNode decoder) {
        JsNode first = decoder.kid(0).kid(0);
        if (!first.is("Id")) return 0;
        Binding param = scopes.decls.get(first);
        int[] found = {0};
        any(decoder.kid(1), x -> {
            if (!x.is("Assign") || !x.value.equals("=") || !x.kid(0).is("Id")
                    || scopes.refs.get(x.kid(0)) != param || !x.kid(1).is("Binary")) {
                return false;
            }
            JsNode sum = x.kid(1);
            Object amount = eval(sum.kid(1), new IdentityHashMap<>(), 0);
            if (!(amount instanceof Double)) return false;
            if (sum.value.equals("-")) found[0] = (int) (double) (Double) amount;
            else if (sum.value.equals("+")) found[0] = -(int) (double) (Double) amount;
            return true;
        });
        return found[0];
    }

    /** A function that only forwards to a decoder, possibly shifting its arguments. */
    private boolean isWrapper(JsNode f) {
        if (!f.is("FunctionDecl") || f.kid(1).kids.size() != 1) return false;
        JsNode only = f.kid(1).kid(0);
        if (!only.is("Return") || only.kids.isEmpty() || !only.kid(0).is("Call") || !only.kid(0).kid(0).is("Id")) {
            return false;
        }
        Binding target = scopes.refs.get(only.kid(0).kid(0));
        return target != null && target.writes == 0
                && (decoders.containsKey(target.decl) || machinery.contains(target.decl) && target.decl != f);
    }

    private void findWrappers(JsNode n) {
        if (isWrapper(n)) machinery.add(n);
        for (JsNode k : n.kids) findWrappers(k);
    }

    // ---- evaluating constants
    private static boolean truthy(Object v) {
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Double) return (Double) v != 0 && !Double.isNaN((Double) v);
        return !((String) v).isEmpty();
    }

    static Double number(String text) {
        try {
            String t = text.replace("_", "").toLowerCase(java.util.Locale.ROOT);
            if (t.startsWith("0x")) return (double) Long.parseLong(t.substring(2), 16);
            if (t.startsWith("0b")) return (double) Long.parseLong(t.substring(2), 2);
            if (t.startsWith("0o")) return (double) Long.parseLong(t.substring(2), 8);
            if (t.length() > 1 && t.charAt(0) == '0' && t.matches("0[0-7]+")) return (double) Long.parseLong(t, 8);
            if (t.endsWith("n")) return null;
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static final Pattern LEADING_INT = Pattern.compile("^\\s*([+-]?)(\\d+)");

    static double parseInt(String s) {
        java.util.regex.Matcher m = LEADING_INT.matcher(s);
        if (!m.find()) return Double.NaN;
        double v = Double.parseDouble(m.group(2));
        return m.group(1).equals("-") ? -v : v;
    }

    private static String text(double d) {
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        return Double.toString(d);
    }

    private static Object binary(String op, Object a, Object b) {
        if (op.equals("+") && (a instanceof String || b instanceof String)) {
            if (a instanceof Boolean || b instanceof Boolean) return UNKNOWN;
            return (a instanceof String ? (String) a : text((Double) a))
                    + (b instanceof String ? (String) b : text((Double) b));
        }
        if (!(a instanceof Double) || !(b instanceof Double)) return UNKNOWN;
        double x = (Double) a;
        double y = (Double) b;
        switch (op) {
            case "+": return x + y;
            case "-": return x - y;
            case "*": return x * y;
            case "/": return x / y;
            case "%": return x % y;
            case "&": return (double) ((int) (long) x & (int) (long) y);
            case "|": return (double) ((int) (long) x | (int) (long) y);
            case "^": return (double) ((int) (long) x ^ (int) (long) y);
            case "<<": return (double) ((int) (long) x << (int) (long) y);
            case ">>": return (double) ((int) (long) x >> (int) (long) y);
            default: return UNKNOWN;
        }
    }

    /** The value of an expression that only depends on constants, or UNKNOWN. */
    private Object eval(JsNode e, Map<Binding, Object> env, int depth) {
        if (++steps > MAX_STEPS) throw new IllegalStateException("The file is too complex to decode");
        if (depth > 40) return UNKNOWN;
        switch (e.type) {
            case "Num": {
                Double d = number(e.value);
                return d == null ? UNKNOWN : d;
            }
            case "Str":
                return e.value;
            case "Word":
                if (e.value.equals("true")) return true;
                if (e.value.equals("false")) return false;
                return UNKNOWN;
            case "Unary": {
                if (e.value.equals("!") && e.kid(0).is("Array")) return false;
                Object v = eval(e.kid(0), env, depth + 1);
                if (v == UNKNOWN) return v;
                if (e.value.equals("!")) return !truthy(v);
                if (!(v instanceof Double)) return UNKNOWN;
                if (e.value.equals("-")) return -(Double) v;
                if (e.value.equals("+")) return v;
                if (e.value.equals("~")) return (double) ~(int) (long) (double) (Double) v;
                return UNKNOWN;
            }
            case "Binary": {
                Object a = eval(e.kid(0), env, depth + 1);
                if (a == UNKNOWN) return a;
                Object b = eval(e.kid(1), env, depth + 1);
                return b == UNKNOWN ? b : binary(e.value, a, b);
            }
            case "Id": {
                Binding b = scopes.refs.get(e);
                if (b == null) return UNKNOWN;
                if (env.containsKey(b)) return env.get(b);
                if (b.writes == 0 && b.declarations == 1 && b.decl.is("Declarator") && b.decl.kids.size() > 1) {
                    JsNode init = b.decl.kid(1);
                    if (init.is("Num") || init.is("Str")) return eval(init, env, depth + 1);
                }
                return UNKNOWN;
            }
            case "Member": {
                JsNode value = property(e, env, depth);
                return value == null ? UNKNOWN : eval(value, env, depth + 1);
            }
            case "Call":
                return call(e, env, depth);
            default:
                return UNKNOWN;
        }
    }

    private Object call(JsNode e, Map<Binding, Object> env, int depth) {
        JsNode callee = e.kid(0);
        if (!callee.is("Id")) return UNKNOWN;
        Binding b = scopes.refs.get(callee);
        List<Object> args = new ArrayList<>();
        for (int i = 1; i < e.kids.size(); i++) {
            Object v = eval(e.kid(i), env, depth + 1);
            if (v == UNKNOWN) return UNKNOWN;
            args.add(v);
        }
        if (b == null) {
            if (callee.value.equals("parseInt") && !args.isEmpty()) {
                return args.get(0) instanceof String ? parseInt((String) args.get(0)) : UNKNOWN;
            }
            return UNKNOWN;
        }
        Decoder d = decoders.get(b.decl);
        if (d != null) return decode(d, args);
        if (b.writes != 0 || !isWrapper(b.decl)) return UNKNOWN;
        List<JsNode> params = b.decl.kid(0).kids;
        Map<Binding, Object> inner = new HashMap<>(env);
        for (int i = 0; i < params.size(); i++) {
            if (!params.get(i).is("Id")) return UNKNOWN;
            inner.put(scopes.decls.get(params.get(i)), i < args.size() ? args.get(i) : UNKNOWN);
        }
        return eval(b.decl.kid(1).kid(0).kid(0), inner, depth + 1);
    }

    private Object decode(Decoder d, List<Object> args) {
        if (args.isEmpty()) return UNKNOWN;
        Object first = args.get(0);
        double index = first instanceof Double ? (Double) first
                : first instanceof String && number((String) first) != null ? number((String) first) : Double.NaN;
        if (Double.isNaN(index)) return UNKNOWN;
        int at = (int) index - d.offset;
        int size = d.table.values.size();
        if (at < 0 || at >= size) return UNKNOWN;
        String raw = d.table.values.get((at + d.table.shift) % size);
        if (!d.base64) return raw;
        String key = "";
        if (d.rc4) {
            if (args.size() < 2 || !(args.get(1) instanceof String)) return UNKNOWN;
            key = (String) args.get(1);
            if (key.isEmpty()) return UNKNOWN;
        }
        String cached = d.cache.get(key + '\u0000' + raw);
        if (cached == null) {
            cached = base64(raw);
            if (cached == null) return UNKNOWN;
            if (d.rc4) cached = rc4(cached, key);
            d.cache.put(key + '\u0000' + raw, cached);
        }
        return cached;
    }

    /** Base64 with lower case first, then UTF-8, exactly as the obfuscator's decoder does it. */
    static String base64(String in) {
        StringBuilder percent = new StringBuilder();
        int buffer = 0;
        int count = 0;
        for (int i = 0; i < in.length(); i++) {
            int v = ALPHABET.indexOf(in.charAt(i));
            if (v < 0) continue;
            buffer = count % 4 != 0 ? buffer * 64 + v : v;
            if (count++ % 4 != 0) {
                int c = 255 & (buffer >> (-2 * count & 6));
                percent.append('%').append(Character.forDigit(c >> 4, 16)).append(Character.forDigit(c & 15, 16));
            }
        }
        try {
            return URLDecoder.decode(percent.toString(), StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return null;
        }
    }

    static String rc4(String data, String key) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + key.charAt(i % key.length())) % 256;
            int t = s[i];
            s[i] = s[j];
            s[j] = t;
        }
        StringBuilder out = new StringBuilder(data.length());
        int i = 0;
        j = 0;
        for (int n = 0; n < data.length(); n++) {
            i = (i + 1) % 256;
            j = (j + s[i]) % 256;
            int t = s[i];
            s[i] = s[j];
            s[j] = t;
            out.append((char) (data.charAt(n) ^ s[(s[i] + s[j]) % 256]));
        }
        return out.toString();
    }

    // ---- rotation
    /** Turns each table until the obfuscator's own checksum matches, then drops that loop. */
    private boolean rotate(JsNode n) {
        for (int i = firstStatement(n); i >= 0 && i < n.kids.size(); i++) {
            JsNode s = n.kid(i);
            if (!s.is("ExprStmt")) continue;
            JsNode call = s.kid(0);
            if (call.is("Unary")) call = call.kid(0);
            if (!call.is("Call") || !call.kid(0).is("FunctionExpr") || call.kids.size() < 3
                    || !call.kid(1).is("Id")) {
                continue;
            }
            Binding b = scopes.refs.get(call.kid(1));
            Table table = b == null ? null : tables.get(b.decl);
            if (table == null) continue;
            Object target = eval(call.kid(2), new IdentityHashMap<>(), 0);
            JsNode checksum = checksum(call.kid(0));
            if (!(target instanceof Double) || checksum == null) return false;
            findWrappers(call.kid(0));
            boolean matched = false;
            for (int turn = 0; turn <= table.values.size() && !matched; turn++) {
                Object got = eval(checksum, new IdentityHashMap<>(), 0);
                matched = target.equals(got);
                if (!matched) table.shift = (table.shift + 1) % table.values.size();
            }
            if (!matched) return false;
            n.kids.remove(i--);
        }
        for (JsNode k : n.kids) {
            if (!rotate(k)) return false;
        }
        return true;
    }

    private static JsNode checksum(JsNode n) {
        if (n.is("Try")) {
            for (JsNode s : n.kid(0).kids) {
                if (s.is("Var") && s.kid(0).kids.size() > 1 && any(s, x -> x.is("Id") && x.value.equals("parseInt"))) {
                    return s.kid(0).kid(1);
                }
            }
        }
        for (JsNode k : n.kids) {
            JsNode found = checksum(k);
            if (found != null) return found;
        }
        return null;
    }

    // ---- helper objects
    /** True when an object is only ever read through its members, so those reads can be replaced. */
    private boolean constantObject(Binding b) {
        // Only the obfuscator's own helper objects are inlined, never the author's.
        if (!GENERATED.matcher(b.name).matches() || b.writes != 0 || b.declarations != 1
                || !b.decl.is("Declarator") || b.decl.kids.size() < 2
                || !b.decl.kid(1).is("Object")) {
            return false;
        }
        for (JsNode p : b.decl.kid(1).kids) {
            if (!p.is("Prop") || !p.value.equals("init") || p.flag
                    || any(p, x -> x.is("Word") && x.value.equals("this"))) {
                return false;
            }
        }
        for (JsNode ref : b.refs) {
            JsNode member = scopes.parents.get(ref);
            if (member == null) return false;
            // A read that was already replaced by its value no longer holds the name.
            if (!member.kids.contains(ref)) continue;
            if (!member.is("Member") || member.kid(0) != ref) return false;
            JsNode use = scopes.parents.get(member);
            if (use == null) continue;
            if ((use.is("Assign") && use.kid(0) == member) || use.is("Update")
                    || (use.is("Unary") && use.value.equals("delete"))) {
                return false;
            }
        }
        return true;
    }

    /** The value stored under the member being read in a constant object, or null. */
    private JsNode property(JsNode member, Map<Binding, Object> env, int depth) {
        if (!member.kid(0).is("Id")) return null;
        Binding b = scopes.refs.get(member.kid(0));
        if (b == null || !constantObject(b)) return null;
        Object key = member.flag ? eval(member.kid(1), env, depth + 1) : member.kid(1).value;
        if (!(key instanceof String)) return null;
        JsNode found = null;
        for (JsNode p : b.decl.kid(1).kids) {
            if (key.equals(p.kid(0).value)) found = p.kid(1);
        }
        return found;
    }

    private static boolean literal(JsNode n) {
        return n.is("Str") || n.is("Num") || n.is("Word") && (n.value.equals("true") || n.value.equals("false"))
                || n.is("Unary") && n.value.equals("-") && n.kid(0).is("Num");
    }

    /** Replaces a call to a one-line helper such as f(a, b) { return a(b); } with its body. */
    private boolean inline(JsNode call) {
        if (!call.kid(0).is("Member")) return false;
        JsNode f = property(call.kid(0), new IdentityHashMap<>(), 0);
        if (f == null || !f.is("FunctionExpr") || f.value != null || f.flag || f.flag2
                || f.kid(1).kids.size() != 1 || !f.kid(1).kid(0).is("Return") || f.kid(1).kid(0).kids.isEmpty()) {
            return false;
        }
        List<JsNode> params = f.kid(0).kids;
        if (params.size() != call.kids.size() - 1) return false;
        List<String> order = new ArrayList<>();
        JsNode body = f.kid(1).kid(0).kid(0);
        if (!body.is("Call") && !body.is("Binary")) return false;
        if (body.is("Binary") && (body.value.equals("||") || body.value.equals("&&") || body.value.equals("??"))) {
            for (JsNode arg : call.kids.subList(1, call.kids.size())) {
                if (!arg.is("Id") && !literal(arg)) return false;
            }
        }
        // Each parameter must be used exactly once and in order, so nothing is evaluated differently.
        for (JsNode k : body.kids) {
            if (!k.is("Id")) return false;
            order.add(k.value);
        }
        if (order.size() != params.size()) return false;
        for (int i = 0; i < params.size(); i++) {
            if (!params.get(i).is("Id") || !params.get(i).value.equals(order.get(i))) return false;
        }
        // Calling a.b directly would pass a as this, which the helper did not.
        if (body.is("Call") && call.kid(1).is("Member")) return false;
        JsNode replacement = body.copy();
        for (int i = 0; i < replacement.kids.size(); i++) replacement.kids.set(i, call.kid(i + 1));
        call.become(replacement);
        return true;
    }

    private boolean simplify(JsNode n) {
        boolean changed = false;
        if (decoders.containsKey(n) || tables.containsKey(n)) return false;
        for (JsNode k : n.kids) changed |= simplify(k);
        switch (n.type) {
            case "Call": {
                Binding b = n.kid(0).is("Id") ? scopes.refs.get(n.kid(0)) : null;
                if (b != null && machinery.contains(b.decl)) {
                    Object v = eval(n, new IdentityHashMap<>(), 0);
                    if (v instanceof String) {
                        n.become(JsNode.str((String) v));
                        result.strings++;
                        return true;
                    }
                    return changed;
                }
                return inline(n) || changed;
            }
            case "Member": {
                JsNode parent = scopes.parents.get(n);
                boolean target = parent != null && parent.is("Assign") && parent.kid(0) == n;
                if (!target) {
                    JsNode value = property(n, new IdentityHashMap<>(), 0);
                    if (value != null && literal(value)) {
                        n.become(value.copy());
                        return true;
                    }
                }
                if (n.flag && n.kid(1).is("Str") && JsPrinter.isName(n.kid(1).value)) {
                    n.kids.set(1, new JsNode("Key", n.kid(1).value));
                    n.flag = false;
                    return true;
                }
                return changed;
            }
            case "Binary": {
                JsNode a = n.kid(0);
                JsNode b = n.kid(1);
                if (n.value.equals("+") && b.is("Str")) {
                    if (a.is("Str")) {
                        n.become(JsNode.str(a.value + b.value));
                        return true;
                    }
                    // (x + 'a') + 'b' is the same as x + 'ab'.
                    if (a.is("Binary") && a.value.equals("+") && a.kid(1).is("Str")) {
                        JsNode joined = JsNode.str(a.kid(1).value + b.value);
                        n.kids.set(0, a.kid(0));
                        n.kids.set(1, joined);
                        return true;
                    }
                }
                if (literal(a) && literal(b) && !a.is("Str") && !b.is("Str")) {
                    Object v = eval(n, new IdentityHashMap<>(), 0);
                    if (v instanceof Double && Double.isFinite((Double) v) && Math.abs((Double) v) < 1e15) {
                        n.become(JsNode.num((Double) v));
                        return true;
                    }
                }
                return changed;
            }
            case "Unary":
                if (n.value.equals("!")) {
                    JsNode a = n.kid(0);
                    Object v = null;
                    if (a.is("Array") && a.kids.isEmpty()) v = false;
                    else if (a.is("Num") && number(a.value) != null) v = number(a.value) == 0;
                    else if (a.is("Word") && a.value.equals("true")) v = false;
                    else if (a.is("Word") && a.value.equals("false")) v = true;
                    if (v != null) {
                        n.become(new JsNode("Word", v.toString()));
                        return true;
                    }
                }
                return changed;
            case "Num": {
                Double d = number(n.value);
                if (d != null && n.value.length() > 1 && n.value.charAt(1) != '.' && n.value.charAt(0) == '0') {
                    n.value = text(d);
                    return true;
                }
                return changed;
            }
            default:
                return changed;
        }
    }

    // ---- shuffled switch blocks
    private static boolean leaves(JsNode n, boolean inSwitch) {
        if (n.is("Continue") || (n.is("Break") && (!inSwitch || n.value != null))) return true;
        if (n.is("FunctionDecl") || n.is("FunctionExpr") || n.is("Arrow") || n.is("Class")
                || n.is("For") || n.is("ForEach") || n.is("While") || n.is("DoWhile")) {
            return false;
        }
        for (JsNode k : n.kids) {
            if (leaves(k, inSwitch || n.is("Switch"))) return true;
        }
        return false;
    }

    /** var order = 'b|a'.split('|'), i = 0; while (true) { switch (order[i++]) {...} break; } */
    private boolean unflatten(JsNode n) {
        boolean changed = false;
        for (JsNode k : n.kids) changed |= unflatten(k);
        int from = firstStatement(n);
        for (int at = from; from >= 0 && at < n.kids.size(); at++) {
            List<JsNode> ordered = ordered(n.kid(at));
            if (ordered == null) continue;
            n.kids.remove(at);
            n.kids.addAll(at, ordered);
            changed = true;
        }
        return changed;
    }

    private List<JsNode> ordered(JsNode loop) {
        if (!loop.is("While") && !loop.is("For")) return null;
        JsNode test = loop.is("While") ? loop.kid(0) : loop.kid(1);
        if (!test.is("Empty") && !(test.is("Word") && test.value.equals("true"))) return null;
        JsNode body = loop.kids.get(loop.kids.size() - 1);
        if (!body.is("Block") || body.kids.size() != 2 || !body.kid(0).is("Switch") || !body.kid(1).is("Break")) {
            return null;
        }
        JsNode sw = body.kid(0);
        JsNode subject = sw.kid(0);
        if (!subject.is("Member") || !subject.flag || !subject.kid(0).is("Id") || !subject.kid(1).is("Update")) {
            return null;
        }
        Binding order = scopes.refs.get(subject.kid(0));
        if (order == null || order.writes != 0 || !order.decl.is("Declarator") || order.decl.kids.size() < 2) {
            return null;
        }
        JsNode init = order.decl.kid(1);
        if (!init.is("Call") || init.kids.size() != 2 || !init.kid(0).is("Member") || !init.kid(1).is("Str")
                || !"split".equals(memberName(init.kid(0))) || !init.kid(0).kid(0).is("Str")) {
            return null;
        }
        Map<String, JsNode> cases = new HashMap<>();
        for (JsNode c : sw.kids.subList(1, sw.kids.size())) {
            if (!c.kid(0).is("Str")) return null;
            cases.put(c.kid(0).value, c);
        }
        List<JsNode> out = new ArrayList<>();
        for (String step : init.kid(0).kid(0).value.split(Pattern.quote(init.kid(1).value))) {
            JsNode c = cases.get(step);
            if (c == null || c.kids.size() < 2) return null;
            JsNode last = c.kids.get(c.kids.size() - 1);
            int end = c.kids.size() - (last.is("Continue") && last.value == null ? 1 : 0);
            if (end == c.kids.size() && !last.is("Return") && !last.is("Throw")) return null;
            for (JsNode s : c.kids.subList(1, end)) {
                if (leaves(s, false)) return null;
                out.add(s);
            }
        }
        return out;
    }

    // ---- removing what is no longer used
    private boolean usedOutside(Binding b, JsNode self) {
        for (JsNode ref : b.refs) {
            JsNode p = ref;
            while (p != null && p != self) p = scopes.parents.get(p);
            if (p == null) return true;
        }
        return false;
    }

    private boolean removeUnused(JsNode n) {
        boolean changed = false;
        for (JsNode k : n.kids) changed |= removeUnused(k);
        int from = firstStatement(n);
        for (int i = from; from >= 0 && i < n.kids.size(); i++) {
            JsNode s = n.kid(i);
            boolean unused = false;
            if (s.is("FunctionDecl") && machinery.contains(s)) {
                Binding b = scopes.decls.get(s);
                unused = b != null && !usedOutside(b, s);
            } else if (s.is("Var") && s.kids.size() == 1 && s.kid(0).kid(0).is("Id")) {
                JsNode d = s.kid(0);
                Binding b = scopes.decls.get(d);
                unused = b != null && b.refs.isEmpty() && b.writes == 0
                        && GENERATED.matcher(b.name).matches() && (d.kids.size() < 2 || harmless(d.kid(1)));
            }
            if (unused) {
                n.kids.remove(i--);
                changed = true;
            }
        }
        return changed;
    }

    /** Creating this value cannot do anything besides creating it. */
    private static boolean harmless(JsNode n) {
        if (literal(n) || n.is("FunctionExpr") || n.is("Arrow")) return true;
        if (n.is("Call")) {
            return n.kid(0).is("Member") && n.kid(0).kid(0).is("Str") && "split".equals(memberName(n.kid(0)));
        }
        if (n.is("Object")) {
            for (JsNode p : n.kids) {
                if (!p.is("Prop") || p.flag || p.kids.size() < 2 || !harmless(p.kid(1))) return false;
            }
            return true;
        }
        if (n.is("Binary")) return harmless(n.kid(0)) && harmless(n.kid(1));
        return false;
    }

    private void countUnresolved(JsNode n) {
        if (n.is("Call") && n.kid(0).is("Id")) {
            Binding b = scopes.refs.get(n.kid(0));
            if (b != null && decoders.containsKey(b.decl)) result.unresolved++;
        }
        for (JsNode k : n.kids) countUnresolved(k);
    }

    // ---- readable names
    private void collectNames(JsNode n, Set<String> names) {
        if (n.value != null && (n.is("Id") || n.is("FunctionDecl") || n.is("FunctionExpr") || n.is("Class"))) {
            names.add(n.value);
        }
        for (JsNode k : n.kids) collectNames(k, names);
    }

    private static String camel(String words) {
        StringBuilder out = new StringBuilder();
        boolean upper = false;
        for (char c : words.toCharArray()) {
            if (!Character.isLetterOrDigit(c)) {
                upper = out.length() > 0;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        if (out.length() == 0 || !Character.isLetter(out.charAt(0))) return "value";
        return out.toString();
    }

    private String suggest(Binding b) {
        JsNode d = b.decl;
        if (b.param) {
            JsNode p = scopes.parents.get(d);
            JsNode owner = p == null ? null : scopes.parents.get(p);
            return p != null && p.is("Try") ? "error" : owner != null ? "arg" : "value";
        }
        if (d.is("Spec")) {
            JsNode statement = scopes.parents.get(d);
            String module = statement.kids.get(statement.kids.size() - 1).value;
            String[] parts = module.replaceFirst("^node:", "").split("/");
            int i = parts.length - 1;
            while (i > 0 && (parts[i].equals("strict") || parts[i].equals("promises") || parts[i].equals("index"))) i--;
            return camel(parts[i].replaceAll("\\.[cm]?js$", ""));
        }
        if (d.is("FunctionDecl") || d.is("FunctionExpr")) return "helper";
        if (d.is("Declarator") && d.kids.size() > 1) {
            JsNode init = d.kid(1);
            if (init.is("Call")) {
                JsNode f = init.kid(0);
                String name = f.is("Id") ? f.value : f.is("Member") ? memberName(f) : null;
                if (name != null && !GENERATED.matcher(name).matches()) return camel(name) + "Result";
            }
            if (init.is("Object")) return "options";
            if (init.is("Array")) return "list";
            if (init.is("Str")) return "text";
            if (init.is("Num")) return "number";
            if (init.is("FunctionExpr") || init.is("Arrow")) return "helper";
        }
        return "value";
    }

    private boolean exported(JsNode declaration) {
        for (JsNode n = declaration; n != null; n = scopes.parents.get(n)) {
            if (n.is("Export")) return true;
            if (n.is("Block")) return false;
        }
        return false;
    }

    private void rename() {
        Set<String> taken = new HashSet<>(JsTokenizer.KEYWORDS);
        collectNames(program, taken);
        Map<Binding, String> names = new HashMap<>();
        for (Binding b : scopes.all) {
            // Exported names are part of how other files use this one.
            if (b.pinned || !GENERATED.matcher(b.name).matches() || exported(b.decl)) continue;
            String base = suggest(b);
            String name = base;
            for (int i = 2; taken.contains(name); i++) name = base + i;
            taken.add(name);
            names.put(b, name);
        }
        apply(program, names);
    }

    private void apply(JsNode n, Map<Binding, String> names) {
        if (n.is("Id")) {
            String name = names.get(scopes.refs.get(n));
            if (name == null) name = names.get(scopes.decls.get(n));
            if (name != null) n.value = name;
        } else if (n.is("FunctionDecl") || n.is("FunctionExpr")) {
            String name = names.get(scopes.decls.get(n));
            if (name != null) n.value = name;
        }
        for (JsNode k : n.kids) apply(k, names);
    }
}
