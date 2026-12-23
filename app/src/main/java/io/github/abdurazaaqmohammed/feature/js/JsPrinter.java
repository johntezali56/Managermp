package io.github.abdurazaaqmohammed.feature.js;

/** Writes a parsed tree back out as indented JavaScript, adding brackets only where needed. */
final class JsPrinter {
    private final StringBuilder out = new StringBuilder();
    private int indent;

    static String print(JsNode program) {
        JsPrinter p = new JsPrinter();
        for (JsNode s : program.kids) p.line(s);
        return p.out.toString();
    }

    private void line(JsNode s) {
        if (s.is("Empty")) return;
        pad();
        statement(s);
        out.append('\n');
    }

    private void pad() {
        for (int i = 0; i < indent; i++) out.append("    ");
    }

    private void block(JsNode b) {
        if (b.kids.isEmpty()) {
            out.append("{}");
            return;
        }
        out.append("{\n");
        indent++;
        for (JsNode s : b.kids) line(s);
        indent--;
        pad();
        out.append('}');
    }

    private void body(JsNode s) {
        out.append(' ');
        if (s.is("Block")) {
            block(s);
            return;
        }
        JsNode wrapped = new JsNode("Block");
        if (!s.is("Empty")) wrapped.add(s);
        block(wrapped);
    }

    private void statement(JsNode s) {
        switch (s.type) {
            case "Block":
                block(s);
                break;
            case "Empty":
                out.append(';');
                break;
            case "ExprStmt": {
                int start = out.length();
                expr(s.kid(0), 1);
                String text = out.substring(start);
                if (text.startsWith("{") || text.startsWith("function") || text.startsWith("class")
                        || text.startsWith("let[") || text.startsWith("async function")) {
                    out.insert(start, '(').append(')');
                }
                // A leading bracket must not join the line above.
                if (out.charAt(start) == '(' || out.charAt(start) == '[') out.insert(start, ';');
                out.append(';');
                break;
            }
            case "Var":
                declaration(s);
                out.append(';');
                break;
            case "FunctionDecl":
                functionHead(s);
                break;
            case "Class":
                classNode(s);
                break;
            case "Return":
                out.append("return");
                if (!s.kids.isEmpty()) {
                    out.append(' ');
                    expr(s.kid(0), 1);
                }
                out.append(';');
                break;
            case "Throw":
                out.append("throw ");
                expr(s.kid(0), 1);
                out.append(';');
                break;
            case "Break":
            case "Continue":
                out.append(s.type.toLowerCase(java.util.Locale.ROOT));
                if (s.value != null) out.append(' ').append(s.value);
                out.append(';');
                break;
            case "Debugger":
                out.append("debugger;");
                break;
            case "Label":
                out.append(s.value).append(": ");
                statement(s.kid(0));
                break;
            case "If":
                out.append("if (");
                expr(s.kid(0), 1);
                out.append(')');
                body(s.kid(1));
                if (s.kids.size() > 2) {
                    out.append(" else");
                    if (s.kid(2).is("If")) {
                        out.append(' ');
                        statement(s.kid(2));
                    } else {
                        body(s.kid(2));
                    }
                }
                break;
            case "While":
                out.append("while (");
                expr(s.kid(0), 1);
                out.append(')');
                body(s.kid(1));
                break;
            case "DoWhile":
                out.append("do");
                body(s.kid(0));
                out.append(" while (");
                expr(s.kid(1), 1);
                out.append(");");
                break;
            case "For":
                out.append("for (");
                forPart(s.kid(0));
                out.append("; ");
                forPart(s.kid(1));
                out.append("; ");
                forPart(s.kid(2));
                out.append(')');
                body(s.kid(3));
                break;
            case "ForEach":
                out.append(s.flag ? "for await (" : "for (");
                forPart(s.kid(0));
                out.append(' ').append(s.value).append(' ');
                expr(s.kid(1), 2);
                out.append(')');
                body(s.kid(2));
                break;
            case "Try":
                out.append("try ");
                block(s.kid(0));
                if (!s.kid(2).is("Empty")) {
                    out.append(" catch ");
                    if (!s.kid(1).is("Empty")) {
                        out.append('(');
                        expr(s.kid(1), 2);
                        out.append(") ");
                    }
                    block(s.kid(2));
                }
                if (!s.kid(3).is("Empty")) {
                    out.append(" finally ");
                    block(s.kid(3));
                }
                break;
            case "Switch":
                out.append("switch (");
                expr(s.kid(0), 1);
                out.append(") {\n");
                indent++;
                for (int i = 1; i < s.kids.size(); i++) {
                    JsNode c = s.kid(i);
                    pad();
                    if (c.kid(0).is("Empty")) out.append("default:");
                    else {
                        out.append("case ");
                        expr(c.kid(0), 1);
                        out.append(':');
                    }
                    out.append('\n');
                    indent++;
                    for (int j = 1; j < c.kids.size(); j++) line(c.kid(j));
                    indent--;
                }
                indent--;
                pad();
                out.append('}');
                break;
            case "Import":
                importStatement(s);
                break;
            case "Export":
                out.append(s.value.equals("default") ? "export default " : "export ");
                JsNode value = s.kid(0);
                if (value.is("FunctionDecl") || value.is("Class") || value.is("Var")) statement(value);
                else {
                    expr(value, 2);
                    out.append(';');
                }
                break;
            case "ExportRaw":
                out.append(s.value);
                break;
            default:
                throw new IllegalStateException("Cannot print " + s.type);
        }
    }

