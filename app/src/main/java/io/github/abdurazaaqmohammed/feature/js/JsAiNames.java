package io.github.abdurazaaqmohammed.feature.js;

import java.util.LinkedHashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.js.ai.AiRequests;

/**
 * Lets an AI model suggest better names for decoded code. The model only returns names, and they
 * are applied here, so it cannot change what the code does.
 */
final class JsAiNames {
    private JsAiNames() {}

    /** The decoded file with a unique made-up name per variable, or null if it is not obfuscated. */
    static JsDeobfuscator.Result decode(String source) {
        if (!source.contains("_0x")) return null;
        try {
            return JsDeobfuscator.run(source, true);
        } catch (RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    static String question(JsDeobfuscator.Result decoded) {
        return "Names: " + String.join(", ", decoded.guessed) + "\n\nFile:\n" + decoded.code;
    }

    /** The decoded code with the names from reply; names the model skipped lose their number. */
    static String apply(JsDeobfuscator.Result decoded, String reply) {
        Map<String, String> suggested = AiRequests.nameMap(reply);
        Map<String, String> wanted = new LinkedHashMap<>();
        int improved = 0;
        for (String name : decoded.guessed) {
            String better = suggested.get(name);
            if (better != null && !better.equals(name) && JsRenamer.valid(better)) {
                improved++;
            } else {
                better = name.replaceAll("(?<=\\D)\\d+$", "");
            }
            wanted.put(name, better);
        }
        String code = JsRenamer.rename(decoded.code, wanted).code;
        return "// Decoded by DARKNET: " + decoded.strings + " strings restored. AI suggested "
                + improved + " names; names are guesses.\n" + code;
    }
}
