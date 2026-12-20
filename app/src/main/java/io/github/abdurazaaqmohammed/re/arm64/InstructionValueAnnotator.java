package io.github.abdurazaaqmohammed.re.arm64;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java helper that adds human-readable "real value" notes to disassembled instructions:
 * decimal forms of immediates, constants assembled from MOVZ/MOVK or MOVW/MOVT pairs, literal-pool
 * values, addresses built by ADRP+ADD, loads from global data, C strings those addresses point to,
 * and plausible float/double constants.
 *
 * <p>The notes are heuristic hints. Register values are tracked only over a short window of
 * straight-line code and are dropped at branches and when an instruction overwrites the register,
 * so a missing note is always preferred over a wrong one. Nothing here touches Android APIs.
 */
public final class InstructionValueAnnotator {

    /** Read access to the library image by virtual address. */
    public interface Memory {
        /**
         * Copies up to {@code len} bytes mapped at {@code vaddr} into {@code dst}.
         *
         * @return bytes copied (may be fewer than {@code len} near the end of a mapping), or -1
         *         when the address is not backed by file data
         */
        int read(long vaddr, byte[] dst, int len);
    }

    private static final int WINDOW = 16;
    private static final int MAX_TEXT = 48;
    private static final int MAX_NOTE = 110;

    private InstructionValueAnnotator() {
    }

    /** Fills {@link Arm64Instruction#note} for the given instructions (best effort, never throws). */
    public static void annotate(List<Arm64Instruction> instrs, boolean isArm64, Memory memory) {
        if (instrs == null || instrs.isEmpty() || memory == null) return;
        try {
            if (isArm64) {
                annotateArm64(instrs, memory);
            } else {
                annotateArm32(instrs, memory);
            }
        } catch (RuntimeException ignored) {
            // Notes are hints only; they must never break disassembly.
        }
    }

    // ---------------------------------------------------------------- register tracking

    private static final class Regs {
        final long[] val;
        final boolean[] has;
        final boolean[] isAddr;
        final int[] born;

        Regs(int count) {
            val = new long[count];
            has = new boolean[count];
            isAddr = new boolean[count];
            born = new int[count];
        }

        void set(int r, long v, boolean addr, int idx) {
            if (r < 0 || r >= val.length) return;
            val[r] = v;
            has[r] = true;
            isAddr[r] = addr;
            born[r] = idx;
        }

        boolean known(int r, int idx) {
            return r >= 0 && r < val.length && has[r] && idx - born[r] <= WINDOW;
        }

        void clear(int r) {
            if (r >= 0 && r < has.length) has[r] = false;
        }

        void clearAll() {
            Arrays.fill(has, false);
        }
    }

    // ---------------------------------------------------------------- AArch64

