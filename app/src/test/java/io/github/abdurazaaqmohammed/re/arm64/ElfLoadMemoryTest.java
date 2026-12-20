package io.github.abdurazaaqmohammed.re.arm64;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;

/** Virtual-address to file-byte mapping used by the inline value notes. */
public class ElfLoadMemoryTest {

    @Test
    public void readsThroughLoadSegmentsAndStopsAtTheirEnd() throws IOException {
        File f = File.createTempFile("elfmem", ".bin");
        try {
            byte[] data = new byte[0x40];
            for (int i = 0; i < data.length; i++) data[i] = (byte) i;
            Files.write(f.toPath(), data);
            try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
                // vaddr 0x1000 -> file offset 0x10, 0x20 bytes file-backed (rest would be .bss)
                ElfLoadMemory mem = new ElfLoadMemory(raf, new long[][]{{0x1000, 0x10, 0x20}});

                byte[] dst = new byte[4];
                assertEquals(4, mem.read(0x1004, dst, 4));
                assertArrayEquals(new byte[]{0x14, 0x15, 0x16, 0x17}, dst);

                // Clipped at the end of the file-backed part of the segment
                byte[] tail = new byte[8];
                assertEquals(2, mem.read(0x101E, tail, 8));
                assertEquals(0x2E, tail[0]);
                assertEquals(0x2F, tail[1]);

                assertEquals(-1, mem.read(0x1020, dst, 4)); // .bss / past filesz
                assertEquals(-1, mem.read(0x500, dst, 4));  // unmapped
            }
        } finally {
            f.delete();
        }
    }
}
