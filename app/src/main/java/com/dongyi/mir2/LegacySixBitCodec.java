package com.dongyi.mir2;

import java.io.ByteArrayOutputStream;

/**
 * Legacy Mir2 OLD-mode six-bit transport encoding from MirClient/EDcode.pas.
 * This is only the byte codec; packet framing and command payload layouts are
 * deliberately handled by separate protocol layers.
 */
final class LegacySixBitCodec {
    private static final int OFFSET = 0x3C;
    private static final int MAX_VALUE = 0x3F;

    private LegacySixBitCodec() { }

    static String encode(byte[] source) {
        if (source == null) throw new IllegalArgumentException("source is null");
        StringBuilder out = new StringBuilder((source.length * 8 + 5) / 6);
        int accumulator = 0;
        int bitCount = 0;
        for (byte value : source) {
            accumulator = (accumulator << 8) | (value & 0xFF);
            bitCount += 8;
            while (bitCount >= 6) {
                bitCount -= 6;
                out.append((char) (OFFSET + ((accumulator >>> bitCount) & MAX_VALUE)));
            }
        }
        if (bitCount > 0) {
            out.append((char) (OFFSET + ((accumulator << (6 - bitCount)) & MAX_VALUE)));
        }
        return out.toString();
    }

    static byte[] decode(String encoded, int expectedLength) {
        if (encoded == null) throw new IllegalArgumentException("encoded is null");
        if (expectedLength < 0) throw new IllegalArgumentException("negative output length");
        int requiredChars = (expectedLength * 8 + 5) / 6;
        if (encoded.length() < requiredChars) {
            throw new IllegalArgumentException("truncated six-bit input");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(expectedLength);
        int accumulator = 0;
        int bitCount = 0;
        for (int i = 0; i < encoded.length() && out.size() < expectedLength; i++) {
            int value = encoded.charAt(i) - OFFSET;
            if (value < 0 || value > MAX_VALUE) {
                throw new IllegalArgumentException("invalid six-bit character at " + i);
            }
            accumulator = (accumulator << 6) | value;
            bitCount += 6;
            while (bitCount >= 8 && out.size() < expectedLength) {
                bitCount -= 8;
                out.write((accumulator >>> bitCount) & 0xFF);
            }
        }
        byte[] result = out.toByteArray();
        if (result.length != expectedLength) {
            throw new IllegalArgumentException("decoded length mismatch");
        }
        return result;
    }

    static String encodeDefaultMessage(int recog, int ident, int param, int tag, int series) {
        byte[] header = new byte[12];
        putIntLE(header, 0, recog);
        putShortLE(header, 4, ident);
        putShortLE(header, 6, param);
        putShortLE(header, 8, tag);
        putShortLE(header, 10, series);
        String encoded = encode(header);
        if (encoded.length() != 16) {
            throw new IllegalStateException("Mir2 default header must encode to 16 chars");
        }
        return encoded;
    }

    private static void putIntLE(byte[] target, int offset, int value) {
        target[offset] = (byte) value;
        target[offset + 1] = (byte) (value >>> 8);
        target[offset + 2] = (byte) (value >>> 16);
        target[offset + 3] = (byte) (value >>> 24);
    }

    private static void putShortLE(byte[] target, int offset, int value) {
        target[offset] = (byte) value;
        target[offset + 1] = (byte) (value >>> 8);
    }
}
