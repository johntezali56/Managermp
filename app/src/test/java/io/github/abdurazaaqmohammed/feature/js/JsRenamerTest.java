package io.github.abdurazaaqmohammed.feature.js;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class JsRenamerTest {
    private static String print(String code) {
        return JsPrinter.print(JsParser.parse(code));
    }

    private static Map<String, String> map(String... pairs) {
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put(pairs[i], pairs[i + 1]);
        return out;
    }

    @Test public void unrelatedFunctionsMayShareAName() {
        assertEquals(print("function a(url){return url}function b(url){return url}"),
                JsRenamer.rename("function a(x){return x}function b(y){return y}",
                        map("x", "url", "y", "url")).code);
    }

    @Test public void neverCapturesAnotherName() {
        assertEquals(print("const url=1;function a(url2){return url+url2+fetch}"),
                JsRenamer.rename("const url=1;function a(x){return url+x+fetch}",
                        map("x", "url")).code);
        assertEquals(print("function a(fetch2){return fetch(fetch2)}"),
                JsRenamer.rename("function a(x){return fetch(x)}", map("x", "fetch")).code);
    }

    @Test public void keepsExportsPropertyNamesAndRejectsBadNames() {
        assertEquals(print("export function a(){}function b(n){return {v: n}}"),
                JsRenamer.rename("export function a(){}function b(v){return {v}}",
                        map("a", "z", "v", "n", "b", "class")).code);
    }

    @Test public void namesComeFromHowTheCodeUsesThem() {
        String code = "async function run(_0x1,_0x2){const _0x3=await fetch('https://x?text='"
                + "+encodeURIComponent(_0x1)+'&prompt='+encodeURIComponent(_0x2));"
                + "const _0x4=await _0x3.json();const _0x5=_0x4.results?.[0]?.url;let _0x6;"
                + "try{go()}catch(_0x7){_0x6=_0x7}return _0x5||_0x6}"
                + "function go(_0x8,_0x9){return run(_0x8,_0x9)}";
        JsNode program = JsParser.parse(code);
        JsScopes scopes = JsScopes.of(program);
        java.util.Set<JsScopes.Binding> changing = new java.util.HashSet<>();
        for (JsScopes.Binding b : scopes.all) if (b.name.startsWith("_0x")) changing.add(b);
        JsRenamer renamer = new JsRenamer(program, scopes, changing, false);
        JsNameHints hints = new JsNameHints(scopes, renamer::nameOf);
        for (JsScopes.Binding b : scopes.all) {
            if (changing.contains(b)) renamer.assign(b, hints.hint(b));
        }
        renamer.apply(program);
        String out = JsPrinter.print(program);
        assertTrue(out, out.contains("function run(text, prompt)"));
        assertTrue(out, out.contains("const response = await"));
        assertTrue(out, out.contains("const data = await response.json()"));
        assertTrue(out, out.contains("const url = "));
        assertTrue(out, out.contains("lastError = error"));
        assertTrue(out, out.contains("function go(text, prompt)"));
    }

    @Test public void aiReplyOnlyChangesNames() {
        JsDeobfuscator.Result decoded = new JsDeobfuscator.Result();
        decoded.code = "function a(value){const value2=value;return value2}";
        decoded.strings = 1;
        decoded.guessed.add("value");
        decoded.guessed.add("value2");
        String out = JsAiNames.apply(decoded,
                "Here you go: {\"value\": \"user\", \"value2\": \"bad name\", \"a\": \"x\"}");
        assertTrue(out, out.endsWith(print("function a(user){const value=user;return value}")));
    }
}
