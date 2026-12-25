package io.github.abdurazaaqmohammed.feature.js;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.js.JsScopes.Binding;

/**
 * Decodes the heavier kind of obfuscation: numbers and text kept in one constant list, text packed
 * with per-function alphabets. Nothing from the input is ever executed.
 */
final class JsConfuserDecoder {
    private final JsNode program;
    private JsScopes scopes;
    private int constants;
    private int strings;
    /** The word list the other decoders are built from. */
    private String[] words;

    private JsConfuserDecoder(JsNode program) {
        this.program = program;
    }

    static final class Result {
        String code;
        int numbers;
        int texts;
    }

    /** Lets the caller tell this kind of file apart before doing the expensive work. */
    static boolean looksLike(String source) {
        return source.contains(".split('|')") || source.contains(".split(\"|\")")
                || source.contains("\\x73\\x70\\x6c\\x69\\x74");
    }

    /** The decoded file, or null when this is not that kind of obfuscation. */
    static Result run(String source) {
        JsConfuserDecoder d = new JsConfuserDecoder(JsParser.parse(source));
        d.scopes = JsScopes.of(d.program);
        d.inlineConstants();
        if (d.constants == 0) return null;
        d.rebind();
        d.inlineWords();
        d.rebind();
        d.inlineStrings();
        d.rebind();
        d.inlineGlobals();
        d.tidy(d.program);
        d.rebind();
        d.removeUnusedHelpers();
        Result r = new Result();
        r.numbers = d.constants;
        r.texts = d.strings;
        r.code = shortenNames(source, JsPrinter.print(d.program));
        return r;
    }

    private void rebind() {
        scopes = JsScopes.of(program);
    }

    // ---- the constant list

    private static boolean literal(JsNode n) {
        if (n.is("Num") || n.is("Str")) return true;
        if (n.is("Word")) return n.value.equals("true") || n.value.equals("false") || n.value.equals("null");
        if (n.is("Id")) return n.value.equals("undefined") || n.value.equals("NaN");
        return n.is("Unary") && (n.value.equals("-") || n.value.equals("!") || n.value.equals("void"))
                && literal(n.kid(0));
    }

    private static JsNode onlyReturn(JsNode function) {
        JsNode body = function.kid(1);
        if (!body.is("Block")) return body;
        if (body.kids.size() != 1 || !body.kid(0).is("Return") || body.kid(0).kids.isEmpty()) return null;
        return body.kid(0).kid(0);
    }

    /** Functions that only return a list of literals. */
    private Map<Binding, JsNode> providers() {
        Map<Binding, JsNode> out = new IdentityHashMap<>();
        for (Binding b : scopes.all) {
            if (!b.decl.is("FunctionDecl") || b.writes > 0) continue;
            JsNode list = onlyReturn(b.decl);
            if (list == null || !list.is("Array") || list.kids.size() < 16) continue;
            boolean literals = true;
            for (JsNode k : list.kids) literals &= literal(k);
            if (literals) out.put(b, list);
        }
        return out;
    }

    /** Variables that hold such a list: assigned once, from the provider. */
    private Map<Binding, JsNode> lists() {
        Map<Binding, JsNode> providers = providers();
        Map<Binding, JsNode> out = new IdentityHashMap<>();
        for (Binding b : scopes.all) {
            JsNode value = null;
            if (b.decl.is("Declarator") && b.decl.kids.size() > 1 && b.writes == 0) {
                value = b.decl.kid(1);
            } else if (b.writes == 1) {
                for (JsNode use : b.refs) {
                    JsNode p = scopes.parents.get(use);
                    if (p != null && p.is("Assign") && p.value.equals("=") && p.kid(0) == use) value = p.kid(1);
                }
            }
            if (value == null || !value.is("Call") || value.kids.size() != 1 || !value.kid(0).is("Id")) continue;
            Binding from = scopes.refs.get(value.kid(0));
            JsNode list = from == null ? null : providers.get(from);
            if (list != null) out.put(b, list);
        }
        return out;
    }

    private static final class Reader {
        final Binding param;
        final JsNode index;
        final JsNode list;

        Reader(Binding param, JsNode index, JsNode list) {
            this.param = param;
            this.index = index;
            this.list = list;
        }
    }

