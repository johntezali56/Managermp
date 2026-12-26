package io.github.johntezali56.feature.js;

import java.util.ArrayList;
import java.util.List;

import io.github.johntezali56.feature.js.JsTokenizer.Token;

/**
 * Recursive descent parser for the JavaScript the deobfuscator works on. It throws on anything it
 * does not understand, so a file is never rewritten from a partial reading. Comments are dropped.
 */
final class JsParser {
    static final class ParseException extends RuntimeException {
        ParseException(String m) { super(m); }

        /** Offset in the source where parsing stopped; -1 at the end of the file. */
        int offset = -1;
    }

    private static final int MAX_DEPTH = 600;
    private static final Token END = new Token(JsTokenizer.PUNCT, "<end>");
    private final List<Token> toks = new ArrayList<>();
    private int pos;
    private int depth;

    private JsParser(String source) {
        for (Token t : JsTokenizer.tokenize(source)) {
            if (t.type != JsTokenizer.COMMENT) toks.add(t);
        }
        END.nlBefore = true;
    }

    static JsNode parse(String source) {
        JsParser p = new JsParser(source);
        JsNode program = new JsNode("Program");
        try {
            while (p.peek() != END) program.add(p.statement());
        } catch (ParseException e) {
            // next() has already moved past a token that was rejected after being read.
            String m = e.getMessage();
            int at = m.startsWith("Unexpected ") || m.startsWith("Expected a ") ? p.pos - 1 : p.pos;
            if (!m.equals("Unexpected end of file") && at >= 0 && at < p.toks.size()) {
                e.offset = p.toks.get(at).start;
            }
            throw e;
        }
        return program;
    }

    // ---- token helpers
    private Token peek() { return peek(0); }

    private Token peek(int ahead) {
        return pos + ahead < toks.size() ? toks.get(pos + ahead) : END;
    }

    private Token next() {
        Token t = peek();
        if (t == END) throw new ParseException("Unexpected end of file");
        pos++;
        return t;
    }

    private boolean at(String s) { return peek().is(s); }

    private boolean eat(String s) {
        if (!at(s)) return false;
        pos++;
        return true;
    }

    private void expect(String s) {
        if (!eat(s)) throw new ParseException("Expected " + s + " but found " + peek().text);
    }

    private void semicolon() {
        if (eat(";") || at("}") || peek() == END || peek().nlBefore) return;
        throw new ParseException("Expected ; before " + peek().text);
    }

    private String name() {
        Token t = next();
        if (t.type != JsTokenizer.IDENT) throw new ParseException("Expected a name, found " + t.text);
        return t.text;
    }

    // ---- statements
    private JsNode block() {
        expect("{");
        JsNode b = new JsNode("Block");
        while (!eat("}")) b.add(statement());
        return b;
    }

    private JsNode statement() {
        if (++depth > MAX_DEPTH) throw new ParseException("Code is nested too deeply");
        try {
            return statementInner();
        } finally {
            depth--;
        }
    }

    private JsNode statementInner() {
        Token t = peek();
        if (t.is("{")) return block();
        if (eat(";")) return new JsNode("Empty");
        if (t.type != JsTokenizer.IDENT) return expressionStatement();
        Token after = peek(1);
        if (after.is(":") && !JsTokenizer.KEYWORDS.contains(t.text)) {
            pos += 2;
            return new JsNode("Label", t.text, statement());
        }
        switch (t.text) {
            case "var":
            case "const":
                return declarationStatement();
            case "let":
                if (after.type == JsTokenizer.IDENT || after.is("[") || after.is("{")) return declarationStatement();
                return expressionStatement();
            case "function":
                return function(false);
            case "async":
                if (after.is("function") && !after.nlBefore) {
                    pos++;
                    JsNode f = function(false);
                    f.flag = true;
                    return f;
                }
                return expressionStatement();
            case "class":
                return classNode();
            case "if": {
                pos++;
                JsNode n = new JsNode("If", null, parenthesised(), statement());
                if (eat("else")) n.add(statement());
                return n;
            }
            case "for":
                return forStatement();
            case "while":
                pos++;
                return new JsNode("While", null, parenthesised(), statement());
            case "do": {
                pos++;
                JsNode body = statement();
                expect("while");
                JsNode test = parenthesised();
                eat(";");
                return new JsNode("DoWhile", null, body, test);
            }
            case "return": {
                pos++;
                JsNode n = new JsNode("Return");
                if (!(at(";") || at("}") || peek() == END || peek().nlBefore)) n.add(expression(true));
                semicolon();
                return n;
            }
            case "break":
            case "continue": {
                pos++;
                JsNode n = new JsNode(t.text.equals("break") ? "Break" : "Continue");
                if (peek().type == JsTokenizer.IDENT && !peek().nlBefore) n.value = name();
                semicolon();
                return n;
            }
            case "throw": {
                pos++;
                JsNode n = new JsNode("Throw", null, expression(true));
                semicolon();
                return n;
            }
            case "try":
                return tryStatement();
            case "switch":
                return switchStatement();
            case "import":
                if (after.is("(") || after.is(".")) return expressionStatement();
                return importStatement();
            case "export":
                return exportStatement();
            case "debugger":
                pos++;
                semicolon();
                return new JsNode("Debugger");
            case "with":
                throw new ParseException("The with statement is not supported");
            default:
                return expressionStatement();
        }
    }