    private void forPart(JsNode n) {
        if (n.is("Var")) declaration(n);
        else if (!n.is("Empty")) expr(n, 1);
    }

    private void declaration(JsNode s) {
        out.append(s.value).append(' ');
        for (int i = 0; i < s.kids.size(); i++) {
            if (i > 0) out.append(", ");
            JsNode d = s.kid(i);
            expr(d.kid(0), 2);
            if (d.kids.size() > 1) {
                out.append(" = ");
                expr(d.kid(1), 2);
            }
        }
    }

    private void importStatement(JsNode s) {
        out.append("import ");
        int specs = s.kids.size() - 1;
        boolean braces = false;
        for (int i = 0; i < specs; i++) {
            JsNode spec = s.kid(i);
            if (i > 0) out.append(", ");
            if (spec.value.equals("default")) out.append(spec.kid(0).value);
            else if (spec.value.equals("*")) out.append("* as ").append(spec.kid(0).value);
            else {
                if (!braces) out.append("{ ");
                braces = true;
                out.append(spec.value);
                if (!spec.value.equals(spec.kid(0).value)) out.append(" as ").append(spec.kid(0).value);
            }
        }
        if (braces) out.append(" }");
        if (specs > 0) out.append(" from ");
        expr(s.kid(specs), 2);
        out.append(';');
    }

    private void params(JsNode p) {
        out.append('(');
        for (int i = 0; i < p.kids.size(); i++) {
            if (i > 0) out.append(", ");
            expr(p.kid(i), 2);
        }
        out.append(')');
    }

    private void functionHead(JsNode f) {
        if (f.flag) out.append("async ");
        out.append("function");
        if (f.flag2) out.append('*');
        out.append(' ');
        if (f.value != null) out.append(f.value);
        params(f.kid(0));
        out.append(' ');
        block(f.kid(1));
    }

    private void classNode(JsNode c) {
        out.append("class");
        if (c.value != null) out.append(' ').append(c.value);
        if (!c.kid(0).is("Empty")) {
            out.append(" extends ");
            expr(c.kid(0), 18);
        }
        out.append(" {\n");
        indent++;
        for (int i = 1; i < c.kids.size(); i++) {
            pad();
            JsNode m = c.kid(i);
            if (m.is("StaticBlock")) {
                out.append("static ");
                block(m.kid(0));
            } else {
                if (m.flag2) out.append("static ");
                property(m, true);
            }
            out.append('\n');
        }
        indent--;
        pad();
        out.append('}');
    }

