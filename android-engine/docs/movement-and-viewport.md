# Character movement and fixed 800x600 scene viewport

## Official-source facts used

The reference client in `references/mir2-client/GameOfMir/MirClient` establishes these rules:

- `Grobal2.pas`: directions are ordered `DR_UP=0`, `DR_UPRIGHT=1`, `DR_RIGHT=2`, `DR_DOWNRIGHT=3`, `DR_DOWN=4`, `DR_DOWNLEFT=5`, `DR_LEFT=6`, `DR_UPLEFT=7`. Logical map cells are `UNITX=48`, `UNITY=32`.
- `Actor.pas` human action table `HA`: stand starts at 0, 4 frames, skip 4, 200ms; walk starts at 64, 6 frames, skip 2, 90ms, use-tick 2. Direction frame addressing is `action.start + direction * (action.frame + action.skip) + frame`.
- `Actor.pas:TActor.CalcActorFrame`: selects the directional stand/walk frame range and timing; walk uses a one-cell move step and calculates the intermediate shift.
- `Actor.pas:TActor.Shift`: keeps logical tile coordinates and screen pixel offsets separate so movement can be interpolated between cells.
- `PlayScn.pas:TPlayScene.PlayScene`: actor movement processing is driven on a 100ms movement tick, while scene animation has a separate 50ms tick. It updates the visible map rectangle around the player and composes the map and object surfaces.
- `ClMain.pas:TfrmMain.ProcessActionMessages`: the desktop reference turns a click destination into a next direction, checks movement/action availability and map collision, then queues a one-cell walk/run action. It does not use a continuous analog joystick.

These are findings from a reference source tree. Verify timings and frame mappings against the actual 10th-anniversary client/resources before treating them as universal.

## Android input adapter

The Android joystick is an input adapter, not a replacement for the official actor state machine:

1. Touch direction is quantized to the same eight `DR_*` values.
2. The native actor finishes its current logical cell step before accepting a new direction, matching the reference's discrete action model.
3. A held joystick requests another one-cell walk step after the current one finishes.
4. Releasing the joystick stops after the active cell step; it does not teleport the actor midway through a tile.
5. Walk frames are selected from the reference action addressing formula. Stand frames follow the current facing direction.
6. A virtual joystick is a mobile-specific control overlay. It must not change the game canvas, source hot-region coordinates or original movement/action rules.

## Fixed logical scene viewport

The game scene uses an **800 × 600 logical canvas** on every device. The physical display is only a presentation surface:

- Calculate one uniform scale: `min(surfaceWidth / 800, surfaceHeight / 600)`.
- Center the scaled 800 × 600 viewport in the physical surface; do not stretch, crop or reveal extra map columns on wide phones.
- Render map, objects, actors, effects and source UI through the same transform.
- Convert touch positions back into 800 × 600 coordinates before hit testing; reject touches in the unused letterbox/pillarbox bands.
- Camera scrolling may move the view over the map but may not change the logical canvas size or field of view.
- No camera zoom slider or full-bleed adaptive world viewport in this mode.

See `android-engine/docs/adaptive-phone-viewport.md` for the exact forward and inverse transform.

## Explicit limitations of this milestone

This document records the movement and viewport target; it does not claim the implementation has passed acceptance. The current local movement harness still needs verification against a real map and real 10th-anniversary assets:

- no confirmed real MAP collision, blocked-cell handling, door transitions, pathfinding, or server acknowledgement;
- no full official mouse-target movement semantics, run action, weight slowdown, movement sound or action locks;
- no verified camera scroll over real map surfaces, object/actor depth pass, or production UI composition;
- the temporary test resource resolver's `Hum.wil` shortcut is not full dress/sex library routing or body/hair/weapon composition.

Do not report this as complete official movement or complete official rendering. Device testing must demonstrate sustained joystick movement, correct directional animation, scene scrolling and touch mapping.