    private static void annotateArm64(List<Arm64Instruction> list, Memory mem) {
        Regs regs = new Regs(31);
        for (int idx = 0; idx < list.size(); idx++) {
            Arm64Instruction in = list.get(idx);
            in.note = null;
            if (in.rawBytes == null || in.rawBytes.length != 4) {
                regs.clearAll();
                continue;
            }
            int op = le32(in.rawBytes, 0);
            long pc = in.address;
            int rd = op & 31;
            int rn = (op >>> 5) & 31;
            String note = null;

            if ((op & 0x9F000000) == 0x90000000) { // ADRP
                long immlo = (op >>> 29) & 3;
                long immhi = (op >>> 5) & 0x7FFFF;
                long imm = signExtend((immhi << 2) | immlo, 21) << 12;
                regs.set(rd, (pc & ~0xFFFL) + imm, true, idx);
            } else if ((op & 0xFF800000) == 0x91000000) { // ADD Xd, Xn, #imm{, LSL #12}
                long imm = ((op >>> 10) & 0xFFF) << (((op >>> 22) & 1) != 0 ? 12 : 0);
                if (regs.known(rn, idx)) {
                    long a = regs.val[rn] + imm;
                    boolean addr = regs.isAddr[rn];
                    regs.set(rd, a, addr, idx);
                    if (addr) note = addressNote(mem, a);
                } else {
                    regs.clear(rd);
                }
            } else if ((op & 0xFFC00000) == 0xF9400000 || (op & 0xFFC00000) == 0xB9400000) { // LDR Xt/Wt, [Xn, #imm]
                boolean wide = (op & 0x40000000) != 0;
                long off = ((long) ((op >>> 10) & 0xFFF)) << (wide ? 3 : 2);
                if (regs.known(rn, idx) && regs.isAddr[rn]) {
                    note = loadNote(mem, regs.val[rn] + off, wide ? 8 : 4);
                }
                regs.clear(rd);
            } else if ((op & 0x3F000000) == 0x18000000 && (op >>> 30) != 3) { // LDR Xt/Wt/LDRSW, literal
                int opc = op >>> 30;
                long a = pc + (signExtend((op >>> 5) & 0x7FFFF, 19) << 2);
                note = literalNote(mem, a, opc == 1 ? 8 : 4, opc == 2);
                regs.clear(rd);
            } else if ((op & 0x3F000000) == 0x1C000000 && (op >>> 30) != 2) { // LDR St/Dt, literal
                int opc = op >>> 30;
                long a = pc + (signExtend((op >>> 5) & 0x7FFFF, 19) << 2);
                note = floatLiteralNote(mem, a, opc == 1);
            } else if ((op & 0x7F800000) == 0x52800000 || (op & 0x7F800000) == 0x12800000) { // MOVZ / MOVN
                boolean wide = (op >>> 31) != 0;
                int shift = ((op >>> 21) & 3) * 16;
                if (!wide && shift >= 32) {
                    regs.clear(rd);
                } else {
                    long v = ((long) ((op >>> 5) & 0xFFFF)) << shift;
                    if ((op & 0x40000000) == 0) v = ~v; // MOVN
                    if (!wide) v &= 0xFFFFFFFFL;
                    regs.set(rd, v, false, idx);
                    note = valueNote(v, wide);
                }
            } else if ((op & 0x7F800000) == 0x72800000) { // MOVK
                boolean wide = (op >>> 31) != 0;
                int shift = ((op >>> 21) & 3) * 16;
                if (regs.known(rd, idx) && (wide || shift < 32)) {
                    long v = (regs.val[rd] & ~(0xFFFFL << shift)) | (((long) ((op >>> 5) & 0xFFFF)) << shift);
                    if (!wide) v &= 0xFFFFFFFFL;
                    regs.set(rd, v, false, idx);
                    note = valueNote(v, wide);
                } else {
                    regs.clear(rd);
                }
            } else if ((op & 0xFC000000) == 0x94000000 || (op & 0xFFFFFC1F) == 0xD63F0000) { // BL / BLR
                for (int r = 0; r <= 18; r++) regs.clear(r);
                regs.clear(30);
            } else if ((op & 0xFC000000) == 0x14000000 || (op & 0xFFFFFC1F) == 0xD61F0000
                    || (op & 0xFFFFFC1F) == 0xD65F0000) { // B / BR / RET
                regs.clearAll();
            } else {
                clearWritten(in, regs, true);
            }
            in.note = limit(note);
        }
    }

    // ---------------------------------------------------------------- ARM32 / Thumb

