package com.dongyi.mir2;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public final class LegacyFrameDecoderTest {
    @Test
    public void keepsIncompleteFrameUntilNextTcpChunk() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        LegacyFrameDecoder.Result first = decoder.append("#1payload");
        assertTrue(first.payloads.isEmpty());
        assertEquals(9, decoder.pendingChars());

        LegacyFrameDecoder.Result second = decoder.append("!");
        assertEquals(Arrays.asList("payload"), second.payloads);
        assertEquals(0, decoder.pendingChars());
    }

    @Test
    public void extractsSeveralFramesFromOneTcpChunk() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        LegacyFrameDecoder.Result result = decoder.append(
                "#1first!#2second!#9third!");
        assertEquals(Arrays.asList("first", "second", "third"), result.payloads);
    }

    @Test
    public void discardsNoiseAndInvalidSequenceFrames() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        LegacyFrameDecoder.Result result = decoder.append(
                "noise#0bad!#xignored!#3valid!");
        assertEquals(Arrays.asList("valid"), result.payloads);
    }

    @Test
    public void countsHeartbeatsWithoutPollutingFramePayload() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        LegacyFrameDecoder.Result result = decoder.append("*#4hello*!*!");
        assertEquals(3, result.heartbeatCount);
        assertEquals(Arrays.asList("hello"), result.payloads);
    }

    @Test
    public void resetDropsPendingPartialFrame() {
        LegacyFrameDecoder decoder = new LegacyFrameDecoder();
        decoder.append("#5partial");
        decoder.reset();
        assertEquals(0, decoder.pendingChars());
        assertEquals(Arrays.asList("fresh"), decoder.append("#1fresh!").payloads);
    }
}