    private void key(JsNode p) {
        JsNode k = p.kid(0);
        if (p.flag) {
            out.append('[');
            expr(k, 2);
            out.append(']');
        } else if (k.is("Str") && isName(k.value) && !k.value.equals("__proto__")) {
            out.append(k.value);
        } else {
            expr(k, 19);
        }
    }

    private void property(JsNode p, boolean inClass) {
        if (p.is("Spread")) {
            expr(p, 2);
            return;
        }
        String kind = p.value;
        if (kind.equals("shorthand")) {
            JsNode v = p.kid(1);
            boolean same = v.is("Id") && v.value.equals(p.kid(0).value)
                    || v.is("Assign") && v.kid(0).value.equals(p.kid(0).value);
            if (!same) {
                key(p);
                out.append(": ");
            }
            expr(v, 2);
            return;
        }
        if (kind.equals("method") || kind.equals("get") || kind.equals("set")) {
            JsNode f = p.kid(1);
            if (!kind.equals("method")) out.append(kind).append(' ');
            if (f.flag) out.append("async ");
            if (f.flag2) out.append('*');
            key(p);
            params(f.kid(0));
            out.append(' ');
            block(f.kid(1));
            return;
        }
        key(p);
        if (p.kids.size() > 1) {
            out.append(inClass ? " = " : ": ");
            expr(p.kid(1), 2);
        }
        if (inClass) out.append(';');
    }

