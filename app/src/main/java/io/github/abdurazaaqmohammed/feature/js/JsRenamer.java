package io.github.abdurazaaqmohammed.feature.js;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.feature.js.JsScopes.Binding;

/**
 * Renames bindings without changing what the code does: a new name is only used where no other
 * binding or global with that name can be seen. Names may repeat in unrelated functions.
 */
public final class JsRenamer {
    private static final Pattern NAME = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]{0,40}");
    private static final Set<String> RESERVED = new HashSet<>(java.util.Arrays.asList(
            "arguments", "eval", "undefined", "NaN", "Infinity", "await", "yield", "let", "static",
            "enum", "implements", "interface", "package", "private", "protected", "public", "async",
            "of", "get", "set"));

    private final JsScopes scopes;
    /** name to the functions in which that name is already declared. */
    private final Map<String, List<JsNode>> declared = new HashMap<>();
    /** Globals, template and export text names: never reused anywhere. */
    private final Set<String> everywhere = new HashSet<>(JsTokenizer.KEYWORDS);
    private final Map<Binding, String> names = new IdentityHashMap<>();
    private final boolean unique;

    /**
     * @param changing bindings that are about to be renamed, so their old names do not count
     * @param unique   give every binding its own name in the whole file
     */
    JsRenamer(JsNode program, JsScopes scopes, Set<Binding> changing, boolean unique) {
        this.scopes = scopes;
        this.unique = unique;
        everywhere.addAll(RESERVED);
        free(program);
        for (Binding b : scopes.all) {
            if (!changing.contains(b)) claim(b, b.name);
        }
    }

    private void free(JsNode n) {
        if (n.value != null && (n.is("Id") && !scopes.refs.containsKey(n) && !scopes.decls.containsKey(n)
                || n.is("Class"))) {
            everywhere.add(n.value);
        }
        for (JsNode k : n.kids) free(k);
    }

    /** The function (or the file) that a binding lives in. */
    private JsNode region(Binding b) {
        JsNode n = b.decl;
        if (!n.is("FunctionExpr") || n.value == null) n = scopes.parents.get(n);
        while (n != null && !n.is("FunctionDecl") && !n.is("FunctionExpr") && !n.is("Arrow")) {
            n = scopes.parents.get(n);
        }
        return n;
    }

    private boolean inside(JsNode inner, JsNode outer) {
        if (outer == null) return true;
        for (JsNode n = inner; n != null; n = scopes.parents.get(n)) {
            if (n == outer) return true;
        }
        return false;
    }

    private boolean free(Binding b, String name) {
        if (everywhere.contains(name)) return false;
        List<JsNode> used = declared.get(name);
        if (used == null) return true;
        if (unique) return false;
        JsNode mine = region(b);
        for (JsNode other : used) {
            if (inside(mine, other) || inside(other, mine)) return false;
        }
        return true;
    }

    private void claim(Binding b, String name) {
        declared.computeIfAbsent(name, k -> new ArrayList<>()).add(region(b));
    }

    static boolean valid(String name) {
        return name != null && NAME.matcher(name).matches() && !JsTokenizer.KEYWORDS.contains(name)
                && !RESERVED.contains(name);
    }

    /** Gives b the wanted name, or the wanted name with a number if it is taken. */
    String assign(Binding b, String wanted) {
        String base = valid(wanted) ? wanted : "value";
        String name = base;
        for (int i = 2; !free(b, name); i++) name = base + i;
        claim(b, name);
        names.put(b, name);
        return name;
    }

    /** The name b will have. */
    String nameOf(Binding b) {
        String name = names.get(b);
        return name == null ? b.name : name;
    }

    void apply(JsNode n) {
        if (n.is("Id")) {
            Binding b = scopes.refs.get(n);
            if (b == null) b = scopes.decls.get(n);
            String name = b == null ? null : names.get(b);
            if (name != null) n.value = name;
        } else if (n.is("FunctionDecl") || n.is("FunctionExpr")) {
            Binding b = scopes.decls.get(n);
            String name = b == null ? null : names.get(b);
            if (name != null) n.value = name;
        }
        for (JsNode k : n.kids) apply(k);
    }

    /**
     * Applies a suggested old to new mapping, for example from an AI model. Entries that are not
     * local names, are not valid identifiers or would clash are numbered or skipped, so the result
     * behaves like the input. Returns the code with the comments of the input dropped.
     */
    public static Renamed rename(String code, Map<String, String> wanted) {
        JsNode program = JsParser.parse(code);
        JsScopes scopes = JsScopes.of(program);
        Map<Binding, String> targets = new LinkedHashMap<>();
        for (Binding b : scopes.all) {
            String to = wanted.get(b.name);
            if (renameable(scopes, b) && valid(to) && !to.equals(b.name)) targets.put(b, to);
        }
        JsRenamer renamer = new JsRenamer(program, scopes, targets.keySet(), false);
        // Names that stay claimed first, so a new name can never capture an old one.
        for (Map.Entry<Binding, String> e : targets.entrySet()) renamer.assign(e.getKey(), e.getValue());
        renamer.apply(program);
        return new Renamed(JsPrinter.print(program), targets.size());
    }

    public static final class Renamed {
        public final String code;
        public final int count;

        Renamed(String code, int count) {
            this.code = code;
            this.count = count;
        }
    }

    /** Local, not exported, not visible to other files or template text. */
    static boolean renameable(JsScopes scopes, Binding b) {
        if (b.pinned || b.decl.is("Spec")) return false;
        for (JsNode n = b.decl; n != null; n = scopes.parents.get(n)) {
            if (n.is("Export")) return false;
            if (n.is("Block")) return true;
        }
        return true;
    }
}
