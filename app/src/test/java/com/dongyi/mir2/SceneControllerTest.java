package com.dongyi.mir2;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public final class SceneControllerTest {
    @Test
    public void followsClassicLoginToMainCitySequence() {
        SceneController scenes = new SceneController();
        assertEquals(SceneController.Scene.PERMISSION_GATE,
                scenes.dispatch(SceneController.Event.START));
        assertEquals(SceneController.Scene.RESOURCE_CHECK,
                scenes.dispatch(SceneController.Event.PERMISSION_GRANTED));
        assertEquals(SceneController.Scene.SERVER_SELECT,
                scenes.dispatch(SceneController.Event.RESOURCES_VALID));
        assertEquals(SceneController.Scene.LOGIN,
                scenes.dispatch(SceneController.Event.SERVER_SELECTED));
        assertEquals(SceneController.Scene.REGISTER,
                scenes.dispatch(SceneController.Event.OPEN_REGISTER));
        assertEquals(SceneController.Scene.LOGIN,
                scenes.dispatch(SceneController.Event.REGISTER_SUCCESS));
        assertEquals(SceneController.Scene.GATE_OPENING,
                scenes.dispatch(SceneController.Event.LOGIN_ACCEPTED));
        assertEquals(SceneController.Scene.CHARACTER_SELECT,
                scenes.dispatch(SceneController.Event.GATE_ANIMATION_FINISHED));
        assertEquals(SceneController.Scene.CHARACTER_CREATE,
                scenes.dispatch(SceneController.Event.OPEN_CHARACTER_CREATE));
        assertEquals(SceneController.Scene.CHARACTER_SELECT,
                scenes.dispatch(SceneController.Event.CHARACTER_CREATE_SUCCESS));
        assertEquals(SceneController.Scene.NOTICE,
                scenes.dispatch(SceneController.Event.CHARACTER_SELECTED));
        assertEquals(SceneController.Scene.LOADING,
                scenes.dispatch(SceneController.Event.NOTICE_CONFIRMED));
        assertEquals(SceneController.Scene.MAIN_CITY,
                scenes.dispatch(SceneController.Event.WORLD_READY));
    }

    @Test
    public void rejectsEnteringWorldBeforeNotice() {
        SceneController scenes = new SceneController();
        scenes.dispatch(SceneController.Event.START);
        scenes.dispatch(SceneController.Event.PERMISSION_GRANTED);
        scenes.dispatch(SceneController.Event.RESOURCES_VALID);
        scenes.dispatch(SceneController.Event.SERVER_SELECTED);
        scenes.dispatch(SceneController.Event.LOGIN_ACCEPTED);
        scenes.dispatch(SceneController.Event.GATE_ANIMATION_FINISHED);
        try {
            scenes.dispatch(SceneController.Event.WORLD_READY);
            fail("World must not be entered before character selection and notice");
        } catch (IllegalStateException expected) {
            assertEquals(SceneController.Scene.CHARACTER_SELECT, scenes.current());
        }
    }

    @Test
    public void rejectedLoginKeepsLoginScene() {
        SceneController scenes = new SceneController();
        scenes.dispatch(SceneController.Event.START);
        scenes.dispatch(SceneController.Event.PERMISSION_GRANTED);
        scenes.dispatch(SceneController.Event.RESOURCES_VALID);
        scenes.dispatch(SceneController.Event.SERVER_SELECTED);
        assertEquals(SceneController.Scene.LOGIN,
                scenes.dispatch(SceneController.Event.LOGIN_REJECTED));
    }
}