    static boolean isName(String s) {
        if (s.isEmpty() || !Character.isJavaIdentifierStart(s.charAt(0))) return false;
        for (int i = 1; i < s.length(); i++) {
            if (!Character.isJavaIdentifierPart(s.charAt(i)) || Character.isIdentifierIgnorable(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static int level(JsNode e) {
        switch (e.type) {
            case "Seq": return 1;
            case "Assign": case "Arrow": case "Yield": case "Spread": return 2;
            case "Cond": return 3;
            case "Binary": return JsParser.precedence(e.value);
            case "Unary": return 16;
            case "Update": return e.flag ? 16 : 17;
            case "Call": case "Member": case "New": case "Tagged": return 18;
            default: return 19;
        }
    }

    private void expr(JsNode e, int min) {
        boolean brackets = level(e) < min;
        if (brackets) out.append('(');
        write(e);
        if (brackets) out.append(')');
    }

    private void write(JsNode e) {
        switch (e.type) {
            case "Id": case "Num": case "Regex": case "Template": case "Word": case "Key": case "RawStr":
                out.append(e.value);
                break;
            case "Str":
                out.append(JsTools.quote(e.value, '\''));
                break;
            case "Empty":
                break;
            case "Seq":
                for (int i = 0; i < e.kids.size(); i++) {
                    if (i > 0) out.append(", ");
                    expr(e.kid(i), 2);
                }
                break;
            case "Assign":
                expr(e.kid(0), 3);
                out.append(' ').append(e.value).append(' ');
                expr(e.kid(1), 2);
                break;
            case "Cond":
                expr(e.kid(0), 4);
                out.append(" ? ");
                expr(e.kid(1), 2);
                out.append(" : ");
                expr(e.kid(2), 2);
                break;
            case "Binary": {
                int p = JsParser.precedence(e.value);
                boolean power = e.value.equals("**");
                side(e.value, e.kid(0), power ? 17 : p);
                out.append(' ').append(e.value).append(' ');
                side(e.value, e.kid(1), power ? p : p + 1);
                break;
            }
            case "Unary": {
                out.append(e.value);
                JsNode a = e.kid(0);
                if (Character.isLetter(e.value.charAt(0))) out.append(' ');
                else if ((e.value.equals("-") || e.value.equals("+")) && (a.is("Unary") || a.is("Update"))
                        && a.value.startsWith(e.value)) out.append(' ');
                expr(a, 16);
                break;
            }
            case "Update":
                if (e.flag) out.append(e.value);
                expr(e.kid(0), 17);
                if (!e.flag) out.append(e.value);
                break;
            case "Spread":
                out.append("...");
                expr(e.kid(0), 2);
                break;
            case "Yield":
                out.append(e.flag2 ? "yield*" : "yield");
                if (!e.kids.isEmpty()) {
                    out.append(' ');
                    expr(e.kid(0), 2);
                }
                break;
            case "Member": {
                JsNode object = e.kid(0);
                if (object.is("Num")) {
                    out.append('(').append(object.value).append(')');
                } else {
                    expr(object, 18);
                }
                if (e.flag) {
                    out.append(e.flag2 ? "?.[" : "[");
                    expr(e.kid(1), 1);
                    out.append(']');
                } else {
                    out.append(e.flag2 ? "?." : ".").append(e.kid(1).value);
                }
                break;
            }
            case "Call":
                expr(e.kid(0), 18);
                if (e.flag2) out.append("?.");
                arguments(e);
                break;
            case "New": {
                out.append("new ");
                boolean brackets = containsCall(e.kid(0));
                if (brackets) out.append('(');
                expr(e.kid(0), 18);
                if (brackets) out.append(')');
                arguments(e);
                break;
            }
            case "Tagged":
                expr(e.kid(0), 18);
                out.append(e.value);
                break;
            case "Array":
                out.append('[');
                for (int i = 0; i < e.kids.size(); i++) {
                    if (i > 0) out.append(", ");
                    expr(e.kid(i), 2);
                }
                if (!e.kids.isEmpty() && e.kid(e.kids.size() - 1).is("Empty")) out.append(',');
                out.append(']');
                break;
            case "Object":
                if (e.kids.isEmpty()) {
                    out.append("{}");
                    break;
                }
                out.append("{\n");
                indent++;
                for (int i = 0; i < e.kids.size(); i++) {
                    pad();
                    property(e.kid(i), false);
                    if (i < e.kids.size() - 1) out.append(',');
                    out.append('\n');
                }
                indent--;
                pad();
                out.append('}');
                break;
            case "FunctionExpr":
                if (e.value == null) {
                    if (e.flag) out.append("async ");
                    out.append(e.flag2 ? "function* " : "function ");
                    params(e.kid(0));
                    out.append(' ');
                    block(e.kid(1));
                } else {
                    functionHead(e);
                }
                break;
            case "Arrow":
                if (e.flag) out.append("async ");
                params(e.kid(0));
                out.append(" => ");
                if (e.kid(1).is("Block")) block(e.kid(1));
                else {
                    int start = out.length();
                    expr(e.kid(1), 2);
                    if (out.charAt(start) == '{') out.insert(start, '(').append(')');
                }
                break;
            case "Class":
                classNode(e);
                break;
            default:
                throw new IllegalStateException("Cannot print " + e.type);
        }
    }

    /** ?? cannot be mixed with || or && without brackets. */
    private void side(String op, JsNode child, int min) {
        boolean mixed = child.is("Binary") && (op.equals("??") && (child.value.equals("||") || child.value.equals("&&"))
                || child.value.equals("??") && (op.equals("||") || op.equals("&&")));
        expr(child, mixed ? 19 : min);
    }

    private static boolean containsCall(JsNode n) {
        return n.is("Call") || n.is("Member") && containsCall(n.kid(0));
    }

    private void arguments(JsNode call) {
        out.append('(');
        for (int i = 1; i < call.kids.size(); i++) {
            if (i > 1) out.append(", ");
            expr(call.kid(i), 2);
        }
        out.append(')');
    }
}
