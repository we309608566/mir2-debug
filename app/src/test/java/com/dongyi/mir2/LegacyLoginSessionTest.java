package com.dongyi.mir2;

import org.junit.Test;
import static org.junit.Assert.*;

public final class LegacyLoginSessionTest {
    @Test
    public void requiresThreeLogicalEndpointsAndNoticeHandshake() {
        LegacyLoginSession session = new LegacyLoginSession();
        LegacyLoginSession.Endpoint character =
                new LegacyLoginSession.Endpoint("10.0.0.2", 7000);
        LegacyLoginSession.Endpoint game =
                new LegacyLoginSession.Endpoint("10.0.0.3", 7100);

        session.authConnected();
        session.authenticationAccepted();
        session.characterServerAssigned(character, "cert-token");
        assertSame(character, session.characterEndpoint());
        openCharacterDoor(session);
        session.charactersReceived();
        session.characterSelected(game);
        assertSame(game, session.gameEndpoint());
        session.gameServerConnected();
        session.noticePresented();
        assertEquals(LegacyLoginSession.Phase.NOTICE_PENDING, session.phase());
        session.noticeConfirmed();
        assertEquals(LegacyLoginSession.Phase.PLAYING, session.phase());
    }

    @Test
    public void cannotSkipCharacterServer() {
        LegacyLoginSession session = new LegacyLoginSession();
        session.authConnected();
        session.authenticationAccepted();
        try {
            session.characterSelected(new LegacyLoginSession.Endpoint("localhost", 7100));
            fail("Must not jump from auth directly to game");
        } catch (IllegalStateException expected) {
            assertEquals(LegacyLoginSession.Phase.AUTHENTICATED, session.phase());
        }
    }

    @Test
    public void rejectsInvalidServerPort() {
        try {
            new LegacyLoginSession.Endpoint("localhost", 70000);
            fail("Invalid port must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("port"));
        }
    }

    @Test
    public void cannotEnterPlayBeforeNoticeConfirmation() {
        LegacyLoginSession session = new LegacyLoginSession();
        session.authConnected();
        session.authenticationAccepted();
        session.characterServerAssigned(
                new LegacyLoginSession.Endpoint("localhost", 7000), "cert");
        openCharacterDoor(session);
        session.charactersReceived();
        session.characterSelected(
                new LegacyLoginSession.Endpoint("localhost", 7100));
        session.gameServerConnected();
        try {
            session.noticeConfirmed();
            fail("Notice must be presented before confirmation");
        } catch (IllegalStateException expected) {
            assertEquals(LegacyLoginSession.Phase.GAME_CONNECTED, session.phase());
        }
    }
    private static void openCharacterDoor(LegacyLoginSession session) {
        session.characterServerConnected();
        session.beginCharacterDoorOpening();
        for (int frame = 1; frame <= LegacyLoginSession.CHARACTER_DOOR_FRAME_COUNT; frame++) {
            boolean finished = session.advanceCharacterDoorFrame();
            assertEquals(frame == LegacyLoginSession.CHARACTER_DOOR_FRAME_COUNT, finished);
            assertEquals(frame, session.doorFrame());
        }
        assertEquals(LegacyLoginSession.Phase.CHARACTER_DOOR_OPENED, session.phase());
    }

    @Test
    public void characterQueryIsBlockedUntilAllTenDoorFramesFinish() {
        LegacyLoginSession session = new LegacyLoginSession();
        session.authConnected();
        session.authenticationAccepted();
        session.characterServerAssigned(
                new LegacyLoginSession.Endpoint("localhost", 7000), "cert");
        session.characterServerConnected();
        session.beginCharacterDoorOpening();
        for (int i = 0; i < 9; i++) session.advanceCharacterDoorFrame();
        assertEquals(9, session.doorFrame());
        try {
            session.charactersReceived();
            fail("Character query response must not arrive before gate animation completes");
        } catch (IllegalStateException expected) {
            assertEquals(LegacyLoginSession.Phase.CHARACTER_DOOR_OPENING, session.phase());
        }
        assertTrue(session.advanceCharacterDoorFrame());
        assertEquals(LegacyLoginSession.Phase.CHARACTER_DOOR_OPENED, session.phase());
        session.charactersReceived();
    }

}