    private JsNode expressionStatement() {
        JsNode n = new JsNode("ExprStmt", null, expression(true));
        semicolon();
        return n;
    }

    private JsNode declarationStatement() {
        JsNode d = declaration(true);
        semicolon();
        return d;
    }

    private JsNode declaration(boolean allowIn) {
        JsNode d = new JsNode("Var", next().text);
        do {
            JsNode one = new JsNode("Declarator", null, pattern());
            if (eat("=")) one.add(assignment(allowIn));
            d.add(one);
        } while (eat(","));
        return d;
    }

    private JsNode pattern() {
        if (at("[") || at("{")) return primary();
        return JsNode.id(name());
    }

    private JsNode parenthesised() {
        expect("(");
        JsNode e = expression(true);
        expect(")");
        return e;
    }

    private JsNode forStatement() {
        pos++;
        boolean await = eat("await");
        expect("(");
        JsNode init = new JsNode("Empty");
        if (at("var") || at("const") || (at("let") && (peek(1).type == JsTokenizer.IDENT
                || peek(1).is("[") || peek(1).is("{")))) {
            init = declaration(false);
        } else if (!at(";")) {
            init = expression(false);
        }
        if (at("of") || at("in")) {
            String kind = next().text;
            JsNode right = kind.equals("of") ? assignment(true) : expression(true);
            expect(")");
            JsNode n = new JsNode("ForEach", kind, init, right, statement());
            n.flag = await;
            return n;
        }
        expect(";");
        JsNode test = at(";") ? new JsNode("Empty") : expression(true);
        expect(";");
        JsNode update = at(")") ? new JsNode("Empty") : expression(true);
        expect(")");
        return new JsNode("For", null, init, test, update, statement());
    }

    private JsNode tryStatement() {
        pos++;
        JsNode body = block();
        JsNode param = new JsNode("Empty");
        JsNode handler = new JsNode("Empty");
        JsNode last = new JsNode("Empty");
        if (eat("catch")) {
            if (eat("(")) {
                param = pattern();
                expect(")");
            }
            handler = block();
        }
        if (eat("finally")) last = block();
        return new JsNode("Try", null, body, param, handler, last);
    }

    private JsNode switchStatement() {
        pos++;
        JsNode n = new JsNode("Switch", null, parenthesised());
        expect("{");
        while (!eat("}")) {
            JsNode c = new JsNode("Case");
            if (eat("default")) c.add(new JsNode("Empty"));
            else {
                expect("case");
                c.add(expression(true));
            }
            expect(":");
            while (!(at("case") || at("default") || at("}"))) c.add(statement());
            n.add(c);
        }
        return n;
    }

    private JsNode moduleSource() {
        Token t = next();
        if (t.type != JsTokenizer.STRING) throw new ParseException("Expected a module name");
        return stringNode(t.text);
    }

    private JsNode importStatement() {
        pos++;
        JsNode n = new JsNode("Import");
        if (peek().type != JsTokenizer.STRING) {
            if (peek().type == JsTokenizer.IDENT) {
                n.add(new JsNode("Spec", "default", JsNode.id(name())));
                eat(",");
            }
            if (eat("*")) {
                expect("as");
                n.add(new JsNode("Spec", "*", JsNode.id(name())));
            } else if (eat("{")) {
                while (!eat("}")) {
                    String imported = next().text;
                    String local = eat("as") ? name() : imported;
                    n.add(new JsNode("Spec", imported, JsNode.id(local)));
                    eat(",");
                }
            }
            expect("from");
        }
        n.add(moduleSource());
        semicolon();
        return n;
    }

