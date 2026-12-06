# Character movement and TV-style scene viewport

## Official-source facts used

The reference client in `references/mir2-client/GameOfMir/MirClient` establishes these rules:

- `Grobal2.pas`: directions are ordered `DR_UP=0`, `DR_UPRIGHT=1`, `DR_RIGHT=2`, `DR_DOWNRIGHT=3`, `DR_DOWN=4`, `DR_DOWNLEFT=5`, `DR_LEFT=6`, `DR_UPLEFT=7`. Logical map cells are `UNITX=48`, `UNITY=32`.
- `Actor.pas` human action table `HA`: stand starts at 0, 4 frames, skip 4, 200ms; walk starts at 64, 6 frames, skip 2, 90ms, use-tick 2. Direction frame addressing is `action.start + direction * (action.frame + action.skip) + frame`.
- `Actor.pas:TActor.CalcActorFrame`: selects the directional stand/walk frame range and timing; walk uses a one-cell move step and calculates the intermediate shift.
- `Actor.pas:TActor.Shift`: keeps logical tile coordinates and screen pixel offsets separate so movement can be interpolated between cells.
- `PlayScn.pas:TPlayScene.PlayScene`: actor movement processing is driven on a 100ms movement tick, while scene animation has a separate 50ms tick. It updates the visible map rectangle around the player and composes the map and object surfaces.
- `ClMain.pas:TfrmMain.ProcessActionMessages`: the desktop reference turns a click destination into a next direction, checks movement/action availability and map collision, then queues a one-cell walk/run action. It does not use a continuous analog joystick.

## Android input adapter

The Android joystick is an input adapter, not a replacement for the official actor state machine:

1. Touch direction is quantized to the same eight `DR_*` values.
2. The native actor finishes its current logical cell step before accepting a new direction, matching the reference's discrete action model.
3. A held joystick requests another one-cell walk step after the current one finishes.
4. Releasing the joystick stops after the active cell step; it does not teleport the actor midway through a tile.
5. Walk frames are selected from the reference action addressing formula. Stand frames follow the current facing direction.
6. The temporary test scene keeps the actor camera-centered and scrolls a 48x32 debug grid underneath it. This approximates the camera-follow relationship only; it is not yet a real map or collision implementation.

## Scene viewport

- The Android scene is placed inside a centered 4:3 viewport with a visible bezel, like a television screen.
- The game renderer draws only into the inner viewport. Android touch controls and status labels are UI overlays, not part of the game world.
- The 4:3 choice follows the classic 800x600/1024x768-style desktop scene proportions in this reference family. Exact 10th-anniversary client dimensions and UI safe areas still need comparison against the user's target client.

## Explicit limitations of this milestone

This milestone provides directional stand/walk frame selection, tile-step movement, held-input continuation, release-to-stop, and a framed 4:3 viewport. It is still a local movement harness:

- no real MAP collision, blocked-cell handling, door transitions, pathfinding, or server acknowledgement;
- no full official mouse-target movement semantics, run action, weight slowdown, movement sound or action locks;
- no camera scroll over real map surfaces, no object/actor depth pass, and no production UI composition;
- the current test resource resolver still starts from a discovered `Hum.wil`; full dress/sex library routing and body/hair/weapon layers remain separate work.

Do not report this as complete official movement or complete official rendering. It is the first controlled step toward those systems, with the source-derived timing and direction conventions kept explicit.
