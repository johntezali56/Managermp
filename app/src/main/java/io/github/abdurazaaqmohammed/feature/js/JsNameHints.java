package io.github.abdurazaaqmohammed.feature.js;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.feature.js.JsScopes.Binding;

/** Guesses what a variable or parameter is for from how the code around it uses it. */
final class JsNameHints {
    private static final Pattern QUERY_KEY = Pattern.compile("[?&]([A-Za-z][A-Za-z0-9_-]{0,20})=$");

    private final JsScopes scopes;
    /** Current name of a binding (it may already have been renamed). */
    private final Function<Binding, String> nameOf;
    private final Map<Binding, String> params = new IdentityHashMap<>();

    JsNameHints(JsScopes scopes, Function<Binding, String> nameOf) {
        this.scopes = scopes;
        this.nameOf = nameOf;
        // Twice, so a hint can travel through two levels of forwarding calls.
        for (int pass = 0; pass < 3; pass++) {
            for (Binding b : scopes.all) {
                if (b.param && !params.containsKey(b)) {
                    String hint = fromUses(b);
                    if (hint != null) params.put(b, hint);
                }
            }
        }
    }

    /** A name for b, or null when nothing in the code says what it is. */
    String hint(Binding b) {
        JsNode d = b.decl;
        if (b.param) {
            JsNode p = scopes.parents.get(d);
            if (p != null && p.is("Try")) return "error";
            String hint = params.get(b);
            if (hint != null) return hint;
            return b.refs.isEmpty() ? "unused" : "arg";
        }
        if (!d.is("Declarator")) return null;
        String loop = loopItem(d);
        if (loop != null) return loop;
        if (d.kids.size() > 1) return value(d.kid(1), 0);
        return laterValue(b);
    }

    // ---- variables

    private String loopItem(JsNode declarator) {
        JsNode var = scopes.parents.get(declarator);
        JsNode loop = var == null ? null : scopes.parents.get(var);
        if (loop == null || !loop.is("ForEach") || loop.kid(0) != var || !loop.value.equals("of")) return null;
        JsNode source = loop.kid(1);
        String name = source.is("Id") ? current(source) : source.is("Member") ? property(source) : null;
        if (name == null) return "item";
        if (name.endsWith("ies") && name.length() > 3) return name.substring(0, name.length() - 3) + "y";
        if (name.endsWith("s") && name.length() > 2 && !name.endsWith("ss")) return name.substring(0, name.length() - 1);
        return "item";
    }

    /** For "let x;", looks at where it is assigned. */
    private String laterValue(Binding b) {
        for (JsNode use : b.refs) {
            JsNode assign = scopes.parents.get(use);
            if (assign == null || !assign.is("Assign") || assign.kid(0) != use) continue;
            for (JsNode n = assign; n != null; n = scopes.parents.get(n)) {
                JsNode up = scopes.parents.get(n);
                if (up != null && up.is("Try") && up.kid(2) == n) return "lastError";
                if (n.is("FunctionDecl") || n.is("FunctionExpr") || n.is("Arrow")) break;
            }
            String hint = value(assign.kid(1), 0);
            if (hint != null) return hint;
        }
        return null;
    }

    private String current(JsNode id) {
        Binding b = scopes.refs.get(id);
        if (b == null) return id.value;
        String name = nameOf.apply(b);
        return name.startsWith("_0x") ? null : name.replaceAll("(?<=\\D)\\d+$", "");
    }

    private static String property(JsNode member) {
        JsNode key = member.kid(1);
        if (key.is("Key") || (member.flag && key.is("Str"))) return word(key.value);
        return null;
    }