    /** Functions of the form p => list[arithmetic on p], possibly passed through a wrapper call. */
    private Map<Binding, Reader> readers(Map<Binding, JsNode> lists) {
        Map<Binding, Reader> out = new IdentityHashMap<>();
        for (Binding b : scopes.all) {
            if (b.writes > 0) continue;
            JsNode f = null;
            if (b.decl.is("FunctionDecl")) {
                f = b.decl;
            } else if (b.decl.is("Declarator") && b.decl.kids.size() > 1) {
                f = b.decl.kid(1);
                if (f.is("Call") && f.kids.size() > 1) f = f.kid(1);
            }
            if (f == null || !(f.is("FunctionDecl") || f.is("FunctionExpr") || f.is("Arrow"))) continue;
            JsNode params = f.kid(0);
            if (params.kids.size() != 1 || !params.kid(0).is("Id")) continue;
            JsNode body = onlyReturn(f);
            if (body == null || !body.is("Member") || !body.flag || !body.kid(0).is("Id")) continue;
            Binding list = scopes.refs.get(body.kid(0));
            if (list == null || !lists.containsKey(list)) continue;
            Binding param = scopes.decls.get(params.kid(0));
            out.put(b, new Reader(param, body.kid(1), lists.get(list)));
        }
        return out;
    }

    /** Whole-number arithmetic with one variable; null when it is anything else. */
    private Double number(JsNode e, Binding param, double value, int depth) {
        if (depth > 40) return null;
        switch (e.type) {
            case "Num":
                try {
                    String t = e.value.replace("_", "");
                    return t.startsWith("0x") || t.startsWith("0X")
                            ? (double) Long.parseLong(t.substring(2), 16) : Double.parseDouble(t);
                } catch (NumberFormatException ex) {
                    return null;
                }
            case "Id":
                return scopes.refs.get(e) == param && param != null ? value : null;
            case "Unary": {
                Double a = number(e.kid(0), param, value, depth + 1);
                if (a == null) return null;
                if (e.value.equals("-")) return -a;
                return e.value.equals("+") ? a : null;
            }
            case "Binary": {
                Double a = number(e.kid(0), param, value, depth + 1);
                Double b = number(e.kid(1), param, value, depth + 1);
                if (a == null || b == null) return null;
                switch (e.value) {
                    case "+": return a + b;
                    case "-": return a - b;
                    case "<": return a < b ? 1.0 : 0.0;
                    case ">": return a > b ? 1.0 : 0.0;
                    case "<=": return a <= b ? 1.0 : 0.0;
                    case ">=": return a >= b ? 1.0 : 0.0;
                    default: return null;
                }
            }
            case "Cond": {
                Double test = number(e.kid(0), param, value, depth + 1);
                return test == null ? null : number(e.kid(test != 0 ? 1 : 2), param, value, depth + 1);
            }
            default:
                return null;
        }
    }

    private void inlineConstants() {
        Map<Binding, Reader> readers = readers(lists());
        List<JsNode> calls = new ArrayList<>();
        calls(program, readers, calls);
        for (JsNode call : calls) {
            Reader r = readers.get(scopes.refs.get(call.kid(0)));
            Double arg = number(call.kid(1), null, 0, 0);
            if (arg == null) continue;
            Double index = number(r.index, r.param, arg, 0);
            if (index == null || index < 0 || index >= r.list.kids.size() || index != Math.rint(index)) continue;
            call.become(r.list.kids.get(index.intValue()).copy());
            constants++;
        }
    }

    private void calls(JsNode n, Map<Binding, Reader> readers, List<JsNode> out) {
        for (JsNode k : n.kids) calls(k, readers, out);
        if (n.is("Call") && n.kids.size() == 2 && n.kid(0).is("Id")) {
            Binding b = scopes.refs.get(n.kid(0));
            if (b != null && readers.containsKey(b)) out.add(n);
        }
    }

    // ---- the compressed word list

    private static boolean isFunction(JsNode n) {
        return n.is("FunctionDecl") || n.is("FunctionExpr") || n.is("Arrow");
    }

    private static boolean containsSplit(JsNode n) {
        if (n.is("Str") && n.value.equals("charCodeAt")) return true;
        if (n.is("Key") && n.value.equals("charCodeAt")) return true;
        for (JsNode k : n.kids) if (containsSplit(k)) return true;
        return false;
    }

    private static void collect(JsNode n, String type, List<JsNode> out) {
        if (n.is(type)) out.add(n);
        for (JsNode k : n.kids) collect(k, type, out);
    }

