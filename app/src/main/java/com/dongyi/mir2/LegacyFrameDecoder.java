package com.dongyi.mir2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Incremental decoder for the legacy Mir2 TCP text frame.
 *
 * Wire format: '#' + one decimal sequence digit (1..9) + payload + '!'.
 * The sequence digit is transport metadata and is removed before the payload
 * is passed to DecodeMessagePacket in the original client.
 */
final class LegacyFrameDecoder {
    static final class Result {
        final List<String> payloads;
        final int heartbeatCount;

        Result(List<String> payloads, int heartbeatCount) {
            this.payloads = Collections.unmodifiableList(payloads);
            this.heartbeatCount = heartbeatCount;
        }
    }

    private static final int MAX_BUFFER_CHARS = 1024 * 1024;
    private final StringBuilder pending = new StringBuilder();

    synchronized Result append(CharSequence incoming) {
        if (incoming == null) throw new IllegalArgumentException("incoming is null");
        List<String> frames = new ArrayList<>();
        int heartbeats = 0;

        for (int i = 0; i < incoming.length(); i++) {
            char ch = incoming.charAt(i);
            if (ch == '*') {
                heartbeats++;
                continue;
            }
            pending.append(ch);
            if (pending.length() > MAX_BUFFER_CHARS) {
                // Recover at the next possible frame start instead of allowing
                // an unterminated peer payload to grow without bound.
                int nextStart = pending.lastIndexOf("#");
                if (nextStart >= 0) pending.delete(0, nextStart);
                else pending.setLength(0);
            }
        }

        while (true) {
            int start = pending.indexOf("#");
            if (start < 0) {
                pending.setLength(0);
                break;
            }
            if (start > 0) pending.delete(0, start);
            int end = pending.indexOf("!", 1);
            if (end < 0) break;

            String framed = pending.substring(1, end);
            pending.delete(0, end + 1);
            if (framed.length() < 2) continue;
            char sequence = framed.charAt(0);
            if (sequence < '1' || sequence > '9') continue;
            String payload = framed.substring(1);
            if (!payload.isEmpty()) frames.add(payload);
        }
        return new Result(frames, heartbeats);
    }

    synchronized int pendingChars() {
        return pending.length();
    }

    synchronized void reset() {
        pending.setLength(0);
    }
}
