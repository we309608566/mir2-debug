# Original Mir2 Client Architecture Research (Evidence Log)

Branch: `engine-clean-rebuild` in `we309608566/mir2-debug`  
Reference source: `lzxsz/MIR2`, `GameOfMir/MirClient` and `GameOfMir/Common`  
Status: static source analysis; original Delphi runtime has **not** been executed in this environment.

## 1. Program entry and lifetime

Evidence: `GameOfMir/MirClient/mir2.dpr`

- Delphi Object Pascal project. Entry sequence: `Application.Initialize`, create `TfrmMain`, `TFrmDlg`, `TfrmDlgConfig`, call `InitObj()`, calculate executable CRC, then `Application.Run`.
- This is a VCL application with a message-loop-driven lifecycle, not a standalone game-loop executable.
- Core runtime dependencies include Windows/VCL, DelphiX/DirectDraw, sound components, and JSocket-related shared protocol declarations.

Evidence: `ClMain.pas`

- `FormCreate` constructs the custom `TDWinManager`, binds `DXDraw`, creates image-library objects through `LoadWMImagesLib`, creates the screen/scene objects, map, actor/effect/event lists, and global runtime state.
- `DXDrawInitialize` later calls `InitWMImagesLib(DxDraw)`; this assigns the DirectDraw device, library file paths, cache mode, and initializes the actual WIL/WIX libraries.
- Thus library-object construction and actual graphics-device-backed library initialization are separate lifecycle stages.

## 2. Main loop and rendering ownership

Evidence: `ClMain.pas:TfrmMain.AppOnIdle`, `DrawScrn.pas:TDrawScreen`

The observed idle-frame order is:

1. `ProcessKeyMessages`
2. `ProcessActionMessages`
3. `DScreen.DrawScreen(DxDraw.Surface)`
4. `g_DWinMan.DirectPaint(DxDraw.Surface)`
5. `DScreen.DrawScreenTop`
6. `DScreen.DrawHint`
7. Optional cursor/item-drag/fade overlays
8. `DxDraw.Primary.Draw(...)` presents the completed surface

`TDrawScreen.DrawScreen` invokes `CurrentScene.PlayScene` before the later global overlays. Important consequence: the legacy client mixes simulation/update work into scene drawing. For example, `TPlayScene.PlayScene` advances actor messages, movement, action frames, effects and events. A modern update/render split is possible only if the original timing and ordering are preserved and tested; moving this logic casually will change behavior.

## 3. Scene model

Evidence: `DrawScrn.pas:TDrawScreen.ChangeScene`, `IntroScn.pas`

- `TDrawScreen` owns a `CurrentScene: TScene` reference.
- Scene objects are created during main-form initialization and reused as scene instances.
- `ChangeScene` calls the old scene's `CloseScene`, assigns the selected scene instance (Intro/Login/SelectChr/LoginNotice/PlayGame), then calls the new scene's `OpenScene`.
- Scene input methods are virtual/dynamic methods on `TScene`; DrawScrn forwards key and mouse input to the active scene.
- Login/character selection scenes also create native VCL `TEdit` controls owned by the main form. They are not all children of the custom `TDControl` tree.

### Stone gate transition

Evidence: `IntroScn.pas:TLoginScene.OpenLoginDoor`, `TLoginScene.PlayScene`

- `OpenLoginDoor` starts the opening state, stores `GetTickCount`, hides the login box and plays the door sound.
- `PlayScene` draws the closed/login background, advances the opening frame after 300 ms intervals, and uses `m_nMaxFrame := 10`.
- The custom-library branch draws `g_WMainImages[84 + frame]`; the other branch uses `g_WChrSelImages[103 + frame - 80]`.
- At the final frame it triggers fade handling, clears relevant image caches, and changes to `stSelectChr`.
- The 10-frame sequence and its timing are therefore scene-state logic, not a generic animated button.

### Character selection

Evidence: `IntroScn.pas:TSelectChrScene`

- Two character slots are represented by `ChrArr[0..1]`, each carrying validity, character data, selection/freeze/unfreeze state, animation/effect indices and timestamps.
- `OpenScene` shows the selection dialog and starts a timer-driven music action.
- Selection starts an unfreezing animation and updates per-slot state.
- `SelChrStartClick` sends the selected character name and starts the fast fade; it does not directly instantiate the in-game actor.
- `PlayScene` uses WMain image 65 as the character-select background and calculates character/effect positions from job and sex.

## 4. UI/control architecture

Evidence: `DWinCtl.pas`

- Custom control types: `TDControl`, `TDButton`, `TDGrid`, `TDWindow`, `TDWinManager`.
- A control has both a VCL component relationship and a separate logical `DParent/DControls` relationship. The latter must not be conflated with ordinary VCL Parent/Controls.
- Child hit testing walks `DControls` in reverse order. A control can use `OnInRealArea` or the nontransparent pixels of its face image for hit testing.
- `TDButton` captures the mouse on down and invokes click on mouse-up only when the release remains inside the control.
- `TDWinManager` routes to a visible modal window first, then a captured control, otherwise iterates registered top-level controls. Floating windows can change child order.
- Focus, mouse capture, modal routing, background click behavior and image-alpha hit tests are part of the original semantics.

