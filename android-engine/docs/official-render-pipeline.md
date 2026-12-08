# Original MIR2 client render pipeline — source-grounded notes

> Scope: this document records what the checked-in Delphi client reference actually does. The source is the `lzxsz/MIR2`-derived client under `references/mir2-client/GameOfMir/MirClient`; it is a reference implementation, not proof that every byte-level detail is identical to the user's 10th-anniversary client. Any difference must be verified against the 10th-anniversary files/client before being treated as universal.

## 1. Frame loop and presentation

Source: `ClMain.pas`, `TfrmMain.AppOnIdle`.

The idle loop is the top-level frame driver. In order, it:

1. Checks `DxDraw.CanDraw`.
2. Processes keyboard input and queued action messages.
3. Calls `DScreen.DrawScreen(DxDraw.Surface)` for the active scene.
4. Paints window controls with `g_DWinMan.DirectPaint`.
5. Draws top-layer messages with `DrawScreenTop`.
6. Draws hints with `DrawHint`.
7. Adds cursor / carried-item / fade overlays.
8. Copies the completed off-screen `DxDraw.Surface` to `DxDraw.Primary`.

This is an off-screen-surface composition pipeline. `DxDraw.Surface` is the scene composition target; `Primary.Draw` is the final presentation step. The Android renderer should preserve this separation (scene target, ordered overlays, final present), even if the backend becomes GLES/Vulkan.

## 2. WIL/WIX image loading

Sources: `wmUtil.pas`, `WIL.pas`.

### Structures defined by this reference

- `TWMImageHeader`: `Title: String[40]`, then 32-bit `ImageCount`, `ColorCount`, `PaletteSize`, `VerFlag`.
- `TWMImageInfo`: four 16-bit values (`nWidth`, `nHeight`, `px`, `py`) followed by a pointer field in this Win32 source.
- `TWMIndexHeader`: `Title: String[40]`, 32-bit `IndexCount`, 32-bit `VerFlag`.
- `TWMIndexInfo` declares `Position` and `Size`, but this implementation's `LoadIndex` actually reads an array of 32-bit positions (`4 * IndexCount`) and stores those positions; it does not use the declared size field for frame lookup.

### Version handling in this reference

During `TWMImages.Initialize`, it reads `TWMImageHeader`. If `Header.VerFlag = 0`, it marks the legacy variant and seeks back four bytes. The same `btVersion` controls the shorter reads for WIX header and image-info records:

- legacy branch: WIL header effective offset to palette is `SizeOf(TWMImageHeader)-4`; WIX header read is `SizeOf(TWMIndexHeader)-4`; image-info read is `SizeOf(TWMImageInfo)-4`.
- newer branch: full structure sizes are read.

Do not independently guess WIL and WIX versions based on an arbitrary palette byte or an unrelated flag. Reproduce the reference's coupled version decision, then verify against actual 10th-anniversary pairs.

### Palette, pixels, anchors, transparency and surfaces

- The 256-entry `TRgbQuads` palette is read immediately after the effective WIL header.
- Each frame record provides width, height and the image anchor offsets `px/py`; these offsets are used by actor drawing and are not optional decoration.
- `LoadDxImage` has two pixel paths. The DIB path reads `width * height` indexed bytes into a DIB. The non-DIB path uses Windows `WidthBytes(width)` row stride, reads `stride * height`, and copies rows in reverse order into a DirectDraw surface using its pitch. The application explicitly enables the DIB path in its windowed mode.
- The created surface is system-memory-backed and uses palette index/color 0 as its transparent color.
- The cached path obtains a frame by its WIX position, creates the surface lazily, and periodically releases surfaces whose last-use time is older than five minutes (the cleanup scan is checked every ten seconds).

Therefore, a portable decoder must model the actual row-layout branch, palette channel order, transparent index, anchor coordinates, and cache lifetime. A width-aligned byte buffer alone is not enough to claim exact equivalence.

## 3. Human actor is a multi-part layered sprite

Sources: `Actor.pas` (`HUMANFRAME`, `HA`, `WORDER`, `THumActor.CalcActorFrame`, `LoadSurface`, `DrawChr`) and `ClMain.pas` (`GetWHumImg`, `GetWWeaponImg`).