    private JsNode exportStatement() {
        pos++;
        if (eat("default")) {
            JsNode value;
            if (at("function") || at("class") || at("async")) value = statement();
            else {
                value = assignment(true);
                semicolon();
            }
            return new JsNode("Export", "default", value);
        }
        if (at("{") || at("*")) {
            // Re-exports keep their original text; the names inside are never renamed.
            StringBuilder raw = new StringBuilder("export");
            while (peek() != END && !at(";")) {
                Token t = next();
                raw.append(' ').append(t.text);
                if (t.is("}") && !at("from")) break;
                if (t.type == JsTokenizer.STRING) break;
            }
            eat(";");
            return new JsNode("ExportRaw", raw.append(';').toString());
        }
        return new JsNode("Export", "", statement());
    }

    // ---- functions and classes
    private JsNode function(boolean expression) {
        expect("function");
        boolean generator = eat("*");
        String id = null;
        if (peek().type == JsTokenizer.IDENT) id = name();
        JsNode f = new JsNode(expression ? "FunctionExpr" : "FunctionDecl", id, params(), block());
        f.flag2 = generator;
        return f;
    }

    private JsNode params() {
        expect("(");
        JsNode p = new JsNode("Params");
        while (!eat(")")) {
            if (eat("...")) p.add(new JsNode("Spread", null, pattern()));
            else {
                JsNode one = pattern();
                if (eat("=")) one = new JsNode("Assign", "=", one, assignment(true));
                p.add(one);
            }
            if (!at(")")) expect(",");
        }
        return p;
    }

    private JsNode classNode() {
        expect("class");
        JsNode c = new JsNode("Class");
        if (peek().type == JsTokenizer.IDENT && !at("extends")) c.value = name();
        c.add(eat("extends") ? unary() : new JsNode("Empty"));
        expect("{");
        while (!eat("}")) {
            if (eat(";")) continue;
            boolean isStatic = at("static") && !peek(1).is("(") && !peek(1).is("=");
            if (isStatic) pos++;
            if (isStatic && at("{")) {
                c.add(new JsNode("StaticBlock", null, block()));
                continue;
            }
            JsNode member = property(true);
            member.flag2 = isStatic;
            c.add(member);
        }
        return c;
    }

    /** One entry of an object literal or class body. */
    private JsNode property(boolean inClass) {
        if (eat("...")) return new JsNode("Spread", null, assignment(true));
        String kind = "init";
        boolean async = false;
        boolean generator = false;
        Token after = peek(1);
        boolean modifier = !(after.is("(") || after.is(":") || after.is(",") || after.is("}") || after.is("="));
        if (modifier && (at("get") || at("set"))) kind = next().text;
        else if (modifier && at("async")) {
            pos++;
            async = true;
        }
        if (eat("*")) generator = true;
        boolean computed = false;
        JsNode key;
        if (eat("[")) {
            computed = true;
            key = assignment(true);
            expect("]");
        } else if (eat("#")) {
            key = new JsNode("Key", "#" + name());
        } else {
            Token t = next();
            if (t.type == JsTokenizer.STRING) key = stringNode(t.text);
            else if (t.type == JsTokenizer.NUMBER) key = new JsNode("Num", t.text);
            else if (t.type == JsTokenizer.IDENT) key = new JsNode("Key", t.text);
            else throw new ParseException("Unexpected " + t.text + " in an object");
        }
        JsNode p = new JsNode("Prop", kind, key);
        p.flag = computed;
        if (at("(")) {
            JsNode f = new JsNode("FunctionExpr", null, params(), block());
            f.flag = async;
            f.flag2 = generator;
            if (kind.equals("init")) p.value = "method";
            p.add(f);
        } else if (inClass) {
            p.value = "field";
            if (eat("=")) p.add(assignment(true));
            semicolon();
        } else if (eat(":")) {
            p.add(assignment(true));
        } else {
            if (!key.is("Key")) throw new ParseException("Object entry without a value");
            p.value = "shorthand";
            JsNode value = JsNode.id(key.value);
            if (eat("=")) value = new JsNode("Assign", "=", value, assignment(true));
            p.add(value);
        }
        return p;
    }