    private Binding function(JsNode id) {
        if (!id.is("Id")) return null;
        Binding b = scopes.refs.get(id);
        return b != null && b.decl.is("FunctionDecl") ? b : null;
    }

    /** Finds list = something(builder, unpacker), runs both by hand and inlines word(n). */
    private void inlineWords() {
        List<JsNode> calls = new ArrayList<>();
        collect(program, "Call", calls);
        Binding list = null;
        for (JsNode call : calls) {
            if (call.kids.size() != 3) continue;
            Binding builder = function(call.kid(1));
            Binding unpacker = function(call.kid(2));
            JsNode parent = scopes.parents.get(call);
            if (builder == null || unpacker == null || !containsSplit(unpacker.decl)
                    || parent == null || !parent.is("Assign") || !parent.kid(0).is("Id")) {
                continue;
            }
            String packed = build(builder.decl);
            if (packed == null) continue;
            words = unpack(packed);
            list = scopes.refs.get(parent.kid(0));
        }
        if (list == null) return;
        Binding word = null;
        for (Binding b : scopes.all) {
            if (!b.decl.is("FunctionDecl")) continue;
            JsNode body = b.decl.kid(1);
            if (body.kids.isEmpty()) continue;
            JsNode last = body.kid(body.kids.size() - 1);
            if (!last.is("Return") || last.kids.isEmpty() || !last.kid(0).is("Cond")) continue;
            JsNode read = last.kid(0).kid(2);
            if (read.is("Member") && read.kid(0).is("Id") && scopes.refs.get(read.kid(0)) == list) word = b;
        }
        if (word == null) return;
        calls.clear();
        collect(program, "Call", calls);
        for (JsNode call : calls) {
            if (call.kids.size() != 2 || !call.kid(0).is("Id") || scopes.refs.get(call.kid(0)) != word) continue;
            Double n = number(call.kid(1), null, 0, 0);
            if (n == null || n < 0 || n >= words.length || n != Math.rint(n)) continue;
            call.become(JsNode.str(words[n.intValue()]));
            strings++;
        }
    }

    /** LZW with the dictionary starting at 256, then split on the bar. */
    static String[] unpack(String packed) {
        Map<Integer, String> dictionary = new java.util.HashMap<>();
        String first = packed.substring(0, 1);
        String previous = first;
        StringBuilder out = new StringBuilder(first);
        int next = 256;
        for (int i = 1; i < packed.length(); i++) {
            int code = packed.charAt(i);
            String entry;
            if (code < 256) entry = String.valueOf((char) code);
            else entry = dictionary.containsKey(code) ? dictionary.get(code) : previous + first;
            out.append(entry);
            first = entry.substring(0, 1);
            dictionary.put(next++, previous + first);
            previous = entry;
        }
        return out.toString().split("\\|", -1);
    }

    private static final Object UNKNOWN = new Object();

    /**
     * Follows a function that only stores literals in its argument list and appends text depending
     * on which keys an object has. Anything else stops the attempt.
     */
    private String build(JsNode function) {
        JsNode params = function.kid(0);
        if (params.kids.size() != 1 || !params.kid(0).is("Spread") || !params.kid(0).kid(0).is("Id")) return null;
        String self = params.kid(0).kid(0).value;
        Map<String, Object> env = new java.util.HashMap<>();
        for (JsNode s : function.kid(1).kids) {
            if (s.is("Return") && !s.kids.isEmpty()) {
                Object v = value(s.kid(0), self, env);
                return v instanceof String && !((String) v).isEmpty() ? (String) v : null;
            }
            if (!statement(s, self, env)) return null;
        }
        return null;
    }

    private boolean statement(JsNode s, String self, Map<String, Object> env) {
        if (s.is("Block")) {
            for (JsNode k : s.kids) if (!statement(k, self, env)) return false;
            return true;
        }
        if (s.is("If")) {
            Object test = value(s.kid(0), self, env);
            if (!(test instanceof Boolean)) return false;
            if ((Boolean) test) return statement(s.kid(1), self, env);
            return s.kids.size() < 3 || statement(s.kid(2), self, env);
        }
        return s.is("ExprStmt") && value(s.kid(0), self, env) != UNKNOWN;
    }

