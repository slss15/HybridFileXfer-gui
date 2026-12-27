/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.net;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pure-Java ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level M, Versions 1..6).
 */
public class QrCodeGenerator {
    // Version 1..6 ECC-M parameters: {size, totalDataBytes, eccPerBlock, numBlocks}
    private static final int[][] VERSION_PARAMS = {
            null,
            {21, 16, 10, 1},
            {25, 28, 16, 1},
            {29, 44, 26, 1},
            {33, 64, 18, 2},
            {37, 86, 24, 2},
            {41, 108, 16, 4}
    };

    private static final int[][] ALIGN_POSITIONS = {
            null,
            {},
            {6, 18},
            {6, 22},
            {6, 26},
            {6, 30},
            {6, 34}
    };

    public static BufferedImage renderQrImage(String text, int pixelSize, Color darkColor, Color lightColor) {
        boolean[][] matrix = encode(text);
        int modules = matrix.length;
        int quiet = 4;
        int totalModules = modules + quiet * 2;
        int scale = Math.max(2, pixelSize / totalModules);
        int imgSize = totalModules * scale;

        BufferedImage img = new BufferedImage(imgSize, imgSize, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = img.createGraphics();
        g2.setColor(lightColor);
        g2.fillRect(0, 0, imgSize, imgSize);
        g2.setColor(darkColor);
        for (int y = 0; y < modules; y++) {
            for (int x = 0; x < modules; x++) {
                if (matrix[y][x]) {
                    g2.fillRect((x + quiet) * scale, (y + quiet) * scale, scale, scale);
                }
            }
        }
        g2.dispose();
        return img;
    }

    public static boolean[][] encode(String text) {
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        int version = -1;
        for (int v = 1; v <= 6; v++) {
            int maxBytes = VERSION_PARAMS[v][1] - 2;
            if (payload.length <= maxBytes) {
                version = v;
                break;
            }
        }
        if (version == -1) {
            throw new IllegalArgumentException("Payload too long for QR v1..v6: " + payload.length);
        }

        int size = VERSION_PARAMS[version][0];
        int dataCodewords = VERSION_PARAMS[version][1];
        int eccPerBlock = VERSION_PARAMS[version][2];
        int numBlocks = VERSION_PARAMS[version][3];

        // 1. Build bit stream: Byte mode (0100) + 8-bit length + UTF-8 bytes
        List<Integer> bits = new ArrayList<>();
        appendBits(bits, 0b0100, 4);
        appendBits(bits, payload.length, 8);
        for (byte b : payload) {
            appendBits(bits, b & 0xFF, 8);
        }
        int capacityBits = dataCodewords * 8;
        int terminatorLen = Math.min(4, capacityBits - bits.size());
        appendBits(bits, 0, terminatorLen);
        while (bits.size() % 8 != 0) {
            bits.add(0);
        }
        int padIdx = 0;
        while (bits.size() < capacityBits) {
            appendBits(bits, (padIdx % 2 == 0) ? 0xEC : 0x11, 8);
            padIdx++;
        }

        byte[] dataBytes = new byte[dataCodewords];
        for (int i = 0; i < dataCodewords; i++) {
            int val = 0;
            for (int b = 0; b < 8; b++) {
                val = (val << 1) | bits.get(i * 8 + b);
            }
            dataBytes[i] = (byte) val;
        }

        // 2. Split into blocks & compute Reed-Solomon ECC
        int blockDataLen = dataCodewords / numBlocks;
        byte[][] dataBlocks = new byte[numBlocks][blockDataLen];
        byte[][] eccBlocks = new byte[numBlocks][eccPerBlock];
        byte[] rsGen = rsGeneratorPoly(eccPerBlock);

        for (int b = 0; b < numBlocks; b++) {
            System.arraycopy(dataBytes, b * blockDataLen, dataBlocks[b], 0, blockDataLen);
            eccBlocks[b] = rsComputeRemainder(dataBlocks[b], rsGen);
        }

        // Interleave data then ECC
        byte[] finalCodewords = new byte[dataCodewords + numBlocks * eccPerBlock];
        int outPos = 0;
        for (int i = 0; i < blockDataLen; i++) {
            for (int b = 0; b < numBlocks; b++) {
                finalCodewords[outPos++] = dataBlocks[b][i];
            }
        }
        for (int i = 0; i < eccPerBlock; i++) {
            for (int b = 0; b < numBlocks; b++) {
                finalCodewords[outPos++] = eccBlocks[b][i];
            }
        }

        // 3. Draw function patterns
        boolean[][] modules = new boolean[size][size];
        boolean[][] isFunction = new boolean[size][size];
        drawFunctionPatterns(version, size, modules, isFunction);

        // 4. Place data bits
        drawCodewords(size, modules, isFunction, finalCodewords);

        // 5. Try all 8 masks and choose lowest penalty
        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        for (int m = 0; m < 8; m++) {
            applyMask(size, modules, isFunction, m);
            drawFormatBits(size, modules, m);
            int penalty = getPenaltyScore(size, modules);
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                bestMask = m;
            }
            applyMask(size, modules, isFunction, m); // revert
        }

        applyMask(size, modules, isFunction, bestMask);
        drawFormatBits(size, modules, bestMask);
        return modules;
    }