## 5. WIL/WIX resource library model

Evidence: `WIL.pas:TWMImages.Initialize`, `LoadIndex`, `GetCachedImage`, `LoadDxImage`; `MShare.pas`

- `TWMImages` is a per-library object. `MShare.pas` creates distinct instances for main UI, additional UI libraries, character select, minimap, ground tiles, middle tiles, wings, bag/state/down items, human body, hair, weapon, magic, NPC and other categories.
- Monster image libraries are created lazily by appearance group in `GetMonImg`; the appearance determines which library file is opened.
- `Initialize` reads the WIL header and palette, then loads the matching WIX index unless configured to load all image data.
- `LoadIndex` reads the WIX index header and its array of 32-bit offsets.
- `GetCachedImage` resolves a frame index to its WIL byte offset and lazily calls `LoadDxImage`; it records image anchor offsets `px/py`.
- `LoadDxImage` reads the frame header and indexed pixels, applies row-stride handling, flips rows into the DirectDraw surface, and uses palette index zero as transparent.
- The original model is not “one WIL parser that returns an untyped image list”: library identity, image index space, cache lifetime, frame metadata and anchor offsets are all significant.

## 6. Map and actor runtime

Evidence: `MapUnit.pas`, `PlayScn.pas`, `Actor.pas`, `Grobal2.pas`

- MAP has a 52-byte header and packed per-cell records with background/middle/foreground image indices, door index/offset, animation frame/tick, area and light data.
- `TMap.LoadMapArr` loads a moving local window around the current map coordinate, approximately a 3x3 block region using `LOGICALMAPUNIT`, rather than loading the entire map into the active draw array.
- `TPlayScene.PlayScene` advances actor messages and actions, ground/normal/flying effects and events; it updates the visible map rectangle around the player.
- `DrawTileMap` draws the background/ground and middle tile layers separately. Later scene code draws actors/effects by map row and then foreground objects; foreground tile animation and door offsets are interpreted from the MAP cell data.
- Actor movement is frame-coupled. The play scene schedules movement steps at about 100 ms and animation ticks at about 50 ms. `TActor.Move` advances action frames and computes sub-tile shifts with `Shift(..., curstep, maxstep)`; player movement completion can wait for server acceptance. `TActor.Run` handles nonmovement action timing.
- `TActor.LoadSurface` resolves the appearance library with `GetMonImg` and resolves the frame using `GetOffset(appearance) + currentFrame`, preserving reverse-frame handling and image anchor offsets.
- `TActor.DrawChr` draws the body surface at the anchor/shift-adjusted position and may layer an action effect. The complete player equipment/hair composition still needs further tracing across the rendering call sites.

## 7. Current Android port review (not accepted as equivalent)

Evidence: current `engine-clean-rebuild` files:

- `EngineCore.cpp/.h` implement a newly written control/scene framework; they are not a direct port of `TDControl/TDWinManager`.
- `AndroidFlowScene.cpp` currently contains placeholder click callbacks (empty `onClick` lambdas); account/password controls are only focusable placeholders.
- `NativeEngine.cpp` combines resource discovery, WIL/MAP decoding, GLES rendering, scene setup and movement state. This is not yet a faithful decomposition of the original ownership and lifecycle.
- Therefore the previous scene-file extraction is only code organization, not evidence of semantic equivalence. No further architecture replacement should be based on that extraction alone.

## 8. Runtime test status and blockers

- Android debug workflow run `48055003547` completed successfully, including `Assemble debug APK` and artifact upload. This proves the current Android branch builds; it does not prove visual or input acceptance.
- The current analysis container has Java, but no `dcc32/dcc64`, Delphi IDE, Wine, Free Pascal/Lazarus, Android SDK command-line tools, `adb` or emulator executable available in PATH.
- The original Delphi application therefore has not been compiled or launched here. A real original-client run requires a Windows/Delphi-compatible environment and the original runtime dependencies (DelphiX/DirectDraw, VCL and associated components), plus the matching client data/configuration.
- No screenshot or interactive runtime result is claimed in this report.

## 9. Unresolved research required before claiming full understanding

1. Trace `InitObj`, all global initialization/teardown paths, and exact startup scene selection.
2. Trace login/network state transitions and server-list/character-list messages end-to-end through `Grobal2` and `ClMain`.
3. Finish the complete WIL/WIX binary layout and version branches against real 10th Anniversary files; verify offsets, palette, frame metadata and cache eviction.
4. Finish character composition: body/hair/weapon/wing/effects, action tables, `TActionInfo`, appearance offsets and all frame formulas.
5. Finish map draw order, object/foreground overlap rules, doors, animation, lighting/fog, collision and map-window update rules.
6. Trace every `TDWinManager` focus/capture/modal/key/mouse route and compare it against the Android implementation with behavior tests.
7. Run the original client in a compatible Windows environment, capture reference screenshots/logs, and run the Android port against the same resource set for side-by-side verification.

**Conclusion:** the source structure and several critical execution paths are now evidenced, but the full client architecture and runtime behavior are not yet completely understood. No claim of 100% understanding or lossless port is made.
