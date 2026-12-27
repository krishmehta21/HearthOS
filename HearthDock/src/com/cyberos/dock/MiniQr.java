package com.cyberos.dock;

import android.graphics.Bitmap;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Zero-dependency ISO/IEC 18004 QR Code encoder & crisp Bitmap renderer.
 * Supports Byte mode, Versions 1-4 (ECC Level M, and V4 Level L fallback),
 * real GF(256) Reed-Solomon (poly 0x11D), BCH(15,5) format info, 8-mask penalty
 * scoring, and a 4-module quiet zone.
 */
public final class MiniQr {

    private static final int QUIET_ZONE = 4;

    // Version table: {version, totalCodewords, ecCodewordsPerBlock, numBlocks, eccModeBits (M=0, L=1)}
    // Byte mode max bytes = (totalCodewords - ecPerBlock * numBlocks) - 2 (4-bit mode + 8-bit len + 4-bit term = 2 bytes)
    private static final int[][] SPECS = {
            // V1-M: 26 total, 10 EC, 1 block -> 16 data cw -> max 14 bytes
            {1, 26, 10, 1, 0},
            // V2-M: 44 total, 16 EC, 1 block -> 28 data cw -> max 26 bytes
            {2, 44, 16, 1, 0},
            // V3-M: 70 total, 26 EC, 1 block -> 44 data cw -> max 42 bytes
            {3, 70, 26, 1, 0},
            // V4-M: 100 total, 18 EC, 2 blocks -> 64 data cw -> max 62 bytes
            {4, 100, 18, 2, 0},
            // V4-L: 110 total, 15 EC, 2 blocks -> 80 data cw -> max 78 bytes
            {4, 110, 15, 2, 1},
    };

    private static final int[] ALIGN_CENTER = {0, 0, 18, 22, 26};

