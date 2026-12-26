package io.github.johntezali56.feature.js;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class JsSyntaxCheckerTest {

    private static void clean(String src) {
        List<JsSyntaxChecker.Issue> issues = JsSyntaxChecker.check(src);
        if (!issues.isEmpty()) {
            JsSyntaxChecker.Issue i = issues.get(0);
            throw new AssertionError(src + " -> " + i.line + ":" + i.column + " " + i.message);
        }
    }

    private static void bad(String src, int line, int column, String part) {
        List<JsSyntaxChecker.Issue> issues = JsSyntaxChecker.check(src);
        assertTrue("no problem found in " + src, !issues.isEmpty());
        JsSyntaxChecker.Issue i = issues.get(0);
        assertTrue(i.message, i.message.contains(part));
        assertEquals(src + " line", line, i.line);
        assertEquals(src + " column", column, i.column);
    }

    @Test
    public void acceptsValidCode() {
        clean("const a = 'x\\'y', b = \"z\", c = `t ${a + `n`}`;");
        clean("let s = 'one \\\r\ntwo';\r\nif (s) /a[/]b/g.test(s)\r\n");
        clean("class A extends B { #x = 1; static y; get z() { return this.#x } async *g() { yield* [] } }");
        clean("const f = async ({a, ...r} = {}) => { for await (const v of a) r?.b?.(v ?? 0n); };");
        clean("import d, {e as f} from 'm'; export default class {}; export const g = () => ({ h: 1 });");
        clean("#!/usr/bin/env node\ntry { x() } catch { } finally { label: for (;;) break label }");
        clean("for (;;) /'/.exec(x); var half = (a + b) / 2 / c;");
        clean("// it's fine\n/* \"quotes\" ( */\nvar u = a ? .5 : b ** 2;");
    }

    @Test
    public void reportsQuoteProblems() {
        bad("var a = 1;\nvar b = 'oops;\nvar c = 2;", 2, 9, "not closed");
        bad("var a = \"ends with slash\\\"", 1, 9, "not closed");
        bad("var a = \u201Chello\u201D;", 1, 9, "Curly quote");
        bad("var t = `open", 1, 9, "Template");
        bad("a();\n/* open", 2, 1, "Comment");
    }

    @Test
    public void reportsBracketProblems() {
        bad("function f() {\n  g(1];\n}", 2, 6, "still open");
        bad("f());", 1, 4, "Extra )");
        bad("if (a) {\n  b();\n", 1, 8, "never closed");
    }

    @Test
    public void reportsParserProblems() {
        bad("var a = 1\nvar b = {x: 1 y: 2};", 2, 15, "Expected ,");
        bad("var = 3;", 1, 5, "Expected a name");
        bad("a = 1 +", 1, 8, "end of file");
    }
}