    private static void annotateArm32(List<Arm64Instruction> list, Memory mem) {
        Regs regs = new Regs(15);
        for (int idx = 0; idx < list.size(); idx++) {
            Arm64Instruction in = list.get(idx);
            in.note = null;
            byte[] b = in.rawBytes;
            if (b == null) {
                regs.clearAll();
                continue;
            }
            long pc = in.address;
            String note = null;

            if (!in.isThumb) {
                if (b.length != 4) {
                    regs.clearAll();
                    continue;
                }
                int op = le32(b, 0);
                int rd = (op >>> 12) & 15;
                if ((op & 0x0F7F0000) == 0x051F0000) { // LDR Rt, [PC, #+/-imm12]
                    long imm = op & 0xFFF;
                    long a = pc + 8 + ((op & 0x00800000) != 0 ? imm : -imm);
                    note = literalNote(mem, a, 4, false);
                    regs.clear(rd);
                } else if ((op & 0x0FF00000) == 0x03000000) { // MOVW
                    long v = ((op >>> 4) & 0xF000) | (op & 0xFFF);
                    regs.set(rd, v, false, idx);
                    note = valueNote(v, false);
                } else if ((op & 0x0FF00000) == 0x03400000) { // MOVT
                    if (regs.known(rd, idx)) {
                        long v = (regs.val[rd] & 0xFFFFL) | (((long) (((op >>> 4) & 0xF000) | (op & 0xFFF))) << 16);
                        regs.set(rd, v & 0xFFFFFFFFL, false, idx);
                        note = valueNote(v & 0xFFFFFFFFL, false);
                    } else {
                        regs.clear(rd);
                    }
                } else if ((op & 0x0E000000) == 0x0A000000 || (op & 0x0FFFFFD0) == 0x012FFF10) { // B/BL/BX/BLX
                    regs.clearAll();
                } else {
                    clearWritten(in, regs, false);
                }
            } else if (b.length == 2) {
                int hw = le16(b, 0);
                if ((hw & 0xF800) == 0x4800) { // LDR Rt, [PC, #imm8*4]
                    long a = ((pc + 4) & ~3L) + ((long) (hw & 0xFF) << 2);
                    note = literalNote(mem, a, 4, false);
                    regs.clear((hw >>> 8) & 7);
                } else if ((hw & 0xF000) == 0xD000 || (hw & 0xF800) == 0xE000 || (hw & 0xFF00) == 0x4700
                        || (hw & 0xFF00) == 0xBD00) { // B<cond> / B / BX / POP {.., PC}
                    regs.clearAll();
                } else {
                    clearWritten(in, regs, false);
                }
            } else if (b.length == 4) {
                int hw1 = le16(b, 0);
                int hw2 = le16(b, 2);
                int rd = (hw2 >>> 8) & 15;
                if ((hw1 & 0xFBF0) == 0xF240 && (hw2 & 0x8000) == 0) { // MOVW
                    long v = thumbImm16(hw1, hw2);
                    regs.set(rd, v, false, idx);
                    note = valueNote(v, false);
                } else if ((hw1 & 0xFBF0) == 0xF2C0 && (hw2 & 0x8000) == 0) { // MOVT
                    if (regs.known(rd, idx)) {
                        long v = ((regs.val[rd] & 0xFFFFL) | (thumbImm16(hw1, hw2) << 16)) & 0xFFFFFFFFL;
                        regs.set(rd, v, false, idx);
                        note = valueNote(v, false);
                    } else {
                        regs.clear(rd);
                    }
                } else if ((hw1 & 0xFF7F) == 0xF85F) { // LDR.W Rt, [PC, #+/-imm12]
                    long imm = hw2 & 0xFFF;
                    long a = ((pc + 4) & ~3L) + ((hw1 & 0x80) != 0 ? imm : -imm);
                    note = literalNote(mem, a, 4, false);
                    regs.clear((hw2 >>> 12) & 15);
                } else if ((hw1 & 0xF800) == 0xF000 && (hw2 & 0x8000) != 0) { // B.W / BL / BLX
                    regs.clearAll();
                } else {
                    clearWritten(in, regs, false);
                }
            } else {
                regs.clearAll();
            }
            in.note = limit(note);
        }
    }

    private static long thumbImm16(int hw1, int hw2) {
        int imm4 = hw1 & 0xF;
        int i = (hw1 >>> 10) & 1;
        int imm3 = (hw2 >>> 12) & 7;
        int imm8 = hw2 & 0xFF;
        return ((long) imm4 << 12) | ((long) i << 11) | ((long) imm3 << 8) | imm8;
    }

    // ---------------------------------------------------------------- notes

    private static String addressNote(Memory mem, long addr) {
        StringBuilder sb = new StringBuilder("&0x").append(hex(addr));
        String text = textAt(mem, addr);
        if (text != null) sb.append(" \"").append(text).append('"');
        return sb.toString();
    }

    private static String loadNote(Memory mem, long addr, int size) {
        StringBuilder sb = new StringBuilder("[&0x").append(hex(addr)).append(']');
        byte[] buf = new byte[size];
        if (mem.read(addr, buf, size) < size) return sb.toString();
        long v = le(buf, size);
        sb.append(" = ").append(valueNote(v, size == 8));
        appendPointerText(sb, mem, v);
        return sb.toString();
    }

    private static String literalNote(Memory mem, long addr, int size, boolean signExtend) {
        byte[] buf = new byte[size];
        if (mem.read(addr, buf, size) < size) return null;
        long v = le(buf, size);
        if (size == 4 && signExtend) v = (int) v;
        StringBuilder sb = new StringBuilder("= ").append(valueNote(v, size == 8 || signExtend));
        appendPointerText(sb, mem, v);
        return sb.toString();
    }

    private static String floatLiteralNote(Memory mem, long addr, boolean isDouble) {
        int size = isDouble ? 8 : 4;
        byte[] buf = new byte[size];
        if (mem.read(addr, buf, size) < size) return null;
        long v = le(buf, size);
        String shown = isDouble ? doubleText(Double.longBitsToDouble(v)) : floatText(Float.intBitsToFloat((int) v));
        return "= " + shown + " (0x" + hex(v) + ")";
    }

    private static void appendPointerText(StringBuilder sb, Memory mem, long v) {
        if (v < 0x1000 || v > 0xFFFFFFFFFFL) return;
        String text = textAt(mem, v);
        if (text != null) sb.append(" -> \"").append(text).append('"');
    }

