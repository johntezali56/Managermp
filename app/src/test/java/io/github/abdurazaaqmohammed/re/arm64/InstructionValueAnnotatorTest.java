package io.github.abdurazaaqmohammed.re.arm64;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Unit tests for the inline "real value" notes shown next to disassembled instructions. */
public class InstructionValueAnnotatorTest {

    /** Flat memory image mapped at {@code base}. */
    private static final class Image implements InstructionValueAnnotator.Memory {
        final long base;
        final byte[] data;

        Image(long base, int size) {
            this.base = base;
            this.data = new byte[size];
        }

        Image put(long vaddr, byte[] bytes) {
            System.arraycopy(bytes, 0, data, (int) (vaddr - base), bytes.length);
            return this;
        }

        Image putString(long vaddr, String s) {
            return put(vaddr, (s + "\0").getBytes(StandardCharsets.US_ASCII));
        }

        Image putLe(long vaddr, long value, int size) {
            byte[] b = new byte[size];
            for (int i = 0; i < size; i++) b[i] = (byte) (value >>> (8 * i));
            return put(vaddr, b);
        }

        @Override
        public int read(long vaddr, byte[] dst, int len) {
            long off = vaddr - base;
            if (off < 0 || off >= data.length) return -1;
            int n = (int) Math.min(len, data.length - off);
            System.arraycopy(data, (int) off, dst, 0, n);
            return n;
        }
    }

    private static Arm64Instruction ins(long addr, int op, String asm) {
        Arm64Instruction in = new Arm64Instruction();
        in.address = addr;
        in.rawBytes = new byte[]{(byte) op, (byte) (op >>> 8), (byte) (op >>> 16), (byte) (op >>> 24)};
        in.opcode = op;
        in.fullAsm = asm;
        in.mnemonic = asm.split(" ")[0].toUpperCase(Locale.ROOT);
        return in;
    }

    private static Arm64Instruction thumb16(long addr, int hw, String asm) {
        Arm64Instruction in = new Arm64Instruction();
        in.address = addr;
        in.isThumb = true;
        in.rawBytes = new byte[]{(byte) hw, (byte) (hw >>> 8)};
        in.fullAsm = asm;
        in.mnemonic = asm.split(" ")[0].toUpperCase(Locale.ROOT);
        return in;
    }

    private static Arm64Instruction thumb32(long addr, int hw1, int hw2, String asm) {
        Arm64Instruction in = new Arm64Instruction();
        in.address = addr;
        in.isThumb = true;
        in.rawBytes = new byte[]{(byte) hw1, (byte) (hw1 >>> 8), (byte) hw2, (byte) (hw2 >>> 8)};
        in.fullAsm = asm;
        in.mnemonic = asm.split(" ")[0].toUpperCase(Locale.ROOT);
        return in;
    }

    private static List<Arm64Instruction> list(Arm64Instruction... items) {
        return new ArrayList<>(Arrays.asList(items));
    }

    @Test
    public void adrpPlusAddShowsAddressAndString() {
        Image img = new Image(0x2000, 0x100).putString(0x2010, "hello world");
        List<Arm64Instruction> l = list(
                ins(0x1000, 0xB0000008, "adrp x8, #0x2000"),   // ADRP x8, +1 page
                ins(0x1004, 0x91004108, "add x8, x8, #0x10"));  // ADD x8, x8, #0x10
        InstructionValueAnnotator.annotate(l, true, img);
        assertNull(l.get(0).note);
        assertEquals("&0x2010 \"hello world\"", l.get(1).note);
    }

    @Test
    public void adrpPlusLdrReadsGlobalValue() {
        Image img = new Image(0x2000, 0x100).putLe(0x2008, 1000, 8);
        List<Arm64Instruction> l = list(
                ins(0x1000, 0xB0000008, "adrp x8, #0x2000"),
                ins(0x1004, 0xF9400500, "ldr x0, [x8, #8]"));
        InstructionValueAnnotator.annotate(l, true, img);
        assertEquals("[&0x2008] = 1000 (0x3E8)", l.get(1).note);
    }

    @Test
    public void adrpPlusLdrInBssStillShowsAddress() {
        Image img = new Image(0x5000, 0x10); // 0x2008 is not file-backed
        List<Arm64Instruction> l = list(
                ins(0x1000, 0xB0000008, "adrp x8, #0x2000"),
                ins(0x1004, 0xF9400500, "ldr x0, [x8, #8]"));
        InstructionValueAnnotator.annotate(l, true, img);
        assertEquals("[&0x2008]", l.get(1).note);
    }

    @Test
    public void movzShowsDecimal() {
        List<Arm64Instruction> l = list(ins(0x1000, 0x52807D00, "mov w0, #0x3e8"));
        InstructionValueAnnotator.annotate(l, true, new Image(0, 1));
        assertEquals("1000 (0x3E8)", l.get(0).note);
    }

    @Test
    public void movzMovkCombinesIntoOneValue() {
        List<Arm64Instruction> l = list(
                ins(0x1000, 0x52824680, "mov w0, #0x1234"),
                ins(0x1004, 0x72A000A0, "movk w0, #0x5, lsl #16"));
        InstructionValueAnnotator.annotate(l, true, new Image(0, 1));
        assertEquals("332340 (0x51234)", l.get(1).note);
    }