- `HUMANFRAME = 600`. The human action layout reserves a 600-frame block per appearance set.
- The human action table defines the action start, visible frame count, skipped frames, frame interval and movement tick count. In this reference, stand is start 0 / 4 frames / skip 4 / 200 ms; walk is start 64 / 6 / skip 2 / 90 ms; run is start 128 / 6 / skip 2 / 120 ms. Direction contributes a stride of `frame + skip`.
- The actor extracts hair, dress, weapon, horse and effect features from the character feature fields. It computes separate body, hair, weapon and wing/effect frame offsets.
- Body lookup is not simply “open Hum.wil and read frame 0”. `GetWHumImg` derives a file index from dress and sex. For low file indices it uses the preloaded common human library at `HUMANFRAME * Dress + frame`; for higher indices it lazily opens `HumImageDir + FileIdx + '.wil'` and reads `HUMANFRAME * sex + frame` from that file. Missing body appearance falls back to dress 0.
- Weapon lookup follows its own file-index calculation and `WeaponImageDir` path; hair is fetched from the separate hair image library. Wing/effect imagery is also separate.
- Each part carries its own `px/py` anchor. The actor adds world/tile position and smooth movement shift when drawing.
- `WORDER[sex, frame]` determines whether the weapon is drawn before the body or after the body/hair for that frame. The draw order is therefore animation-frame-dependent, not a fixed “weapon always on top” rule.
- The actor applies blend/transparent drawing and state-based color effects (poison/status colors, selection brightness, etc.) through `DrawEffSurface`.

A faithful human renderer must therefore resolve the correct library and frame, decode each part, preserve each part's anchor, compute the action/direction frame, apply frame-specific weapon order, then composite all parts with the correct blend/effect state.

## 4. Scene composition, depth and tall objects

Source: `PlayScn.pas`, `TPlayScene.PlayScene`.

- The reference uses separate map and object surfaces (`m_MapSurface`, `m_ObjSurface`).
- Actor movement updates on a 100 ms movement tick; the scene animation counter updates on a 50 ms tick. Rendering is not the same thing as movement/action timing.
- The map/tile surface is drawn into the object surface with camera/movement shifts.
- Object tiles are then processed in map-row order. The code distinguishes ordinary 48x32 ground tiles from taller/non-ground object images and has separate handling for blended/extended objects.
- Actors and effects are inserted while traversing map rows, using each actor's map row and draw-level offset. The player/focus/target actors also have explicit later draw passes.
- The source therefore relies on map-space ordering, tile row traversal, object dimensions and actor draw levels to establish occlusion. It is not a flat list of sprites sorted by screen Y alone.

For buildings and other tall scenery, the Android engine must not impose a fixed sprite-height cap or assume every object occupies one 48x32 cell. It needs source-sized textures, anchor-aware placement, map-cell footprint/row ordering, and a depth/occlusion policy that can represent objects extending across multiple rows. The exact 10th-anniversary map/object metadata still needs to be verified before finalizing the policy.

## 5. What the current Android smoke/person test does NOT prove

The current C++ test path that searches for a file named `Hum.wil` and draws four frames at screen center is only a temporary decoder/render experiment. It does not yet reproduce:

- official appearance-to-library routing;
- the 600-frame action/direction addressing rules;
- the independent body/hair/weapon/wing libraries and anchors;
- frame-specific weapon layering;
- actor world position, movement shift and map-row depth;
- scene surface composition, lighting, effects or cache policy.

Do not extend that shortcut into the production asset system. Before using it as an acceptance baseline, replace it with the source-derived library resolver and actor compositor, and validate the binary layout against actual 10th-anniversary WIL/WIX files.

## 6. Implementation boundary

The Android backend may use GLES2 (or a later backend) for presentation, but the engine-facing model should remain independent of the graphics API:

- resource library + WIX position resolver;
- palette/indexed-frame decoder;
- decoded frame with anchor and transparency metadata;
- actor action/direction/frame state machine;
- layered actor compositor;
- map/object/actor depth composition;
- scene off-screen target and ordered UI/effect overlays;
- frame clock separated from movement/action clocks.