    /** Decimal (plus hex and a plausible float reading) for a 32/64-bit value. */
    static String valueNote(long v, boolean wide) {
        long sv = wide ? v : (int) v;
        StringBuilder sb = new StringBuilder();
        sb.append(sv);
        if (sv > 9 || sv < -9) {
            sb.append(" (0x").append(hex(wide ? v : v & 0xFFFFFFFFL)).append(')');
        }
        if (!wide) {
            String f = floatText(Float.intBitsToFloat((int) v));
            if (f != null && (v & 0xFFFFFFFFL) > 0xFFFFL) sb.append(", f=").append(f);
        }
        return sb.toString();
    }

    private static String floatText(float f) {
        if (Float.isNaN(f) || Float.isInfinite(f)) return null;
        float a = Math.abs(f);
        if (a < 1e-4f || a > 1e7f) return null;
        return String.valueOf(f);
    }

    private static String doubleText(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return "?";
        double a = Math.abs(d);
        if (a < 1e-6 || a > 1e12) return "?";
        return String.valueOf(d);
    }

    /** Returns printable C-string text at {@code addr} or null when it does not look like one. */
    static String textAt(Memory mem, long addr) {
        byte[] buf = new byte[MAX_TEXT + 1];
        int n = mem.read(addr, buf, buf.length);
        if (n < 4) return null;
        int len = 0;
        StringBuilder sb = new StringBuilder();
        while (len < n && len < MAX_TEXT) {
            int c = buf[len] & 0xFF;
            if (c == 0) break;
            if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                sb.append("\\r");
            } else if (c == '\t') {
                sb.append("\\t");
            } else if (c < 0x20 || c > 0x7E) {
                return null;
            } else {
                sb.append((char) c);
            }
            len++;
        }
        boolean terminated = len < n && buf[len] == 0;
        boolean truncated = len == MAX_TEXT;
        if (len < 3 || !(terminated || truncated)) return null;
        if (truncated && !terminated) sb.append("...");
        return sb.toString();
    }

    // ---------------------------------------------------------------- helpers

    /** Drops tracked registers that an unmodelled instruction writes (conservative). */
    private static void clearWritten(Arm64Instruction in, Regs regs, boolean arm64) {
        String m = in.mnemonic == null ? "" : in.mnemonic.toUpperCase(Locale.ROOT);
        String full = in.fullAsm == null ? "" : in.fullAsm;
        if (m.startsWith("ST") || m.startsWith("CMP") || m.startsWith("CMN") || m.startsWith("TST")
                || m.startsWith("TEQ") || m.startsWith("NOP") || m.startsWith("PRFM") || m.startsWith("PUSH")) {
            return;
        }
        if (m.startsWith("LDM") || m.startsWith("POP")) {
            regs.clearAll();
            return;
        }
        int space = full.indexOf(' ');
        if (space < 0 || space + 1 >= full.length()) return;
        String[] ops = full.substring(space + 1).split(",");
        int count = (m.startsWith("LDP") || m.startsWith("LDNP") || m.startsWith("LDX") || m.startsWith("LDAX")) ? 2 : 1;
        for (int i = 0; i < ops.length && i < count; i++) {
            int r = regIndex(ops[i].trim(), arm64);
            if (r >= 0) regs.clear(r);
        }
    }

    private static int regIndex(String token, boolean arm64) {
        String t = token.toLowerCase(Locale.ROOT);
        if (t.endsWith("!")) t = t.substring(0, t.length() - 1);
        if (arm64) {
            if (t.length() >= 2 && (t.charAt(0) == 'x' || t.charAt(0) == 'w')) {
                return parseSmallInt(t.substring(1));
            }
            return -1;
        }
        switch (t) {
            case "sp": return 13;
            case "lr": return 14;
            case "fp": return 11;
            case "ip": return 12;
            case "sb": return 9;
            case "sl": return 10;
            default: break;
        }
        if (t.length() >= 2 && t.charAt(0) == 'r') return parseSmallInt(t.substring(1));
        return -1;
    }

    private static int parseSmallInt(String s) {
        if (s.isEmpty() || s.length() > 2) return -1;
        int v = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return -1;
            v = v * 10 + (c - '0');
        }
        return v;
    }

    private static String limit(String note) {
        if (note == null) return null;
        return note.length() <= MAX_NOTE ? note : note.substring(0, MAX_NOTE - 3) + "...";
    }

    private static String hex(long v) {
        return Long.toHexString(v).toUpperCase(Locale.ROOT);
    }

    private static long signExtend(long value, int bits) {
        long shift = 64 - bits;
        return (value << shift) >> shift;
    }

    private static int le16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static int le32(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8) | ((b[off + 2] & 0xFF) << 16) | ((b[off + 3] & 0xFF) << 24);
    }

    private static long le(byte[] b, int size) {
        long v = 0;
        for (int i = 0; i < size; i++) v |= (b[i] & 0xFFL) << (8 * i);
        return v;
    }
}
