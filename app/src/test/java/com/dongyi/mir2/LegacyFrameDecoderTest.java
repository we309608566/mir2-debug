package com.dongyi.mir2;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public final class LegacyFrameDecoderTest {
    @Test
    public void keepsIncompleteFrameUntilNextTcpChunk() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        LegacyFrameDecoder.Result first = decoder.append("#payload");
        assertTrue(first.payloads.isEmpty());
        assertEquals(8, decoder.pendingChars());

        LegacyFrameDecoder.Result second = decoder.append("!");
        assertEquals(Arrays.asList("payload"), second.payloads);
        assertEquals(0, decoder.pendingChars());
    }

    @Test
    public void extractsSeveralInboundFramesWithoutOutboundSequenceAssumption() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        LegacyFrameDecoder.Result result = decoder.append(
                "#first!#second!#third!");
        assertEquals(Arrays.asList("first", "second", "third"), result.payloads);
    }

    @Test
    public void discardsNoiseBeforeFrameAndPreservesFramePayloadExactly() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        LegacyFrameDecoder.Result result = decoder.append(
                "noise#0payload!");
        assertEquals(Arrays.asList("0payload"), result.payloads);
    }

    @Test
    public void removesAndReportsOnlyFirstHeartbeatPerTcpChunk() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        LegacyFrameDecoder.Result result = decoder.append("*#hello*!*!");
        assertEquals(1, result.heartbeatCount);
        assertEquals(Arrays.asList("hello*"), result.payloads);
    }

    @Test
    public void resetDropsPendingPartialFrame() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        decoder.append("#partial");
        decoder.reset();
        assertEquals(0, decoder.pendingChars());
        assertEquals(Arrays.asList("fresh"), decoder.append("#fresh!").payloads);
    }
}
