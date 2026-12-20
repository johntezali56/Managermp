package modder.hub.dexeditor.utils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the raw ECJ output from a failed Java-to-Smali compile into a short explanation the user
 * can act on. Decompiled Java often fails to compile for two reasons that are not the user's
 * fault: it uses Android internal classes missing from the public android.jar, or the decompiler
 * emitted variables it never declared. Pure Java, no Android APIs.
 */
public final class JavaCompileDiagnostics {

    /** Boilerplate prefix ECJ prints when its message bundle was shrunk away by R8. */
    private static final Pattern MISSING_MESSAGE =
            Pattern.compile(" Missing message: \\S+ in: [\\w.]+");
    private static final Pattern IMPORT_UNRESOLVED =
            Pattern.compile("The import ([\\w.$]+) cannot be resolved");
    private static final Pattern THE_TYPE_UNRESOLVED =
            Pattern.compile("The type ([\\w.$]+) cannot be resolved");
    private static final Pattern TYPE_UNRESOLVED =
            Pattern.compile("^([\\w.$]+) cannot be resolved to a type$", Pattern.MULTILINE);
    private static final Pattern VARIABLE_UNRESOLVED =
            Pattern.compile("^([\\w$]+) cannot be resolved( to a variable)?$", Pattern.MULTILINE);
    private static final Pattern COUNT_LINE =
            Pattern.compile("(\\d+) problems? \\((\\d+) errors?, (\\d+) warnings?\\)");

    private static final String[] PLATFORM_PREFIXES = {
            "android.", "com.android.", "dalvik.", "libcore.", "org.apache.harmony."
    };

    public static final class Summary {
        public final int errors;
        public final List<String> platformTypes;
        public final List<String> undeclaredVariables;
        public final List<String> otherUnresolved;
        /** Only the ERROR entries, without the compiler's missing-message boilerplate. */
        public final String errorText;

        Summary(int errors, List<String> platformTypes, List<String> undeclaredVariables,
                List<String> otherUnresolved, String errorText) {
            this.errors = errors;
            this.platformTypes = platformTypes;
            this.undeclaredVariables = undeclaredVariables;
            this.otherUnresolved = otherUnresolved;
            this.errorText = errorText;
        }

        /** Short, plain-language explanation shown above the technical details. */
        public String explain() {
            StringBuilder sb = new StringBuilder();
            sb.append("This Java could not be compiled back to Smali (")
                    .append(errors).append(errors == 1 ? " error" : " errors").append(").\n");
            if (!platformTypes.isEmpty()) {
                sb.append("\n• It uses Android internal classes that the bundled android.jar does not "
                        + "contain: ").append(join(platformTypes)).append('.');
            }
            if (!undeclaredVariables.isEmpty()) {
                sb.append("\n• The decompiler wrote variables it never declared (")
                        .append(join(undeclaredVariables))
                        .append("). Decompiled code like this cannot be compiled again.");
            }
            if (!otherUnresolved.isEmpty()) {
                sb.append("\n• Classes the compiler cannot find: ").append(join(otherUnresolved)).append('.');
            }
            sb.append("\n\nNothing was changed. Edit this class in the Smali tab instead, or use Java "
                    + "only for classes whose Java view compiles cleanly.");
            return sb.toString();
        }
    }

    private JavaCompileDiagnostics() {
    }

    public static Summary summarize(String diagnostics) {
        String text = diagnostics == null ? "" : diagnostics;
        Set<String> platform = new LinkedHashSet<>();
        Set<String> variables = new LinkedHashSet<>();
        Set<String> others = new LinkedHashSet<>();

        Matcher m = IMPORT_UNRESOLVED.matcher(text);
        while (m.find()) classify(m.group(1), platform, others);
        m = THE_TYPE_UNRESOLVED.matcher(text);
        while (m.find()) classify(m.group(1), platform, others);
        m = TYPE_UNRESOLVED.matcher(text);
        while (m.find()) classify(m.group(1), platform, others);
        m = VARIABLE_UNRESOLVED.matcher(text);
        while (m.find()) {
            String name = m.group(1);
            // "Foo cannot be resolved" without "to a variable" names a type or package, which the
            // patterns above already handle when it is qualified; keep only variable-like names.
            if (m.group(2) != null || isVariableName(name)) variables.add(name);
        }
        // Simple type names already covered by an unresolved import are not listed twice.
        others.removeIf(simple -> platform.stream().anyMatch(q -> q.endsWith("." + simple)));
        others.removeIf(variables::contains);

        int errors = 0;
        m = COUNT_LINE.matcher(text);
        if (m.find()) errors = Integer.parseInt(m.group(2));
        String errorText = errorsOnly(text);
        if (errors == 0) errors = countOccurrences(errorText, ". ERROR in ");
        return new Summary(errors, new ArrayList<>(platform), new ArrayList<>(variables),
                new ArrayList<>(others), errorText);
    }

    private static void classify(String name, Set<String> platform, Set<String> others) {
        for (String prefix : PLATFORM_PREFIXES) {
            if (name.startsWith(prefix)) {
                platform.add(name);
                return;
            }
        }
        others.add(name);
    }

    /** Decompiler temporaries and obfuscated locals: short lowercase identifiers such as c3 or th. */
    private static boolean isVariableName(String name) {
        return name.length() <= 3 && Character.isLowerCase(name.charAt(0));
    }

    /** Keeps ERROR blocks only and removes the "Missing message" boilerplate from their headers. */
    static String errorsOnly(String diagnostics) {
        StringBuilder out = new StringBuilder();
        for (String block : diagnostics.split("(?m)^-{10}$")) {
            String trimmed = block.trim();
            if (trimmed.isEmpty() || !trimmed.matches("(?s)\\d+\\. ERROR in .*")) continue;
            if (out.length() > 0) out.append("\n\n");
            out.append(MISSING_MESSAGE.matcher(trimmed).replaceAll(""));
        }
        return out.toString();
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        for (int i = text.indexOf(token); i >= 0; i = text.indexOf(token, i + token.length())) count++;
        return count;
    }

    private static String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(", ");
            if (i == 6 && values.size() > 7) {
                sb.append("and ").append(values.size() - i).append(" more");
                break;
            }
            sb.append(values.get(i));
        }
        return sb.toString();
    }
}
