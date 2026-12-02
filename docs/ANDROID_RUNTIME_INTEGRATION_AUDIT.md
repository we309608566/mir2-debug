# Android Runtime Integration Audit — Phase 1

Date: 2026-12-02
Branch: porting/phase1-architecture-baseline

## Scope

This audit compares the current Android entry point with the intended classic client flow. It is deliberately a source-level audit; it does not claim visual or device-resource acceptance.

## Confirmed current behavior

- `MainActivity.onCreate()` calls `buildUi()` before `ensureStoragePermission()`.
- On Android 11+, `ensureStoragePermission()` opens the app-specific `MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` settings page when all-files access is absent.
- `onResume()` checks `Environment.isExternalStorageManager()` and only then starts the embedded local service.
- The resource root is delegated to `ClientResourcePaths.ROOT_PATH`; current code reports the fixed path `/storage/emulated/0/mir2`.
- The embedded server is started and probed through the current custom TCP client at port 17666.
- `SceneController` exists as a platform-neutral transition guard, but `MainActivity` does not instantiate or dispatch it.
- The current player-facing view is still a vertically scrolling debug form. It exposes direct buttons for resource scans, downloads, account registration/login, character creation/listing/selection and socket probing.
- The joystick is an invisible touch-only view. Its own class explicitly draws nothing, and the UI labels it as a transparent area.
- Character selection currently calls `select_character` and then `prepareMapScene()` directly. It bypasses gate-opening, character-select presentation, notice confirmation and loading scenes.
- If map loading fails, `prepareMapScene()` still reveals `gameControls`; this can make an invalid map scene appear to have advanced.
- Movement cadence is hard-coded to 180 ms and marked preliminary. It is not yet calibrated against the original client timing.
- CI emulator smoke intentionally has no user-owned anniversary resources. It validates permission flow, local socket account/character requests and fail-closed movement without a valid map; it cannot validate original-art rendering or gameplay movement.

## Required integration order

1. Keep the existing all-files permission gate, but make successful return transition to a resource-validation bootstrap instead of exposing the debug form.
2. Resource validation must enumerate the fixed root and identify required files before enabling server selection. It must not create replacement artwork or synthetic MAP/WIL/WIX files.
3. Introduce a transport interface before changing UI flow. Keep the current loopback TCP transport isolated as a temporary adapter; implement the reference WebSocket/JSON transport only after the jootm2 message/session semantics are mapped and tested.
4. Wire every user-visible scene transition to a validated event/result. A local server ping is not an account login; a successful account login is not character selection; a character selection is not world entry.
5. Implement the classic scenes in order: server selection, login/register, ten-frame gate animation, character selection/create, notice board, loading, main city.
6. Render the original anniversary assets from the fixed local root. Confirm each resource family and index against the actual local file format; do not assume the jootm2 1.80 asset catalogue is interchangeable.
7. Only enter MAIN_CITY after the selected character's map and required render resources are loaded successfully.
8. Validate touch controls, movement cadence, collision and camera against real anniversary resources on a physical device.

## Architectural guardrails

- Do not run disk I/O or WIL/WIX decoding on the render thread.
- Do not decode the same image repeatedly per frame; use bounded decoded-image/texture caches.
- Do not advance authoritative coordinates on the client before server validation.
- Do not silently substitute missing original assets.
- Do not report emulator smoke as original-resource acceptance.
- Do not replace the user's `mir2` directory contents.

## Immediate next implementation slice

Replace the debug-form entry path with a bootstrap coordinator that:
- gates on all-files permission;
- scans the fixed resource root;
- reports missing required resource groups;
- only then exposes the first classic scene (server selection).

Do not yet wire speculative login packet fields or claim wire compatibility with an external private server. First finish a protocol/message mapping between the jootm2 implementation and the Delphi reference behavior.