    @Test
    public void movzHighHalfShowsFloatReading() {
        List<Arm64Instruction> l = list(ins(0x1000, 0x52A7F008, "mov w8, #0x3f800000"));
        InstructionValueAnnotator.annotate(l, true, new Image(0, 1));
        assertEquals("1065353216 (0x3F800000), f=1.0", l.get(0).note);
    }

    @Test
    public void literalLoadsShowValues() {
        Image img = new Image(0x1000, 0x40).putLe(0x1008, 42, 4).putLe(0x1018, 0x3FC00000L, 4);
        List<Arm64Instruction> l = list(
                ins(0x1000, 0x18000040, "ldr w0, #0x1008"),   // LDR w0, literal +8
                ins(0x1010, 0x1C000040, "ldr s0, #0x1018"));  // LDR s0, literal +8
        InstructionValueAnnotator.annotate(l, true, img);
        assertEquals("= 42 (0x2A)", l.get(0).note);
        assertEquals("= 1.5 (0x3FC00000)", l.get(1).note);
    }

    @Test
    public void callsAndOverwritesDropTrackedRegisters() {
        Image img = new Image(0x2000, 0x100).putString(0x2010, "hello world");
        List<Arm64Instruction> afterCall = list(
                ins(0x1000, 0xB0000008, "adrp x8, #0x2000"),
                ins(0x1004, 0x94000010, "bl #0x1044"),
                ins(0x1008, 0x91004108, "add x8, x8, #0x10"));
        InstructionValueAnnotator.annotate(afterCall, true, img);
        assertNull(afterCall.get(2).note);

        List<Arm64Instruction> overwritten = list(
                ins(0x1000, 0xB0000008, "adrp x8, #0x2000"),
                ins(0x1004, 0xAA0003E8, "mov x8, x0"),
                ins(0x1008, 0x91004108, "add x8, x8, #0x10"));
        InstructionValueAnnotator.annotate(overwritten, true, img);
        assertNull(overwritten.get(2).note);
    }

    @Test
    public void staleRegisterValuesExpire() {
        Image img = new Image(0x2000, 0x100);
        List<Arm64Instruction> l = new ArrayList<>();
        l.add(ins(0x1000, 0xB0000008, "adrp x8, #0x2000"));
        for (int i = 0; i < 20; i++) {
            l.add(ins(0x1004 + 4L * i, 0xD503201F, "nop"));
        }
        l.add(ins(0x1060, 0x91004108, "add x8, x8, #0x10"));
        InstructionValueAnnotator.annotate(l, true, img);
        assertNull(l.get(l.size() - 1).note);
    }

    @Test
    public void arm32LiteralAndMovwMovt() {
        Image img = new Image(0x1000, 0x40).putLe(0x100C, 100, 4);
        List<Arm64Instruction> l = list(
                ins(0x1000, 0xE59F0004, "ldr r0, [pc, #4]"),  // 0x1000 + 8 + 4
                ins(0x1004, 0xE3011234, "movw r1, #0x1234"),
                ins(0x1008, 0xE3401005, "movt r1, #5"));
        InstructionValueAnnotator.annotate(l, false, img);
        assertEquals("= 100 (0x64)", l.get(0).note);
        assertEquals("4660 (0x1234)", l.get(1).note);
        assertEquals("332340 (0x51234)", l.get(2).note);
    }

    @Test
    public void thumbLiteralLoads() {
        Image img = new Image(0x1000, 0x40)
                .putLe(0x100C, 42, 4).putLe(0x1018, 7, 4).putLe(0x1024, 9, 4);
        List<Arm64Instruction> l = list(
                thumb16(0x1000, 0x4902, "ldr r1, [pc, #8]"),             // ((0x1000+4) & ~3) + 8
                thumb32(0x1010, 0xF8DF, 0x2004, "ldr.w r2, [pc, #4]"),   // U=1: ((0x1010+4) & ~3) + 4
                thumb32(0x1024, 0xF85F, 0x2004, "ldr.w r2, [pc, #-4]")); // U=0: ((0x1024+4) & ~3) - 4
        InstructionValueAnnotator.annotate(l, false, img);
        assertEquals("= 42 (0x2A)", l.get(0).note);
        assertEquals("= 7", l.get(1).note);
        assertEquals("= 9", l.get(2).note);
    }

    @Test
    public void thumb2MovwMovt() {
        // MOVW r0,#0x1234 -> F241 2034 ; MOVT r0,#5 -> F2C0 0005
        List<Arm64Instruction> l = list(
                thumb32(0x1000, 0xF241, 0x2034, "movw r0, #0x1234"),
                thumb32(0x1004, 0xF2C0, 0x0005, "movt r0, #5"));
        InstructionValueAnnotator.annotate(l, false, new Image(0, 1));
        assertEquals("4660 (0x1234)", l.get(0).note);
        assertEquals("332340 (0x51234)", l.get(1).note);
    }

    @Test
    public void textDetectionRejectsBinaryAndAcceptsTruncated() {
        Image img = new Image(0x100, 0x100);
        img.put(0x100, new byte[]{1, 2, 3, 4, 5, 6, 0});
        assertNull(InstructionValueAnnotator.textAt(img, 0x100));

        img.putString(0x120, "ab");
        assertNull(InstructionValueAnnotator.textAt(img, 0x120)); // too short

        byte[] longText = new byte[60];
        Arrays.fill(longText, (byte) 'a');
        img.put(0x140, longText);
        assertEquals(48 + 3, InstructionValueAnnotator.textAt(img, 0x140).length());
    }
}
