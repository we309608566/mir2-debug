package com.dongyi.mir2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Incremental decoder for the legacy Mir2 client receive path.
 *
 * The original client removes at most the first '*' from each ReceiveText
 * chunk (and echoes one heartbeat), then extracts '#' ... '!' frames.
 * Unlike outbound SendSocket frames, inbound frames do not have a sequence
 * digit stripped before DecodeMessagePacket receives the payload.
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
        int heartbeat = 0;

        for (int i = 0; i < incoming.length(); i++) {
            char ch = incoming.charAt(i);
            // Mirrors CSocketRead: remove only the first heartbeat marker in
            // this receive chunk; subsequent '*' characters remain data.
            if (ch == '*' && heartbeat == 0) {
                heartbeat = 1;
                continue;
            }
            pending.append(ch);
            if (pending.length() > MAX_BUFFER_CHARS) {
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

            String payload = pending.substring(1, end);
            pending.delete(0, end + 1);
            if (!payload.isEmpty()) frames.add(payload);
        }
        return new Result(frames, heartbeat);
    }

    synchronized int pendingChars() {
        return pending.length();
    }

    synchronized void reset() {
        pending.setLength(0);
    }
}
