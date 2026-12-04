package com.dongyi.mir2;

/**
 * Models the original multi-endpoint login session without tying it to a
 * particular socket implementation. Each endpoint is supplied by a validated
 * server response; Android must not silently reuse the auth socket as the
 * character or game socket.
 */
final class LegacyLoginSession {
    enum Phase {
        DISCONNECTED,
        AUTH_CONNECTED,
        AUTHENTICATED,
        CHARACTER_SERVER_ASSIGNED,
        CHARACTER_CONNECTED,
        CHARACTER_DOOR_OPENING,
        CHARACTER_DOOR_OPENED,
        CHARACTERS_RECEIVED,
        GAME_SERVER_ASSIGNED,
        GAME_CONNECTED,
        NOTICE_PENDING,
        PLAYING
    }

    static final class Endpoint {
        final String host;
        final int port;

        Endpoint(String host, int port) {
            if (host == null || host.trim().isEmpty()) {
                throw new IllegalArgumentException("Server host is empty");
            }
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("Server port is out of range");
            }
            this.host = host.trim();
            this.port = port;
        }
    }

    private Phase phase = Phase.DISCONNECTED;
    private Endpoint characterEndpoint;
    private Endpoint gameEndpoint;
    private String certification;
    private int doorFrame;

    static final int CHARACTER_DOOR_FRAME_COUNT = 10;
    static final long CHARACTER_DOOR_FRAME_INTERVAL_MS = 300L;

    synchronized Phase phase() { return phase; }
    synchronized Endpoint characterEndpoint() { return characterEndpoint; }
    synchronized Endpoint gameEndpoint() { return gameEndpoint; }
    synchronized String certification() { return certification; }
    synchronized int doorFrame() { return doorFrame; }

    synchronized void authConnected() {
        require(Phase.DISCONNECTED);
        phase = Phase.AUTH_CONNECTED;
    }

    synchronized void authenticationAccepted() {
        require(Phase.AUTH_CONNECTED);
        phase = Phase.AUTHENTICATED;
    }

    synchronized void characterServerAssigned(Endpoint endpoint, String cert) {
        require(Phase.AUTHENTICATED);
        if (endpoint == null) throw new IllegalArgumentException("Character endpoint missing");
        if (cert == null || cert.isEmpty()) throw new IllegalArgumentException("Certification missing");
        characterEndpoint = endpoint;
        certification = cert;
        phase = Phase.CHARACTER_SERVER_ASSIGNED;
    }

    synchronized void characterServerConnected() {
        require(Phase.CHARACTER_SERVER_ASSIGNED);
        phase = Phase.CHARACTER_CONNECTED;
    }

    /** The original client opens the stone gate after the character-server socket connects. */
    synchronized void beginCharacterDoorOpening() {
        require(Phase.CHARACTER_CONNECTED);
        doorFrame = 0;
        phase = Phase.CHARACTER_DOOR_OPENING;
    }

    /** Advance exactly one original gate frame; character query is blocked until frame 10. */
    synchronized boolean advanceCharacterDoorFrame() {
        require(Phase.CHARACTER_DOOR_OPENING);
        if (doorFrame < CHARACTER_DOOR_FRAME_COUNT) doorFrame++;
        if (doorFrame == CHARACTER_DOOR_FRAME_COUNT) {
            phase = Phase.CHARACTER_DOOR_OPENED;
            return true;
        }
        return false;
    }

    synchronized void charactersReceived() {
        require(Phase.CHARACTER_DOOR_OPENED);
        phase = Phase.CHARACTERS_RECEIVED;
    }

    synchronized void characterSelected(Endpoint endpoint) {
        require(Phase.CHARACTERS_RECEIVED);
        if (endpoint == null) throw new IllegalArgumentException("Game endpoint missing");
        gameEndpoint = endpoint;
        phase = Phase.GAME_SERVER_ASSIGNED;
    }

    synchronized void gameServerConnected() {
        require(Phase.GAME_SERVER_ASSIGNED);
        phase = Phase.GAME_CONNECTED;
    }

    synchronized void noticePresented() {
        require(Phase.GAME_CONNECTED);
        phase = Phase.NOTICE_PENDING;
    }

    synchronized void noticeConfirmed() {
        require(Phase.NOTICE_PENDING);
        phase = Phase.PLAYING;
    }

    private void require(Phase expected) {
        if (phase != expected) {
            throw new IllegalStateException("Expected " + expected + " but was " + phase);
        }
    }
}
