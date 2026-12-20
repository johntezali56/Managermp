package io.github.abdurazaaqmohammed.re.arm64;

import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * {@link InstructionValueAnnotator.Memory} backed by an ELF file and its PT_LOAD segments, so a
 * virtual address is resolved to the bytes stored in the file. Addresses in zero-filled (.bss)
 * space or outside every segment are reported as not backed.
 */
public final class ElfLoadMemory implements InstructionValueAnnotator.Memory {

    private final RandomAccessFile raf;
    /** Each entry: {vaddr, fileOffset, fileSize}. */
    private final long[][] segments;

    public ElfLoadMemory(RandomAccessFile raf, long[][] segments) {
        this.raf = raf;
        this.segments = segments == null ? new long[0][] : segments;
    }

    @Override
    public int read(long vaddr, byte[] dst, int len) {
        for (long[] seg : segments) {
            long start = seg[0];
            long end = start + seg[2];
            if (vaddr < start || vaddr >= end) continue;
            int n = (int) Math.min(len, end - vaddr);
            try {
                raf.seek(seg[1] + (vaddr - start));
                int total = 0;
                while (total < n) {
                    int r = raf.read(dst, total, n - total);
                    if (r < 0) break;
                    total += r;
                }
                return total;
            } catch (IOException e) {
                return -1;
            }
        }
        return -1;
    }
}