    private static void appendBits(List<Integer> bits, int val, int len) {
        for (int i = len - 1; i >= 0; i--) {
            bits.add((val >>> i) & 1);
        }
    }

    private static void drawFunctionPatterns(int version, int size, boolean[][] modules, boolean[][] isFunction) {
        // Timing patterns
        for (int i = 0; i < size; i++) {
            setFunctionModule(modules, isFunction, 6, i, i % 2 == 0);
            setFunctionModule(modules, isFunction, i, 6, i % 2 == 0);
        }
        // Finder patterns
        drawFinderPattern(size, modules, isFunction, 3, 3);
        drawFinderPattern(size, modules, isFunction, size - 4, 3);
        drawFinderPattern(size, modules, isFunction, 3, size - 4);

        // Alignment patterns
        int[] pos = ALIGN_POSITIONS[version];
        for (int py : pos) {
            for (int px : pos) {
                if ((px == 6 && py == 6) || (px == 6 && py == size - 7) || (px == size - 7 && py == 6)) {
                    continue;
                }
                drawAlignmentPattern(modules, isFunction, px, py);
            }
        }

        // Reserve format bits + dark module
        for (int i = 0; i <= 8; i++) {
            if (i != 6) {
                isFunction[8][i] = true;
                isFunction[i][8] = true;
            }
        }
        for (int i = size - 8; i < size; i++) {
            isFunction[8][i] = true;
            isFunction[i][8] = true;
        }
        setFunctionModule(modules, isFunction, 8, size - 8, true);
    }