    // ---- expressions
    private JsNode expression(boolean allowIn) {
        JsNode first = assignment(allowIn);
        if (!at(",")) return first;
        JsNode seq = new JsNode("Seq", null, first);
        while (eat(",")) seq.add(assignment(allowIn));
        return seq;
    }

    private boolean arrowAhead() {
        if (!at("(")) return false;
        int open = 0;
        for (int i = pos; i < toks.size(); i++) {
            Token t = toks.get(i);
            if (t.type != JsTokenizer.PUNCT) continue;
            if (t.text.equals("(")) open++;
            else if (t.text.equals(")") && --open == 0) {
                return i + 1 < toks.size() && toks.get(i + 1).is("=>");
            }
        }
        return false;
    }

    private JsNode arrowBody(JsNode params, boolean async, boolean allowIn) {
        expect("=>");
        JsNode arrow = new JsNode("Arrow", null, params, at("{") ? block() : assignment(allowIn));
        arrow.flag = async;
        return arrow;
    }

    private JsNode assignment(boolean allowIn) {
        if (++depth > MAX_DEPTH) throw new ParseException("Code is nested too deeply");
        try {
            return assignmentInner(allowIn);
        } finally {
            depth--;
        }
    }

    private JsNode assignmentInner(boolean allowIn) {
        boolean async = at("async") && !peek(1).nlBefore
                && (peek(1).type == JsTokenizer.IDENT && peek(2).is("=>") || peek(1).is("("));
        if (async) {
            int mark = pos++;
            if (peek().type == JsTokenizer.IDENT && !at("function")) {
                return arrowBody(new JsNode("Params", null, JsNode.id(name())), true, allowIn);
            }
            if (arrowAhead()) return arrowBody(params(), true, allowIn);
            pos = mark;
        }
        if (peek().type == JsTokenizer.IDENT && peek(1).is("=>")) {
            return arrowBody(new JsNode("Params", null, JsNode.id(name())), false, allowIn);
        }
        if (arrowAhead()) return arrowBody(params(), false, allowIn);
        if (eat("yield")) {
            JsNode y = new JsNode("Yield");
            y.flag2 = eat("*");
            if (!(at(")") || at("]") || at("}") || at(",") || at(";") || at(":") || peek().nlBefore)) {
                y.add(assignment(allowIn));
            }
            return y;
        }
        JsNode left = conditional(allowIn);
        String op = assignOperator();
        if (op != null) return new JsNode("Assign", op, left, assignment(allowIn));
        return left;
    }

    private String assignOperator() {
        Token t = peek();
        if (t.type != JsTokenizer.PUNCT) return null;
        switch (t.text) {
            case "=": case "+=": case "-=": case "*=": case "/=": case "%=": case "**=": case "<<=":
            case ">>=": case ">>>=": case "&=": case "|=": case "^=": case "&&=": case "||=": case "??=":
                pos++;
                return t.text;
            default:
                return null;
        }
    }

    private JsNode conditional(boolean allowIn) {
        JsNode test = binary(0, allowIn);
        if (!eat("?")) return test;
        JsNode yes = assignment(true);
        expect(":");
        return new JsNode("Cond", null, test, yes, assignment(allowIn));
    }

    static int precedence(String op) {
        switch (op) {
            case "??": return 4;
            case "||": return 5;
            case "&&": return 6;
            case "|": return 7;
            case "^": return 8;
            case "&": return 9;
            case "==": case "!=": case "===": case "!==": return 10;
            case "<": case ">": case "<=": case ">=": case "instanceof": case "in": return 11;
            case "<<": case ">>": case ">>>": return 12;
            case "+": case "-": return 13;
            case "*": case "/": case "%": return 14;
            case "**": return 15;
            default: return -1;
        }
    }

    private JsNode binary(int min, boolean allowIn) {
        JsNode left = unary();
        while (true) {
            Token t = peek();
            if (t.type != JsTokenizer.PUNCT && !t.text.equals("in") && !t.text.equals("instanceof")) return left;
            int p = precedence(t.text);
            if (p < 0 || p < min || (!allowIn && t.text.equals("in"))) return left;
            pos++;
            // ** groups to the right; everything else to the left.
            left = new JsNode("Binary", t.text, left, binary(t.text.equals("**") ? p : p + 1, allowIn));
        }
    }

