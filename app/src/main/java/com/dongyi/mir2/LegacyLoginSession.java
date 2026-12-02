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

    synchronized Phase phase() { return phase; }
    synchronized Endpoint characterEndpoint() { return characterEndpoint; }
    synchronized Endpoint gameEndpoint() { return gameEndpoint; }
    synchronized String certification() { return certification; }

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

    synchronized void charactersReceived() {
        require(Phase.CHARACTER_CONNECTED);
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