    private static void drawFinderPattern(int size, boolean[][] modules, boolean[][] isFunction, int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx;
                int y = cy + dy;
                if (x >= 0 && x < size && y >= 0 && y < size) {
                    int dist = Math.max(Math.abs(dx), Math.abs(dy));
                    setFunctionModule(modules, isFunction, x, y, dist != 2 && dist != 4);
                }
            }
        }
    }

    private static void drawAlignmentPattern(boolean[][] modules, boolean[][] isFunction, int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                setFunctionModule(modules, isFunction, cx + dx, cy + dy, dist != 1);
            }
        }
    }

    private static void setFunctionModule(boolean[][] modules, boolean[][] isFunction, int x, int y, boolean dark) {
        modules[y][x] = dark;
        isFunction[y][x] = true;
    }

    private static void drawCodewords(int size, boolean[][] modules, boolean[][] isFunction, byte[] data) {
        int bitIdx = 0;
        int totalBits = data.length * 8;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? (size - 1 - vert) : vert;
                    if (!isFunction[y][x] && bitIdx < totalBits) {
                        modules[y][x] = ((data[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1) != 0;
                        bitIdx++;
                    }
                }
            }
        }
    }

    private static void applyMask(int size, boolean[][] modules, boolean[][] isFunction, int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (isFunction[y][x]) {
                    continue;
                }
                boolean invert;
                switch (mask) {
                    case 0: invert = (x + y) % 2 == 0; break;
                    case 1: invert = y % 2 == 0; break;
                    case 2: invert = x % 3 == 0; break;
                    case 3: invert = (x + y) % 3 == 0; break;
                    case 4: invert = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: invert = (x * y) % 2 + (x * y) % 3 == 0; break;
                    case 6: invert = ((x * y) % 2 + (x * y) % 3) % 2 == 0; break;
                    default: invert = ((x + y) % 2 + (x * y) % 3) % 2 == 0; break;
                }
                if (invert) {
                    modules[y][x] = !modules[y][x];
                }
            }
        }
    }

    private static void drawFormatBits(int size, boolean[][] modules, int mask) {
        // ECC Level M = 00
        int data = mask;
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ (((rem >>> 9) & 1) * 0x537);
        }
        int bits = ((data << 10) | rem) ^ 0x5412;

        // modules[y][x] (row y, col x)
        for (int i = 0; i <= 5; i++) {
            modules[i][8] = ((bits >>> i) & 1) != 0;
        }
        modules[7][8] = ((bits >>> 6) & 1) != 0;
        modules[8][8] = ((bits >>> 7) & 1) != 0;
        modules[8][7] = ((bits >>> 8) & 1) != 0;
        for (int i = 9; i < 15; i++) {
            modules[8][14 - i] = ((bits >>> i) & 1) != 0;
        }

        for (int i = 0; i < 8; i++) {
            modules[8][size - 1 - i] = ((bits >>> i) & 1) != 0;
        }
        for (int i = 8; i < 15; i++) {
            modules[size - 15 + i][8] = ((bits >>> i) & 1) != 0;
        }
        modules[size - 8][8] = true;
    }

    private static int getPenaltyScore(int size, boolean[][] modules) {
        int result = 0;
        for (int y = 0; y < size; y++) {
            boolean runColor = false;
            int runLen = 0;
            for (int x = 0; x < size; x++) {
                if (modules[y][x] == runColor) {
                    runLen++;
                    if (runLen == 5) result += 3;
                    else if (runLen > 5) result += 1;
                } else {
                    runColor = modules[y][x];
                    runLen = 1;
                }
            }
        }
        for (int x = 0; x < size; x++) {
            boolean runColor = false;
            int runLen = 0;
            for (int y = 0; y < size; y++) {
                if (modules[y][x] == runColor) {
                    runLen++;
                    if (runLen == 5) result += 3;
                    else if (runLen > 5) result += 1;
                } else {
                    runColor = modules[y][x];
                    runLen = 1;
                }
            }
        }
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean c = modules[y][x];
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) {
                    result += 3;
                }
            }
        }
        return result;
    }

    private static byte[] rsGeneratorPoly(int degree) {
        byte[] result = new byte[degree];
        result[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < result.length; j++) {
                result[j] = (byte) rsMultiply(result[j] & 0xFF, root);
                if (j + 1 < result.length) {
                    result[j] ^= result[j + 1];
                }
            }
            root = rsMultiply(root, 0x02);
        }
        return result;
    }

    private static byte[] rsComputeRemainder(byte[] data, byte[] divisor) {
        byte[] result = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ result[0]) & 0xFF;
            System.arraycopy(result, 1, result, 0, result.length - 1);
            result[result.length - 1] = 0;
            for (int i = 0; i < result.length; i++) {
                result[i] ^= (byte) rsMultiply(divisor[i] & 0xFF, factor);
            }
        }
        return result;
    }

    private static int rsMultiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }
}
