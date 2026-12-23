package io.github.abdurazaaqmohammed.feature.js;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class JsDeobfuscatorTest {
    private static final String STANDARD =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    private static final String LOWER_FIRST =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+/";

    /** What the obfuscator stores for a string protected with this key. */
    private static String hide(String text, String key) {
        String scrambled = JsDeobfuscator.rc4(text, key);
        String encoded = Base64.getEncoder().withoutPadding()
                .encodeToString(scrambled.getBytes(StandardCharsets.UTF_8));
        StringBuilder out = new StringBuilder();
        for (char c : encoded.toCharArray()) out.append(LOWER_FIRST.charAt(STANDARD.indexOf(c)));
        return out.toString();
    }

    private static String sample(int target) {
        // Indexes 100..103 are '42', 'log', 'hello', '1|0' once the table is turned twice.
        String table = "['" + hide("hello", "k") + "','" + hide("1|0", "k") + "','"
                + hide("42", "k") + "','" + hide("log", "k") + "']";
        return "function _0x1a(){const _0x2a=" + table + ";_0x1a=function(){return _0x2a;};return _0x1a();}"
                + "function _0x3a(_0x4a,_0x5a){_0x4a=_0x4a-0x64;const _0x6a=_0x1a();let _0x7a=_0x6a[_0x4a];"
                + "const abc='" + LOWER_FIRST + "=';"
                + "for(let i=0;i<1;i++){_0x5a.charCodeAt(i%_0x5a.length);}return _0x7a;}"
                + "function _0x8a(_0x9a,_0xaa){return _0x3a(_0x9a- -0x1,_0xaa);}"
                + "(function(_0xba,_0xca){const _0xda=_0xba();while(!![]){try{"
                + "const _0xea=parseInt(_0x3a(0x64,'k'))*0x1;if(_0xea===_0xca)break;"
                + "else _0xda['push'](_0xda['shift']());}catch(e){_0xda['push'](_0xda['shift']());}}}"
                + "(_0x1a," + target + "));"
                + "const _0xfa={'aaa':function(f,x){return f(x);},'bbb':_0x8a(0x65,'k')};"
                + "const _0xab=_0x8a(0x66,'k')['split']('|');let _0xac=0x0;"
                + "while(!![]){switch(_0xab[_0xac++]){case'0':console[_0x3a(0x65,'k')](_0xfa['bbb']);continue;"
                + "case'1':_0xfa['aaa'](start,0x10);continue;}break;}";
    }

    @Test public void decodesTableWrappersHelpersAndShuffledSwitch() {
        String out = JsTools.deobfuscate(sample(42));
        String code = out.substring(out.indexOf('\n') + 1);
        assertEquals("start(16);\nconsole.log('hello');\n", code);
    }

    @Test public void saysWhyWhenTheRotationCannotBeSolved() {
        String out = JsTools.deobfuscate(sample(7));
        assertTrue(out.startsWith("// Full decoding was not possible (the table rotation"));
        assertTrue(out.contains("_0x1a"));
    }

    @Test public void leavesOrdinaryCodeToTheBasicCleanup() {
        String out = JsTools.deobfuscate("function add(a,b){return a['length']+b;}");
        assertFalse(out.contains("DARKNET"));
        assertTrue(out.contains("a.length"));
    }

    @Test public void printerKeepsMeaningAndIsStable() {
        String source = "a=(b,c);x={y,[z]:1,...w,get v(){return 1}};(function(){})();"
                + "if(a)b();else if(c){d()}else e=()=>({f:2});n=-(-1);m=2**-1;p=(a??b)||c;"
                + "class A extends B{static x=1;#y;m(){return new (f())(1.5.toFixed(2))}}"
                + "for(const k in o)for(;;)break;l:do{continue l}while(x?.[0]?.());"
                + "async()=>{await import('a');for await(const i of j)yield_=`t${i}`}";
        String once = JsPrinter.print(JsParser.parse(source));
        assertEquals(once, JsPrinter.print(JsParser.parse(once)));
    }
}