    private static final int[] GF_EXP = new int[512];
    private static final int[] GF_LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            GF_EXP[i] = x;
            GF_LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) {
                x ^= 0x11D;
            }
        }
        for (int i = 255; i < 512; i++) {
            GF_EXP[i] = GF_EXP[i - 255];
        }
    }

    private MiniQr() {
    }

    /**
     * Encodes the given UTF-8 text into a QR matrix including a 4-module quiet zone.
     * {@code true} represents a dark module; {@code false} represents a light module.
     */
    public static boolean[][] encode(final String text) {
        byte[] utf8 = (text != null ? text : "").getBytes(StandardCharsets.UTF_8);

        int[] spec = null;
        for (int[] s : SPECS) {
            int dataCw = s[1] - s[2] * s[3];
            int maxBytes = dataCw - 2; // 4-bit mode + 8-bit count + >=4-bit terminator fits in 2 bytes
            if (utf8.length <= maxBytes) {
                spec = s;
                break;
            }
        }
        if (spec == null) {
            throw new IllegalArgumentException("Input too long for MiniQr V1-V4: " + utf8.length + " bytes");
        }

        int version = spec[0];
        int totalCw = spec[1];
        int ecPerBlock = spec[2];
        int numBlocks = spec[3];
        int eccBits = spec[4];
        int dataCw = totalCw - ecPerBlock * numBlocks;

        // 1. Build data codewords (Byte mode: 0100 + 8-bit length + UTF-8 bytes + terminator + pad)
        byte[] data = buildDataCodewords(utf8, dataCw);

        // 2. Reed-Solomon ECC & interleaving
        byte[] finalStream = buildEccAndInterleave(data, ecPerBlock, numBlocks, totalCw);

        // 3. Place function patterns
        int size = version * 4 + 17;
        boolean[][] modules = new boolean[size][size];
        boolean[][] isFunction = new boolean[size][size];
        drawFunctionPatterns(version, size, modules, isFunction);

        // 4. Place data + ECC bits in zigzag order
        placeCodewords(finalStream, size, modules, isFunction);

        // 5. Evaluate all 8 mask patterns and pick lowest penalty
        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] cand = copyMatrix(modules, size);
            applyMask(cand, isFunction, size, mask);
            drawFormatBits(cand, size, eccBits, mask);
            int pen = computePenalty(cand, size);
            if (pen < bestPenalty) {
                bestPenalty = pen;
                bestMask = mask;
            }
        }

        applyMask(modules, isFunction, size, bestMask);
        drawFormatBits(modules, size, eccBits, bestMask);

        // 6. Wrap with 4-module quiet zone
        int outSize = size + QUIET_ZONE * 2;
        boolean[][] out = new boolean[outSize][outSize];
        for (int r = 0; r < size; r++) {
            System.arraycopy(modules[r], 0, out[r + QUIET_ZONE], QUIET_ZONE, size);
        }
        return out;
    }

    /**
     * Renders the QR code to a crisp ARGB_8888 Bitmap with integer nearest-neighbor scaling.
     */
    public static Bitmap render(final String text, final int sizePx, final int fgColor, final int bgColor) {
        int pxSize = Math.max(sizePx, 64);
        boolean[][] mat = encode(text);
        int matSize = mat.length;

        int[] pixels = new int[pxSize * pxSize];
        for (int y = 0; y < pxSize; y++) {
            int mr = (y * matSize) / pxSize;
            boolean[] row = mat[mr];
            int rowOff = y * pxSize;
            for (int x = 0; x < pxSize; x++) {
                int mc = (x * matSize) / pxSize;
                pixels[rowOff + x] = row[mc] ? fgColor : bgColor;
            }
        }
        Bitmap bmp = Bitmap.createBitmap(pxSize, pxSize, Bitmap.Config.ARGB_8888);
        bmp.setPixels(pixels, 0, pxSize, 0, 0, pxSize, pxSize);
        return bmp;
    }

    private static byte[] buildDataCodewords(byte[] utf8, int dataCw) {
        int totalBits = dataCw * 8;
        byte[] out = new byte[dataCw];
        int bitPos = 0;

        // Mode indicator: Byte mode = 0100 (4 bits)
        bitPos = appendBits(out, bitPos, 0b0100, 4);
        // Character count indicator: 8 bits for V1-V9 Byte mode
        bitPos = appendBits(out, bitPos, utf8.length, 8);
        // Payload bytes
        for (byte b : utf8) {
            bitPos = appendBits(out, bitPos, b & 0xFF, 8);
        }
        // Terminator (up to 4 zero bits)
        int termLen = Math.min(4, totalBits - bitPos);
        bitPos += termLen;
        // Pad to byte boundary
        int rem = bitPos & 7;
        if (rem != 0) {
            bitPos += (8 - rem);
        }
        // Alternating pad codewords 0xEC, 0x11
        int byteIdx = bitPos >>> 3;
        boolean even = true;
        while (byteIdx < dataCw) {
            out[byteIdx++] = (byte) (even ? 0xEC : 0x11);
            even = !even;
        }
        return out;
    }

    private static int appendBits(byte[] buf, int bitPos, int val, int numBits) {
        for (int i = numBits - 1; i >= 0; i--) {
            if (((val >>> i) & 1) != 0) {
                buf[bitPos >>> 3] |= (byte) (1 << (7 - (bitPos & 7)));
            }
            bitPos++;
        }
        return bitPos;
    }

    private static byte[] buildEccAndInterleave(byte[] data, int ecPerBlock, int numBlocks, int totalCw) {
        int blockDataLen = data.length / numBlocks;
        byte[] gen = rsGenerator(ecPerBlock);

        byte[][] dataBlocks = new byte[numBlocks][blockDataLen];
        byte[][] ecBlocks = new byte[numBlocks][ecPerBlock];

        for (int b = 0; b < numBlocks; b++) {
            System.arraycopy(data, b * blockDataLen, dataBlocks[b], 0, blockDataLen);
            ecBlocks[b] = rsRemainder(dataBlocks[b], gen);
        }

        byte[] result = new byte[totalCw];
        int idx = 0;
        for (int i = 0; i < blockDataLen; i++) {
            for (int b = 0; b < numBlocks; b++) {
                result[idx++] = dataBlocks[b][i];
            }
        }
        for (int i = 0; i < ecPerBlock; i++) {
            for (int b = 0; b < numBlocks; b++) {
                result[idx++] = ecBlocks[b][i];
            }
        }
        return result;
    }

    private static byte[] rsGenerator(int degree) {
        byte[] poly = new byte[degree];
        poly[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                poly[j] = (byte) gfMul(poly[j] & 0xFF, root);
                if (j + 1 < degree) {
                    poly[j] ^= poly[j + 1];
                }
            }
            root = gfMul(root, 2);
        }
        return poly;
    }

    private static byte[] rsRemainder(byte[] data, byte[] gen) {
        int ecLen = gen.length;
        byte[] rem = new byte[ecLen];
        for (byte b : data) {
            int factor = (b ^ rem[0]) & 0xFF;
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int i = 0; i < ecLen; i++) {
                rem[i] ^= (byte) gfMul(gen[i] & 0xFF, factor);
            }
        }
        return rem;
    }

    private static int gfMul(int a, int b) {
        if (a == 0 || b == 0) return 0;
        return GF_EXP[GF_LOG[a] + GF_LOG[b]];
    }

    private static void drawFunctionPatterns(int version, int size, boolean[][] m, boolean[][] fn) {
        // 3 Finder patterns + 1-module separators
        drawFinder(0, 0, size, m, fn);
        drawFinder(size - 7, 0, size, m, fn);
        drawFinder(0, size - 7, size, m, fn);

        // Alignment pattern for V2..V4 (single center at (ALIGN_CENTER[version], ALIGN_CENTER[version]))
        if (version >= 2) {
            int c = ALIGN_CENTER[version];
            drawAlignment(c, c, m, fn);
        }

        // Timing patterns (row 6 and col 6)
        for (int i = 8; i < size - 8; i++) {
            boolean dark = (i % 2 == 0);
            m[6][i] = dark;
            fn[6][i] = true;
            m[i][6] = dark;
            fn[i][6] = true;
        }

        // Dark module
        m[size - 8][8] = true;
        fn[size - 8][8] = true;

        // Reserve format info areas so data placement skips them
        for (int i = 0; i < 9; i++) {
            if (i != 6) {
                fn[8][i] = true;
                fn[i][8] = true;
            }
        }
        for (int i = size - 8; i < size; i++) {
            fn[8][i] = true;
        }
        for (int i = size - 7; i < size; i++) {
            fn[i][8] = true;
        }
    }

    private static void drawFinder(int topR, int leftC, int size, boolean[][] m, boolean[][] fn) {
        for (int dr = -1; dr <= 7; dr++) {
            int r = topR + dr;
            if (r < 0 || r >= size) continue;
            for (int dc = -1; dc <= 7; dc++) {
                int c = leftC + dc;
                if (c < 0 || c >= size) continue;
                boolean inFinder = (dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6);
                boolean dark = inFinder && (dr == 0 || dr == 6 || dc == 0 || dc == 6
                        || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4));
                m[r][c] = dark;
                fn[r][c] = true;
            }
        }
    }

    private static void drawAlignment(int cr, int cc, boolean[][] m, boolean[][] fn) {
        for (int dr = -2; dr <= 2; dr++) {
            for (int dc = -2; dc <= 2; dc++) {
                boolean dark = (Math.abs(dr) == 2 || Math.abs(dc) == 2 || (dr == 0 && dc == 0));
                m[cr + dr][cc + dc] = dark;
                fn[cr + dr][cc + dc] = true;
            }
        }
    }

    private static void placeCodewords(byte[] stream, int size, boolean[][] m, boolean[][] fn) {
        int bitIdx = 0;
        int totalBits = stream.length * 8;
        boolean upward = true;

        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            for (int step = 0; step < size; step++) {
                int r = upward ? (size - 1 - step) : step;
                for (int dx = 0; dx < 2; dx++) {
                    int c = right - dx;
                    if (!fn[r][c]) {
                        boolean dark = false;
                        if (bitIdx < totalBits) {
                            dark = ((stream[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1) != 0;
                            bitIdx++;
                        }
                        m[r][c] = dark;
                    }
                }
            }
            upward = !upward;
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] fn, int size, int mask) {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (fn[r][c]) continue;
                boolean invert;
                switch (mask) {
                    case 0:
                        invert = ((r + c) & 1) == 0;
                        break;
                    case 1:
                        invert = (r & 1) == 0;
                        break;
                    case 2:
                        invert = (c % 3) == 0;
                        break;
                    case 3:
                        invert = ((r + c) % 3) == 0;
                        break;
                    case 4:
                        invert = (((r / 2) + (c / 3)) & 1) == 0;
                        break;
                    case 5:
                        invert = ((r * c) % 2 + (r * c) % 3) == 0;
                        break;
                    case 6:
                        invert = (((r * c) % 2 + (r * c) % 3) & 1) == 0;
                        break;
                    default:
                        invert = (((r + c) % 2 + (r * c) % 3) & 1) == 0;
                        break;
                }
                if (invert) {
                    m[r][c] = !m[r][c];
                }
            }
        }
    }

    private static void drawFormatBits(boolean[][] m, int size, int eccBits, int mask) {
        int data = (eccBits << 3) | mask;
        int rem = data << 10;
        for (int i = 14; i >= 10; i--) {
            if (((rem >>> i) & 1) != 0) {
                rem ^= (0x537 << (i - 10));
            }
        }
        int bits = ((data << 10) | rem) ^ 0x5412;

        // Copy 1: around top-left finder
        for (int i = 0; i <= 5; i++) {
            m[8][i] = getBit(bits, 14 - i);
        }
        m[8][7] = getBit(bits, 8);
        m[8][8] = getBit(bits, 7);
        m[7][8] = getBit(bits, 6);
        for (int i = 9; i <= 14; i++) {
            m[14 - i][8] = getBit(bits, 14 - i);
        }

        // Copy 2: bottom-left & top-right
        for (int i = 0; i <= 6; i++) {
            m[size - 1 - i][8] = getBit(bits, 14 - i);
        }
        for (int i = 7; i <= 14; i++) {
            m[8][size - 15 + i] = getBit(bits, 14 - i);
        }
    }

    private static boolean getBit(int val, int bit) {
        return ((val >>> bit) & 1) != 0;
    }

    private static boolean[][] copyMatrix(boolean[][] src, int size) {
        boolean[][] dst = new boolean[size][size];
        for (int r = 0; r < size; r++) {
            dst[r] = Arrays.copyOf(src[r], size);
        }
        return dst;
    }

    private static int computePenalty(boolean[][] m, int size) {
        int penalty = 0;

        // N1: 5+ consecutive same-colored modules in row or column
        for (int r = 0; r < size; r++) {
            int run = 1;
            for (int c = 1; c < size; c++) {
                if (m[r][c] == m[r][c - 1]) {
                    run++;
                    if (run == 5) penalty += 3;
                    else if (run > 5) penalty += 1;
                } else {
                    run = 1;
                }
            }
        }
        for (int c = 0; c < size; c++) {
            int run = 1;
            for (int r = 1; r < size; r++) {
                if (m[r][c] == m[r - 1][c]) {
                    run++;
                    if (run == 5) penalty += 3;
                    else if (run > 5) penalty += 1;
                } else {
                    run = 1;
                }
            }
        }

        // N2: 2x2 blocks of same color
        for (int r = 0; r < size - 1; r++) {
            for (int c = 0; c < size - 1; c++) {
                boolean v = m[r][c];
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) {
                    penalty += 3;
                }
            }
        }

        // N3: 1:1:3:1:1 finder-like pattern with 4-light quiet before or after
        for (int r = 0; r < size; r++) {
            for (int c = 0; c <= size - 11; c++) {
                if (matchesN3Row(m, r, c)) {
                    penalty += 40;
                }
            }
        }
        for (int c = 0; c < size; c++) {
            for (int r = 0; r <= size - 11; r++) {
                if (matchesN3Col(m, r, c)) {
                    penalty += 40;
                }
            }
        }

        // N4: dark module ratio deviation from 50%
        int darkCount = 0;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (m[r][c]) darkCount++;
            }
        }
        int total = size * size;
        int k = Math.abs(darkCount * 20 - total * 10) / total;
        penalty += k * 10;

        return penalty;
    }

    private static boolean matchesN3Row(boolean[][] m, int r, int c) {
        // 10111010000 or 00001011101
        boolean a = m[r][c] && !m[r][c + 1] && m[r][c + 2] && m[r][c + 3] && m[r][c + 4]
                && !m[r][c + 5] && m[r][c + 6] && !m[r][c + 7] && !m[r][c + 8] && !m[r][c + 9] && !m[r][c + 10];
        if (a) return true;
        return !m[r][c] && !m[r][c + 1] && !m[r][c + 2] && !m[r][c + 3]
                && m[r][c + 4] && !m[r][c + 5] && m[r][c + 6] && m[r][c + 7] && m[r][c + 8] && !m[r][c + 9] && m[r][c + 10];
    }

    private static boolean matchesN3Col(boolean[][] m, int r, int c) {
        boolean a = m[r][c] && !m[r + 1][c] && m[r + 2][c] && m[r + 3][c] && m[r + 4][c]
                && !m[r + 5][c] && m[r + 6][c] && !m[r + 7][c] && !m[r + 8][c] && !m[r + 9][c] && !m[r + 10][c];
        if (a) return true;
        return !m[r][c] && !m[r + 1][c] && !m[r + 2][c] && !m[r + 3][c]
                && m[r + 4][c] && !m[r + 5][c] && m[r + 6][c] && m[r + 7][c] && m[r + 8][c] && !m[r + 9][c] && m[r + 10][c];
    }
}