    private JsNode unary() {
        Token t = peek();
        if (t.is("!") || t.is("-") || t.is("+") || t.is("~") || t.is("typeof") || t.is("void")
                || t.is("delete") || t.is("await")) {
            pos++;
            if (++depth > MAX_DEPTH) throw new ParseException("Code is nested too deeply");
            JsNode n = new JsNode("Unary", t.text, unary());
            depth--;
            return n;
        }
        if (t.is("++") || t.is("--")) {
            pos++;
            JsNode n = new JsNode("Update", t.text, unary());
            n.flag = true;
            return n;
        }
        JsNode e = callOrMember(true);
        if ((at("++") || at("--")) && !peek().nlBefore) e = new JsNode("Update", next().text, e);
        return e;
    }

    private void arguments(JsNode call) {
        expect("(");
        while (!eat(")")) {
            call.add(eat("...") ? new JsNode("Spread", null, assignment(true)) : assignment(true));
            if (!at(")")) expect(",");
        }
    }

    private JsNode callOrMember(boolean allowCall) {
        JsNode e;
        if (at("new") && !peek(1).is(".")) {
            pos++;
            e = new JsNode("New", null, callOrMember(false));
            if (at("(")) arguments(e);
        } else {
            e = primary();
        }
        while (true) {
            if (eat(".")) {
                String property = eat("#") ? "#" + name() : name();
                e = new JsNode("Member", null, e, new JsNode("Key", property));
            } else if (at("?.")) {
                if (!allowCall) return e;
                pos++;
                if (at("(")) {
                    JsNode call = new JsNode("Call", null, e);
                    call.flag2 = true;
                    arguments(call);
                    e = call;
                } else {
                    boolean computed = eat("[");
                    JsNode member = new JsNode("Member", null, e,
                            computed ? expression(true) : new JsNode("Key", name()));
                    if (computed) expect("]");
                    member.flag = computed;
                    member.flag2 = true;
                    e = member;
                }
            } else if (eat("[")) {
                JsNode member = new JsNode("Member", null, e, expression(true));
                member.flag = true;
                expect("]");
                e = member;
            } else if (allowCall && at("(")) {
                JsNode call = new JsNode("Call", null, e);
                arguments(call);
                e = call;
            } else if (peek().type == JsTokenizer.TEMPLATE) {
                e = new JsNode("Tagged", next().text, e);
            } else {
                return e;
            }
        }
    }

    private JsNode stringNode(String literal) {
        String value = JsTools.unescape(literal);
        // Unusual escapes keep their original spelling.
        return value != null ? JsNode.str(value) : new JsNode("RawStr", literal);
    }

    private JsNode primary() {
        Token t = next();
        switch (t.type) {
            case JsTokenizer.STRING:
                return stringNode(t.text);
            case JsTokenizer.NUMBER:
                return new JsNode("Num", t.text);
            case JsTokenizer.TEMPLATE:
                JsNode template = new JsNode("Template", t.text);
                if (t.templateIdents != null) {
                    for (String used : t.templateIdents) template.add(new JsNode("Key", used));
                }
                return template;
            case JsTokenizer.REGEX:
                return new JsNode("Regex", t.text);
            case JsTokenizer.IDENT:
                switch (t.text) {
                    case "function":
                        pos--;
                        return function(true);
                    case "async":
                        if (at("function")) {
                            JsNode f = function(true);
                            f.flag = true;
                            return f;
                        }
                        return JsNode.id(t.text);
                    case "class":
                        pos--;
                        return classNode();
                    case "true": case "false": case "null": case "this": case "super":
                        return new JsNode("Word", t.text);
                    case "new":
                        expect(".");
                        return new JsNode("Word", "new." + name());
                    case "import":
                        if (eat(".")) return new JsNode("Word", "import." + name());
                        return new JsNode("Word", "import");
                    default:
                        return JsNode.id(t.text);
                }
            default:
                break;
        }
        if (t.is("(")) {
            JsNode e = expression(true);
            expect(")");
            return e;
        }
        if (t.is("[")) {
            JsNode array = new JsNode("Array");
            while (!eat("]")) {
                if (eat(",")) {
                    array.add(new JsNode("Empty"));
                    continue;
                }
                array.add(eat("...") ? new JsNode("Spread", null, assignment(true)) : assignment(true));
                if (!at("]")) expect(",");
            }
            return array;
        }
        if (t.is("{")) {
            JsNode object = new JsNode("Object");
            while (!eat("}")) {
                object.add(property(false));
                if (!at("}")) expect(",");
            }
            return object;
        }
        throw new ParseException("Unexpected " + t.text);
    }
}
