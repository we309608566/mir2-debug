package com.dongyi.mir2;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public final class LegacySixBitCodecTest {
    @Test
    public void twelveByteDefaultHeaderUsesSixteenCharacters() {
        String header = LegacySixBitCodec.encodeDefaultMessage(
                0x12345678, 2001, 0, 0, 0);
        assertEquals(16, header.length());
        // Golden vector independently derived from the original Delphi
        // Encode6BitBuf OLD-mode bit packing (EDcode.pas).
        assertEquals("ZATp@i@C<<<<<<<<", header);
        byte[] decoded = LegacySixBitCodec.decode(header, 12);
        assertArrayEquals(new byte[] {
                0x78, 0x56, 0x34, 0x12,
                (byte) 0xD1, 0x07, 0, 0, 0, 0, 0, 0
        }, decoded);
    }

    @Test
    public void oldModeCodecRoundTripsAllByteValues() {
        byte[] source = new byte[256];
        for (int i = 0; i < source.length; i++) source[i] = (byte) i;
        String encoded = LegacySixBitCodec.encode(source);
        assertEquals(342, encoded.length());
        assertTrue(Arrays.equals(source,
                LegacySixBitCodec.decode(encoded, source.length)));
    }

    @Test
    public void rejectsTruncatedOrInvalidInput() {
        try {
            LegacySixBitCodec.decode("abc", 12);
            fail("truncated input must fail");
        } catch (IllegalArgumentException expected) { }
        try {
            LegacySixBitCodec.decode("!!!!!!!!!!!!!!!!!", 12);
            fail("invalid characters must fail");
        } catch (IllegalArgumentException expected) { }
    }
}
