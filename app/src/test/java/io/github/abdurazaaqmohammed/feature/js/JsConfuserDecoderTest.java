package io.github.abdurazaaqmohammed.feature.js;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class JsConfuserDecoderTest {
    private static final String ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!#$%&()*+,./:;<=>?@[]^_`{|}~\"";

    /** The encoding side of basE91, to build samples. */
    private static String encode91(String text) {
        StringBuilder out = new StringBuilder();
        int bits = 0;
        int count = 0;
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) {
            bits |= (b & 255) << count;
            count += 8;
            if (count > 13) {
                int v = bits & 8191;
                if (v > 88) {
                    bits >>= 13;
                    count -= 13;
                } else {
                    v = bits & 16383;
                    bits >>= 14;
                    count -= 14;
                }
                out.append(ALPHABET.charAt(v % 91)).append(ALPHABET.charAt(v / 91));
            }
        }
        if (count > 0) {
            out.append(ALPHABET.charAt(bits % 91));
            if (count > 7 || bits > 90) out.append(ALPHABET.charAt(bits / 91));
        }
        return out.toString();
    }

    private static String quoted(String s) {
        return "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }

    /** A small file built the way the heavy obfuscator builds them. */
    private static String sample() {
        StringBuilder table = new StringBuilder("var T = [");
        for (int i = 0; i < 16; i++) {
            table.append(quoted(encode91(i == 3 ? "hello world \u2713" : "item" + i))).append(',');
        }
        table.setCharAt(table.length() - 1, ']');
        return "var K, W, L = [];\n"
                + "function list(){return [3,0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,'log']}\n"
                + "K = list();\n"
                + "function num(p){return K[p > 100 ? p - 100 : p - 10]}\n"
                + "function packed(...a){a[0]={x:1};a[1]='ap';if('x' in a[0]){a[1]+='ply|ca'}"
                + "if('y' in a[0]){a[1]+='WRONG'}return a[1]+='ll'}\n"
                + "function unpack(s){var d=s.charCodeAt(0);return s.split('|')}\n"
                + "function word(...a){a[1]=0;return a[1] > 5 ? a[2] : W[a[0]]}\n"
                + "W = make(1)(packed, unpack);\n"
                + table + ";\n"
                + "function dec(s){var alphabet = " + quoted(ALPHABET) + "; return raw(s, alphabet, 91)}\n"
                + "var get = wrap((...a) => { if (typeof a[1] === 'undefined') { a[1] = dec; } "
                + "return L[a[0]] || (L[a[0]] = a[1](T[a[0]])) }, 5);\n"
                + "console[num(26)](get(num(10)), get[word(1)](void 0, num(11)), get(2));\n"
                + "console[word(0)](null);\n";
    }

    @Test public void restoresNumbersAndTexts() {
        JsConfuserDecoder.Result result = JsConfuserDecoder.run(sample());
        assertTrue(result.code, result.code.contains("console.log("));
        assertTrue(result.code, result.code.contains("'hello world \u2713', get.call(void 0, 0x0)") == false);
        assertTrue(result.code, result.code.contains("'hello world \u2713'"));
        assertTrue(result.code, result.code.contains("'item2'"));
        assertTrue(result.code, result.code.contains("console.apply(null)"));
    }

    @Test public void wordListIsUnpacked() {
        String[] words = JsConfuserDecoder.unpack("ab|" + (char) 256 + "|c");
        assertEquals("ab", words[0]);
        assertEquals("ab", words[1]);
        assertEquals("c", words[2]);
    }

    @Test public void textRoundTrips() {
        String text = "const x = 'Jambo \u00e9\u6c49';";
        assertEquals(text, JsConfuserDecoder.decode91(encode91(text), ALPHABET));
    }

    @Test public void leavesOrdinaryCodeAlone() {
        assertNull(JsConfuserDecoder.run("const a = [1,2,3]; console.log(a)"));
    }
}