    private static String word(String text) {
        StringBuilder out = new StringBuilder();
        boolean upper = false;
        for (char c : text.toCharArray()) {
            if (c > 127 || !Character.isLetterOrDigit(c)) {
                upper = out.length() > 0;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        if (out.length() < 2 || out.length() > 24 || !Character.isLetter(out.charAt(0))) return null;
        return out.toString();
    }

    /** Name for the result of an expression. */
    private String value(JsNode e, int depth) {
        if (e == null || depth > 6) return null;
        switch (e.type) {
            case "Unary":
                return e.value.equals("await") ? value(e.kid(0), depth + 1) : null;
            case "Call":
                return call(e, depth);
            case "New": {
                String type = e.kid(0).is("Id") ? e.kid(0).value : null;
                if (type == null) return null;
                return Character.toLowerCase(type.charAt(0)) + type.substring(1);
            }
            case "Member": {
                String name = property(e);
                if (name != null) return name.equals("length") ? "length" : name;
                return value(e.kid(0), depth + 1);
            }
            case "Binary": {
                if (e.value.equals("||") || e.value.equals("??")) {
                    String first = value(e.kid(0), depth + 1);
                    // map[key] || key: the fallback says more than the map's name.
                    if (e.kid(0).is("Member") && e.kid(0).flag && property(e.kid(0)) == null) {
                        first = value(e.kid(1), depth + 1);
                    }
                    return first != null ? first : value(e.kid(1), depth + 1);
                }
                return startsWithUrl(e) ? "url" : null;
            }
            case "Cond": {
                String then = value(e.kid(1), depth + 1);
                return then != null ? then : value(e.kid(2), depth + 1);
            }
            case "Id":
                return e.value.equals("undefined") ? null : current(e);
            case "Str":
                return e.value.startsWith("http") ? "url" : "text";
            case "Template":
                return "text";
            case "Num":
                return "number";
            case "Object":
                return "options";
            case "Array":
                if (!e.kids.isEmpty() && allFunctions(e.kids)) return "providers";
                return "list";
            case "FunctionExpr":
            case "Arrow":
                return "handler";
            default:
                return null;
        }
    }

    private static boolean allFunctions(List<JsNode> items) {
        for (JsNode k : items) {
            if (!k.is("Arrow") && !k.is("FunctionExpr")) return false;
        }
        return true;
    }

    private static boolean startsWithUrl(JsNode e) {
        while (e.is("Binary") && e.value.equals("+")) e = e.kid(0);
        return e.is("Str") && e.value.startsWith("http");
    }

    private String call(JsNode e, int depth) {
        JsNode f = e.kid(0);
        String name = f.is("Id") ? current(f) : f.is("Member") ? property(f) : null;
        if (name == null) return null;
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith("fetch") || lower.equals("axios") || lower.equals("request")) return "response";
        if (f.is("Member")) {
            JsNode target = f.kid(0);
            switch (name) {
                case "json":
                    return "data";
                case "text":
                    return "text";
                case "buffer":
                case "arrayBuffer":
                    return "buffer";
                case "catch":
                case "then":
                    return value(target, depth + 1);
                case "get":
                    if (target.is("Id") && target.value.equals("axios")) return "response";
                    if (e.kids.size() > 1 && e.kid(1).is("Str")) return word(e.kid(1).value);
                    break;
                case "post":
                    if (target.is("Id") && target.value.equals("axios")) return "response";
                    break;
                default:
                    break;
            }
        }
        Matcher verb = Pattern.compile("^(get|read|load|find|create|make|build|parse|fetch)([A-Z]\\w*)$").matcher(name);
        if (verb.matches()) {
            String rest = verb.group(2);
            return Character.toLowerCase(rest.charAt(0)) + rest.substring(1);
        }
        return name + "Result";
    }

    // ---- parameters

    private String fromUses(Binding b) {
        Set<String> members = new HashSet<>();
        String key = null;
        for (JsNode use : b.refs) {
            JsNode up = scopes.parents.get(use);
            if (up == null) continue;
            if (up.is("Member") && up.kid(0) == use) {
                String name = property(up);
                if (name != null) members.add(name);
            }
            // map[param]
            if (up.is("Member") && up.flag && up.kid(1) == use) key = "key";
            String hint = direct(use, up);
            if (hint != null) return hint;
        }
        if (members.contains("message") || members.contains("stack") || members.contains("code")) return "error";
        return key;
    }

    /** A hint from one use: a URL query key, an object key, or the parameter it is passed on to. */
    private String direct(JsNode use, JsNode up) {
        JsNode value = use;
        // encodeURIComponent(param || 'default')
        while (up != null && up.is("Binary") && (up.value.equals("||") || up.value.equals("??"))) {
            value = up;
            up = scopes.parents.get(up);
        }
        if (up == null) return null;
        if (up.is("Prop") && up.kids.size() > 1 && up.kid(1) == value && up.kid(0).is("Key")
                && !up.value.equals("shorthand")) {
            return word(up.kid(0).value);
        }
        if (!up.is("Call") || up.kid(0) == value) return null;
        JsNode callee = up.kid(0);
        if (callee.is("Id") && (callee.value.equals("encodeURIComponent") || callee.value.equals("encodeURI"))) {
            return queryKey(up);
        }
        if (!callee.is("Id")) return null;
        Binding target = scopes.refs.get(callee);
        if (target == null || !target.decl.is("FunctionDecl")) return null;
        JsNode targetParams = target.decl.kid(0);
        int index = up.kids.indexOf(value) - 1;
        if (index < 0 || index >= targetParams.kids.size()) return null;
        Binding other = scopes.decls.get(targetParams.kid(index));
        if (other == null) return null;
        String hint = params.get(other);
        if (hint != null) return hint;
        String name = nameOf.apply(other);
        return name.startsWith("_0x") ? null : name;
    }

    /** 'https://x?text=' + encodeURIComponent(p) says p is the text. */
    private String queryKey(JsNode encoded) {
        JsNode plus = scopes.parents.get(encoded);
        if (plus == null || !plus.is("Binary") || !plus.value.equals("+")) return null;
        JsNode before = plus.kid(1) == encoded ? plus.kid(0) : null;
        while (before != null && before.is("Binary") && before.value.equals("+")) before = before.kid(1);
        if (before == null || !before.is("Str")) return null;
        Matcher m = QUERY_KEY.matcher(before.value);
        return m.find() ? word(m.group(1)) : null;
    }
}
