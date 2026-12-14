package modder.hub.dexeditor.utils;

import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Read-only DEX inspection report built on the same dexlib2 model used by the
 * editor. This provides the useful structural portion of dexdump/Androguard
 * without embedding a Python runtime or an external executable in the APK.
 */
public final class DexInspectionReport {
    private DexInspectionReport() {}

    public static String build(ClassTree tree) {
        if (tree == null || tree.dexFiles == null || tree.dexFiles.isEmpty()) {
            return "No DEX data is loaded.";
        }

        StringBuilder out = new StringBuilder(32 * 1024);
        int dexIndex = 0;
        int totalClasses = 0;
        int totalMethods = 0;
        int totalFields = 0;
        long totalInstructions = 0;
        long totalReferences = 0;

        out.append("MP MANAGER — DEX INSPECTOR\n");
        out.append("Read-only structural analysis\n\n");

        for (com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile dex : tree.dexFiles) {
            if (dex == null) continue;
            dexIndex++;
            int classCount = 0;
            int methodCount = 0;
            int fieldCount = 0;
            long instructionCount = 0;
            long referenceCount = 0;
            Map<String, Integer> references = new LinkedHashMap<>();

            out.append("DEX ").append(dexIndex).append("\n");
            for (ClassDef cls : dex.getClasses()) {
                classCount++;
                out.append("\n").append(cls.getType());
                if (cls.getSuperclass() != null) {
                    out.append(" extends ").append(cls.getSuperclass());
                }
                out.append("\n");

                for (Field field : cls.getFields()) {
                    fieldCount++;
                    out.append("  FIELD ").append(field.getType()).append(' ')
                            .append(field.getName()).append("\n");
                }

                for (Method method : cls.getMethods()) {
                    methodCount++;
                    out.append("  METHOD ").append(method.getReturnType()).append(' ')
                            .append(method.getName()).append('(');
                    List<? extends CharSequence> parameters = method.getParameterTypes();
                    for (int i = 0; i < parameters.size(); i++) {
                        if (i > 0) out.append(", ");
                        out.append(parameters.get(i));
                    }
                    out.append(") [access=0x")
                            .append(Integer.toHexString(method.getAccessFlags())).append(']');

                    MethodImplementation implementation = method.getImplementation();
                    if (implementation == null) {
                        out.append(" [no code]\n");
                    } else {
                        int methodInstructions = 0;
                        int methodReferences = 0;
                        for (Instruction instruction : implementation.getInstructions()) {
                            methodInstructions++;
                            if (instruction instanceof ReferenceInstruction) {
                                methodReferences++;
                                String target = ((ReferenceInstruction) instruction).getReference().toString();
                                references.put(target, references.containsKey(target)
                                        ? references.get(target) + 1 : 1);
                            }
                        }
                        instructionCount += methodInstructions;
                        referenceCount += methodReferences;
                        out.append(" [registers=").append(implementation.getRegisterCount())
                                .append(", instructions=").append(methodInstructions)
                                .append(", references=").append(methodReferences).append("]\n");
                    }
                    if (out.length() > 700_000) {
                        out.append("\n[Report truncated to protect device memory.]\n");
                        break;
                    }
                }
                if (out.length() > 700_000) break;
            }

            totalClasses += classCount;
            totalMethods += methodCount;
            totalFields += fieldCount;
            totalInstructions += instructionCount;
            totalReferences += referenceCount;
            out.append("\nDEX ").append(dexIndex).append(" SUMMARY")
                    .append("\n  Classes: ").append(classCount)
                    .append("\n  Methods: ").append(methodCount)
                    .append("\n  Fields: ").append(fieldCount)
                    .append("\n  Instructions: ").append(instructionCount)
                    .append("\n  Reference instructions: ").append(referenceCount)
                    .append("\n\n");
            if (out.length() > 700_000) break;
        }

        out.append("PROJECT TOTALS\n")
                .append("  DEX files: ").append(dexIndex).append('\n')
                .append("  Classes: ").append(totalClasses).append('\n')
                .append("  Methods: ").append(totalMethods).append('\n')
                .append("  Fields: ").append(totalFields).append('\n')
                .append("  Instructions: ").append(totalInstructions).append('\n')
                .append("  Reference instructions: ").append(totalReferences).append('\n');
        return out.toString();
    }
}
