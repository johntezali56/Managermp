package io.github.abdurazaaqmohammed.feature.js;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Works out which declaration every name in a parsed file refers to. */
final class JsScopes {
    static final class Binding {
        final String name;
        /** FunctionDecl, Declarator, Spec, or the Id of a parameter. */
        final JsNode decl;
        final List<JsNode> refs = new ArrayList<>();
        /** How often it is assigned after being declared. */
        int writes;
        /** Used inside a template literal, so it must keep its name. */
        boolean pinned;
        int declarations = 1;
        final boolean param;

        Binding(String name, JsNode decl, boolean param) {
            this.name = name;
            this.decl = decl;
            this.param = param;
        }
    }

    private static final class Scope {
        final Scope parent;
        final Map<String, Binding> names = new HashMap<>();

        Scope(Scope parent) {
            this.parent = parent;
        }

        Binding find(String name) {
            for (Scope s = this; s != null; s = s.parent) {
                Binding b = s.names.get(name);
                if (b != null) return b;
            }
            return null;
        }
    }

    final List<Binding> all = new ArrayList<>();
    final Map<JsNode, Binding> refs = new IdentityHashMap<>();
    final Map<JsNode, Binding> decls = new IdentityHashMap<>();
    final Map<JsNode, JsNode> parents = new IdentityHashMap<>();

    static JsScopes of(JsNode program) {
        JsScopes r = new JsScopes();
        Scope top = new Scope(null);
        r.parents(program);
        r.hoist(program, top);
        r.lexical(program.kids, 0, top);
        for (JsNode s : program.kids) r.visit(s, top);
        return r;
    }

    private void parents(JsNode n) {
        for (JsNode k : n.kids) {
            parents.put(k, n);
            parents(k);
        }
    }

    private void declare(Scope scope, String name, JsNode decl, boolean param) {
        Binding b = scope.names.get(name);
        if (b == null) {
            b = new Binding(name, decl, param);
            scope.names.put(name, b);
            all.add(b);
        } else {
            b.declarations++;
        }
        decls.put(decl, b);
    }

    private static boolean isFunction(JsNode n) {
        return n.is("FunctionDecl") || n.is("FunctionExpr") || n.is("Arrow");
    }

    /** Every var declaration below n belongs to the enclosing function. */
    private void hoist(JsNode n, Scope scope) {
        if (isFunction(n) || n.is("Class")) return;
        if (n.is("Var") && n.value.equals("var")) {
            for (JsNode d : n.kids) pattern(d.kid(0), scope, d, false);
        }
        for (JsNode k : n.kids) hoist(k, scope);
    }

    private void lexical(List<JsNode> statements, int from, Scope scope) {
        for (int i = from; i < statements.size(); i++) {
            JsNode s = statements.get(i);
            if (s.is("Export")) s = s.kid(0);
            if (s.is("Var") && !s.value.equals("var")) {
                for (JsNode d : s.kids) pattern(d.kid(0), scope, d, false);
            } else if (s.is("FunctionDecl") || (s.is("Class") && s.value != null)) {
                declare(scope, s.value, s, false);
            } else if (s.is("Import")) {
                for (JsNode spec : s.kids) {
                    if (spec.is("Spec")) declare(scope, spec.kid(0).value, spec, false);
                }
            }
        }
    }

    private void pattern(JsNode p, Scope scope, JsNode decl, boolean param) {
        if (p.is("Id")) {
            declare(scope, p.value, param ? p : decl, param);
            Binding b = scope.names.get(p.value);
            refs.put(p, b);
            decls.put(p, b);
        } else if (p.is("Assign")) {
            pattern(p.kid(0), scope, p, param);
        } else if (p.is("Spread")) {
            pattern(p.kid(0), scope, p, param);
        } else if (p.is("Prop")) {
            pattern(p.kid(1), scope, p, param);
        } else {
            for (JsNode k : p.kids) pattern(k, scope, k, param);
        }
    }

    private void write(JsNode target, Scope scope) {
        if (target.is("Id")) {
            Binding b = scope.find(target.value);
            if (b != null) b.writes++;
        } else if (target.is("Array") || target.is("Object") || target.is("Spread")) {
            for (JsNode k : target.kids) write(k, scope);
        } else if (target.is("Prop")) {
            write(target.kid(1), scope);
        } else if (target.is("Assign")) {
            write(target.kid(0), scope);
        }
    }

    private void visit(JsNode n, Scope scope) {
        switch (n.type) {
            case "Id": {
                Binding b = scope.find(n.value);
                if (b != null) {
                    refs.put(n, b);
                    // The declaring occurrence is not a use.
                    if (decls.get(n) != b) b.refs.add(n);
                }
                return;
            }
            case "Template":
                for (JsNode used : n.kids) {
                    Binding b = scope.find(used.value);
                    if (b != null) {
                        b.pinned = true;
                        b.refs.add(used);
                    }
                }
                return;
            case "ExportRaw":
                for (Binding b : scope.names.values()) {
                    if (n.value.contains(b.name)) {
                        b.pinned = true;
                        b.refs.add(n);
                    }
                }
                return;
            case "FunctionDecl":
            case "FunctionExpr":
            case "Arrow": {
                Scope inner = new Scope(scope);
                if (n.is("FunctionExpr") && n.value != null) declare(inner, n.value, n, false);
                JsNode params = n.kid(0);
                JsNode body = n.kid(1);
                for (JsNode p : params.kids) pattern(p, inner, p, true);
                hoist(body, inner);
                if (body.is("Block")) lexical(body.kids, 0, inner);
                for (JsNode p : params.kids) visit(p, inner);
                if (body.is("Block")) {
                    for (JsNode s : body.kids) visit(s, inner);
                } else {
                    visit(body, inner);
                }
                return;
            }
            case "Block": {
                Scope inner = new Scope(scope);
                lexical(n.kids, 0, inner);
                for (JsNode k : n.kids) visit(k, inner);
                return;
            }
            case "Switch": {
                visit(n.kid(0), scope);
                Scope inner = new Scope(scope);
                for (int i = 1; i < n.kids.size(); i++) lexical(n.kid(i).kids, 1, inner);
                for (int i = 1; i < n.kids.size(); i++) {
                    for (JsNode k : n.kid(i).kids) visit(k, inner);
                }
                return;
            }
            case "For":
            case "ForEach": {
                Scope inner = new Scope(scope);
                JsNode init = n.kid(0);
                if (init.is("Var") && !init.value.equals("var")) {
                    for (JsNode d : init.kids) pattern(d.kid(0), inner, d, false);
                }
                if (n.is("ForEach") && !init.is("Var")) write(init, inner);
                if (n.is("ForEach") && init.is("Var")) {
                    for (JsNode d : init.kids) write(d.kid(0), inner);
                }
                for (JsNode k : n.kids) visit(k, inner);
                return;
            }
            case "Try": {
                visit(n.kid(0), scope);
                Scope inner = new Scope(scope);
                if (!n.kid(1).is("Empty")) pattern(n.kid(1), inner, n.kid(1), true);
                visit(n.kid(2), inner);
                visit(n.kid(3), scope);
                return;
            }
            case "Assign":
                write(n.kid(0), scope);
                break;
            case "Update":
                write(n.kid(0), scope);
                break;
            default:
                break;
        }
        for (JsNode k : n.kids) visit(k, scope);
    }
}
