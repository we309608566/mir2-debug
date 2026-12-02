package com.dongyi.mir2;

/**
 * Platform-neutral client scene state machine.
 *
 * This class owns only legal scene transitions. It does not render scenes,
 * fabricate server replies, or infer that a network login means the player
 * has entered the game. The coordinator must advance the state only after
 * the corresponding server response or resource-loading result is validated.
 */
final class SceneController {
    enum Scene {
        BOOT,
        PERMISSION_GATE,
        RESOURCE_CHECK,
        SERVER_SELECT,
        LOGIN,
        REGISTER,
        GATE_OPENING,
        CHARACTER_SELECT,
        CHARACTER_CREATE,
        NOTICE,
        LOADING,
        MAIN_CITY,
        ERROR
    }

    enum Event {
        START,
        PERMISSION_GRANTED,
        PERMISSION_DENIED,
        RESOURCES_VALID,
        RESOURCES_INVALID,
        SERVER_SELECTED,
        OPEN_REGISTER,
        REGISTER_SUCCESS,
        REGISTER_CANCEL,
        LOGIN_ACCEPTED,
        LOGIN_REJECTED,
        GATE_ANIMATION_FINISHED,
        OPEN_CHARACTER_CREATE,
        CHARACTER_CREATE_SUCCESS,
        CHARACTER_CREATE_CANCEL,
        CHARACTER_SELECTED,
        NOTICE_CONFIRMED,
        WORLD_READY,
        RETRY
    }

    private Scene current = Scene.BOOT;

    synchronized Scene current() {
        return current;
    }

    synchronized Scene dispatch(Event event) {
        if (event == null) throw new IllegalArgumentException("Scene event must not be null");
        Scene next = transition(current, event);
        if (next == null) {
            throw new IllegalStateException("Illegal scene transition: " + current + " + " + event);
        }
        current = next;
        return current;
    }

    private Scene transition(Scene from, Event event) {
        switch (from) {
            case BOOT:
                if (event == Event.START) return Scene.PERMISSION_GATE;
                break;
            case PERMISSION_GATE:
                if (event == Event.PERMISSION_GRANTED) return Scene.RESOURCE_CHECK;
                if (event == Event.PERMISSION_DENIED) return Scene.PERMISSION_GATE;
                break;
            case RESOURCE_CHECK:
                if (event == Event.RESOURCES_VALID) return Scene.SERVER_SELECT;
                if (event == Event.RESOURCES_INVALID) return Scene.ERROR;
                break;
            case SERVER_SELECT:
                if (event == Event.SERVER_SELECTED) return Scene.LOGIN;
                break;
            case LOGIN:
                if (event == Event.OPEN_REGISTER) return Scene.REGISTER;
                if (event == Event.LOGIN_ACCEPTED) return Scene.GATE_OPENING;
                if (event == Event.LOGIN_REJECTED) return Scene.LOGIN;
                break;
            case REGISTER:
                if (event == Event.REGISTER_SUCCESS) return Scene.LOGIN;
                if (event == Event.REGISTER_CANCEL) return Scene.LOGIN;
                break;
            case GATE_OPENING:
                if (event == Event.GATE_ANIMATION_FINISHED) return Scene.CHARACTER_SELECT;
                break;
            case CHARACTER_SELECT:
                if (event == Event.OPEN_CHARACTER_CREATE) return Scene.CHARACTER_CREATE;
                if (event == Event.CHARACTER_SELECTED) return Scene.NOTICE;
                break;
            case CHARACTER_CREATE:
                if (event == Event.CHARACTER_CREATE_SUCCESS) return Scene.CHARACTER_SELECT;
                if (event == Event.CHARACTER_CREATE_CANCEL) return Scene.CHARACTER_SELECT;
                break;
            case NOTICE:
                if (event == Event.NOTICE_CONFIRMED) return Scene.LOADING;
                break;
            case LOADING:
                if (event == Event.WORLD_READY) return Scene.MAIN_CITY;
                break;
            case ERROR:
                if (event == Event.RETRY) return Scene.RESOURCE_CHECK;
                break;
            default:
                break;
        }
        return null;
    }
}