    private static String key(Object v) {
        if (v instanceof Double) {
            double d = (Double) v;
            return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d);
        }
        return v instanceof String ? (String) v : null;
    }

    private Object value(JsNode e, String self, Map<String, Object> env) {
        switch (e.type) {
            case "Str":
                return e.value;
            case "Num":
                Double n = number(e, null, 0, 0);
                return n == null ? UNKNOWN : n;
            case "Word":
                if (e.value.equals("true") || e.value.equals("false")) return Boolean.valueOf(e.value);
                return null;
            case "Id":
                return e.value.equals("NaN") || e.value.equals("undefined") ? null : UNKNOWN;
            case "Unary": {
                Object a = value(e.kid(0), self, env);
                if (e.value.equals("void")) return null;
                if (e.value.equals("-") && a instanceof Double) return -(Double) a;
                if (e.value.equals("!") && a instanceof Double) return (Double) a == 0;
                return UNKNOWN;
            }
            case "Object": {
                Map<String, Object> object = new java.util.HashMap<>();
                for (JsNode p : e.kids) {
                    if (!p.is("Prop") || p.kids.size() < 2) return UNKNOWN;
                    JsNode k = p.kid(0);
                    String name = k.is("Key") || (k.is("Str") && !p.flag) ? k.value : key(value(k, self, env));
                    if (name == null) return UNKNOWN;
                    object.put(name, value(p.kid(1), self, env));
                }
                return object;
            }
            case "Member": {
                if (!e.kid(0).is("Id") || !e.kid(0).value.equals(self)) return UNKNOWN;
                String name = e.kid(1).is("Key") ? e.kid(1).value : key(value(e.kid(1), self, env));
                return name == null ? UNKNOWN : env.get(name);
            }
            case "Assign": {
                JsNode target = e.kid(0);
                if (!target.is("Member") || !target.kid(0).is("Id") || !target.kid(0).value.equals(self)) {
                    return UNKNOWN;
                }
                String name = target.kid(1).is("Key") ? target.kid(1).value
                        : key(value(target.kid(1), self, env));
                Object v = value(e.kid(1), self, env);
                if (name == null || v == UNKNOWN) return UNKNOWN;
                if (e.value.equals("+=")) {
                    Object old = env.get(name);
                    if (!(old instanceof String) || !(v instanceof String)) return UNKNOWN;
                    v = (String) old + v;
                } else if (!e.value.equals("=")) {
                    return UNKNOWN;
                }
                env.put(name, v);
                return v;
            }
            case "Binary": {
                Object a = value(e.kid(0), self, env);
                Object b = value(e.kid(1), self, env);
                if (e.value.equals("in") && a instanceof String && b instanceof Map) {
                    return ((Map<?, ?>) b).containsKey(a);
                }
                if (!(a instanceof Double) || !(b instanceof Double)) return UNKNOWN;
                double x = (Double) a;
                double y = (Double) b;
                if (e.value.equals("+")) return x + y;
                if (e.value.equals("-")) return x - y;
                if (e.value.equals(">")) return x > y;
                return e.value.equals("<") ? (Object) (x < y) : UNKNOWN;
            }
            case "Cond": {
                Object test = value(e.kid(0), self, env);
                if (!(test instanceof Boolean)) return UNKNOWN;
                return value(e.kid((Boolean) test ? 1 : 2), self, env);
            }
            case "Call":
                // The helper that receives the assignments does nothing itself.
                for (int i = 1; i < e.kids.size(); i++) {
                    if (value(e.kid(i), self, env) == UNKNOWN) return UNKNOWN;
                }
                return null;
            default:
                return UNKNOWN;
        }
    }

    // ---- text with its own alphabet

    private static String alphabet(JsNode n) {
        if (n.is("Str") && n.value.length() >= 91 && n.value.length() <= 93
                && n.value.chars().distinct().count() >= 91) {
            return n.value;
        }
        for (JsNode k : n.kids) {
            String found = alphabet(k);
            if (found != null) return found;
        }
        return null;
    }

    /** basE91 with the given alphabet, read as UTF-8. */
    static String decode91(String text, String alphabet) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int pending = -1;
        int bits = 0;
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            int p = alphabet.indexOf(text.charAt(i));
            if (p < 0) continue;
            if (pending < 0) {
                pending = p;
                continue;
            }
            pending += p * 91;
            bits |= pending << count;
            count += (pending & 8191) > 88 ? 13 : 14;
            do {
                out.write(bits & 255);
                bits >>= 8;
                count -= 8;
            } while (count > 7);
            pending = -1;
        }
        if (pending > -1) out.write((bits | pending << count) & 255);
        return new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /** The decoder a lookup function falls back to: args[k] = decoder, directly in its body. */
    private void defaults(JsNode n, Map<Binding, String> alphabets, List<String> out) {
        if (isFunction(n)) return;
        if (n.is("Assign") && n.kid(0).is("Member") && n.kid(1).is("Id")) {
            Binding b = scopes.refs.get(n.kid(1));
            if (b != null && alphabets.containsKey(b)) out.add(alphabets.get(b));
        }
        for (JsNode k : n.kids) defaults(k, alphabets, out);
    }

    /** The variable a function value ends up in, looking through wrapper calls. */
    private Binding holder(JsNode f) {
        if (f.is("FunctionDecl")) return scopes.decls.get(f);
        JsNode child = f;
        JsNode p = scopes.parents.get(child);
        while (p != null && p.is("Call") && p.kid(0) != child) {
            child = p;
            p = scopes.parents.get(p);
        }
        if (p == null) return null;
        if (p.is("Declarator")) return scopes.decls.get(p);
        return p.is("Assign") && p.kid(0).is("Id") ? scopes.refs.get(p.kid(0)) : null;
    }

    private void inlineStrings() {
        if (words == null) return;
        Map<Binding, String> alphabets = new IdentityHashMap<>();
        for (Binding b : scopes.all) {
            if (!b.decl.is("FunctionDecl")) continue;
            String a = alphabet(b.decl);
            if (a != null) alphabets.put(b, a);
        }
        // The table of packed strings: the one large array made of texts.
        JsNode table = null;
        List<JsNode> arrays = new ArrayList<>();
        collect(program, "Array", arrays);
        for (JsNode a : arrays) {
            if (table != null && a.kids.size() <= table.kids.size()) continue;
            boolean text = a.kids.size() >= 16;
            for (JsNode k : a.kids) text &= k.is("Str");
            if (text) table = a;
        }
        if (table == null) return;
        List<JsNode> functions = new ArrayList<>();
        collect(program, "FunctionExpr", functions);
        collect(program, "Arrow", functions);
        collect(program, "FunctionDecl", functions);
        Map<Binding, String> lookups = new IdentityHashMap<>();
        for (JsNode f : functions) {
            List<String> found = new ArrayList<>();
            defaults(f.kid(1), alphabets, found);
            if (found.size() != 1) continue;
            Binding holder = holder(f);
            if (holder != null) lookups.put(holder, found.get(0));
        }
        List<JsNode> calls = new ArrayList<>();
        collect(program, "Call", calls);
        for (JsNode call : calls) {
            JsNode callee = call.kid(0);
            JsNode arg = call.kids.size() == 2 ? call.kid(1) : null;
            // lookup.call(void 0, n) and lookup.apply(void 0, [n])
            if (callee.is("Member") && call.kids.size() == 3 && callee.kid(1).value != null) {
                String how = callee.kid(1).value;
                arg = call.kid(2);
                if (how.equals("apply") && arg.is("Array") && arg.kids.size() == 1) arg = arg.kid(0);
                else if (!how.equals("call")) continue;
                callee = callee.kid(0);
            }
            if (arg == null || !callee.is("Id")) continue;
            Binding b = scopes.refs.get(callee);
            String a = b == null ? null : lookups.get(b);
            if (a == null) continue;
            Double n = number(arg, null, 0, 0);
            if (n == null || n < 0 || n >= table.kids.size() || n != Math.rint(n)) continue;
            call.become(JsNode.str(decode91(table.kid(n.intValue()).value, a)));
            strings++;
        }
    }

    // ---- tidying

    /** A function that only hands out global objects by number. */
    private void inlineGlobals() {
        Map<Binding, Map<Double, String>> resolvers = new IdentityHashMap<>();
        for (Binding b : scopes.all) {
            if (!b.decl.is("FunctionDecl")) continue;
            List<JsNode> switches = new ArrayList<>();
            collect(b.decl, "Switch", switches);
            if (switches.size() != 1) continue;
            Map<Double, String> names = new java.util.HashMap<>();
            JsNode sw = switches.get(0);
            for (int i = 1; i < sw.kids.size(); i++) {
                JsNode c = sw.kid(i);
                if (c.kids.size() < 2 || c.kid(0).is("Empty")) continue;
                Double label = number(c.kid(0), null, 0, 0);
                JsNode r = c.kid(1);
                if (label == null) continue;
                JsNode read = null;
                if (r.is("Return") && !r.kids.isEmpty()) {
                    read = r.kid(0);
                } else if (r.is("ExprStmt") && r.kid(0).is("Assign") && r.kid(0).kid(1).is("Binary")
                        && r.kid(0).kid(1).value.equals("||")) {
                    read = r.kid(0).kid(1).kid(1);
                }
                if (read != null && read.is("Member") && read.kid(1).is("Str")
                        && JsRenamer.valid(read.kid(1).value)) {
                    names.put(label, read.kid(1).value);
                }
            }
            if (names.size() >= 4) resolvers.put(b, names);
        }
        List<JsNode> calls = new ArrayList<>();
        collect(program, "Call", calls);
        for (JsNode call : calls) {
            if (call.kids.size() != 2 || !call.kid(0).is("Id")) continue;
            Map<Double, String> names = resolvers.get(scopes.refs.get(call.kid(0)));
            if (names == null) continue;
            Double n = number(call.kid(1), null, 0, 0);
            String name = n == null ? null : names.get(n);
            if (name != null) call.become(JsNode.id(name));
        }
    }

    /** Joins split text and writes obj["name"] as obj.name. */
    private void tidy(JsNode n) {
        for (JsNode k : n.kids) tidy(k);
        if (n.is("Binary") && n.value.equals("+") && n.kid(1).is("Str")) {
            JsNode left = n.kid(0);
            if (left.is("Str")) {
                n.become(JsNode.str(left.value + n.kid(1).value));
            } else if (left.is("Binary") && left.value.equals("+") && left.kid(1).is("Str")) {
                JsNode joined = JsNode.str(left.kid(1).value + n.kid(1).value);
                n.kids.set(0, left.kid(0));
                n.kids.set(1, joined);
            }
        } else if (n.is("Member") && n.flag && n.kid(1).is("Str") && JsRenamer.valid(n.kid(1).value)) {
            n.flag = false;
            n.kids.set(1, new JsNode("Key", n.kid(1).value));
        }
    }

    /** Drops the little index functions that nothing calls any more. */
    private void removeUnusedHelpers() {
        java.util.Set<JsNode> dead = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (Binding b : scopes.all) {
            if (!b.refs.isEmpty() || b.writes > 0 || b.declarations > 1 || b.param) continue;
            JsNode f = b.decl;
            if (f.is("Declarator") && f.kids.size() > 1) {
                f = f.kid(1);
                if (f.is("Call") && f.kids.size() > 1) f = f.kid(1);
            }
            if (!isFunction(f)) continue;
            JsNode body = onlyReturn(f);
            if (body != null && body.is("Member") && body.flag && body.kid(1).is("Cond")) dead.add(b.decl);
        }
        prune(program, dead);
    }

    private static void prune(JsNode n, java.util.Set<JsNode> dead) {
        for (JsNode k : n.kids) prune(k, dead);
        if (n.is("Var")) n.kids.removeIf(dead::contains);
        // Only statement lists: elsewhere a child's position has a meaning.
        if (n.is("Program") || n.is("Block") || n.is("Case")) {
            n.kids.removeIf(k -> dead.contains(k) || k.is("Var") && k.kids.isEmpty());
        }
    }

    /** Replaces a long junk prefix that nearly every name carries. */
    static String shortenNames(String source, String code) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?:^|[^\\p{L}\\p{N}_$])([\\p{L}]{8,60}?)([A-Za-z]{1,6})(?=[^\\p{L}\\p{N}_$])")
                .matcher(source.length() > 4000 ? source.substring(0, 4000) : source);
        Map<String, Integer> seen = new java.util.HashMap<>();
        while (m.find()) {
            String prefix = m.group(1);
            if (prefix.chars().anyMatch(c -> c > 127)) seen.merge(prefix, 1, Integer::sum);
        }
        String junk = null;
        for (Map.Entry<String, Integer> e : seen.entrySet()) {
            if (e.getValue() >= 10 && (junk == null || e.getValue() > seen.get(junk))) junk = e.getKey();
        }
        return junk == null || source.contains("h_") ? code : code.replace(junk, "h_");
    }
}