This separation is the protection against future rendering limitations: graphics API choices must not dictate asset semantics, sprite height, actor layering, or map depth rules.


## MAP 结构与图层读取核验（2026-12-06）

以仓库内只读参考源码 `references/mir2-client/GameOfMir/MirClient/MapUnit.pas` 的 `TMapHeader`、`TMapInfo` 为准：

- MAP 文件头 `TMapHeader` 为 packed record，52 字节；宽、高分别为前两个 Word。
- 每格 `TMapInfo` 为 packed record，固定 12 字节：`wBkImg`、`wMidImg`、`wFrImg` 三个 Word，随后依次为 `btDoorIndex`、`btDoorOffset`、`btAniFrame`、`btAniTick`、`btArea`、`btLight` 六个 Byte。
- 官方地图数据按 X 列、列内 Y 行存储；`LoadMapArr` 的偏移为 `52 + X * (height * 12) + Y * 12`。
- 地面图层：`wBkImg` 去除最高位后，非零索引减 1，从 `g_WTilesImages` 取图；官方只在偶数 X、偶数 Y 绘制地面。
- 中间层：`wMidImg` 非零索引减 1，从 `g_WSmTilesImages` 取图。
- 前景：`wFrImg` 去除最高位后，非零索引减 1；`btArea` 作为 `GetObjs(nUnit,nIdx)` 的 nUnit，不是文件编号本身。
- `MShare.pas:GetObjs` 明确规定 nUnit=0 使用 `Data/Objects.wil`，nUnit>0 使用 `Data/Objects{nUnit+1}.wil`；越界 nUnit 回退为 0。
- 前景动画：`btAniFrame` bit7 为混合标记，低 7 bit 为动画帧数；`btAniTick` 控制每帧间隔。官方 `PlayScn.pas` 每 50ms 增加一次 `m_nAniCount`，帧偏移为 `(m_nAniCount mod (ani*(1+anitick))) div (1+anitick)`。
- 门状态由 `btDoorIndex`、`btDoorOffset` 参与图像偏移和通行判定；通行判定按官方 `MapUnit.pas:CanMove` 使用地面与前景最高位，不将中间层最高位混入。

Android 当前实现按上述已确认结构修正为固定 12 字节；不再猜测 14 字节扩展记录。地图前景遮挡仍需继续对照 `PlayScn.pas` 的分阶段绘制、角色与事件插入顺序，不能把当前按行绘制视为完整官方遮挡系统。


## UI render-command contract (2026-12-08)

EngineCore exposes a backend-neutral UiRenderCommand stream from the active scene. Each packet contains control identity, absolute logical bounds, effective clip rectangle and monotonically increasing painter order. Traversal follows parent-first / child insertion order; hidden nodes are omitted and nested clipChildren regions intersect inherited clipping. The scene root is a layout container and is not emitted. Native tests cover absolute coordinates, partial clipping and painter order. This is not yet the final GLES UI renderer: controls do not carry typed sprite/text/solid payloads and nativeRenderFrame does not yet consume these packets. Next work is typed visual payloads, a GLES consumer and migration of real login controls.


The first GLES consumer is wired for SolidRect visual payloads. Controls opt in with setSolidColor; the native render loop consumes active-scene commands after the world pass, applies effective clip with GL scissor, and draws in painter order. Sprite and text payloads remain future renderer milestones. Solid payload and RGBA propagation are covered by native tests.


Sprite-frame commands now carry an archive/library key and frame index independently of GLES handles. The GLES consumer resolves frames through the existing asynchronous archive decode and bounded GPU texture cache, applies the command clip, and draws the decoded frame with its archive offsets. This provides the UI-to-resource path; scene layouts still need verified original Delphi control geometry and asset mapping before being populated.


Control interaction state is now part of each render packet. SceneManager marks the captured control pressed on pointer-down and restores normal/disabled state on release, cancellation, or scene replacement. Solid-color controls receive a pressed/disabled tint in GLES; sprite state-frame mapping remains pending verified Delphi state indices.
