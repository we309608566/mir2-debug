# Adaptive phone viewport and camera model

## Reference-source findings

The checked-in Delphi reference client defines two desktop canvas presets in `Share.pas`:

- `SWH800`: `SCREENWIDTH=800`, `SCREENHEIGHT=600`
- `SWH1024`: `SCREENWIDTH=1024`, `SCREENHEIGHT=768`
- `MAPSURFACEWIDTH=SCREENWIDTH`
- `MAPSURFACEHEIGHT=SCREENHEIGHT-155`

However, `PlayScn.pas` separately declares `MAPSURFACEWIDTH=800` and `MAPSURFACEHEIGHT=445` for its map/object working surfaces. It computes visible map tile loops from `Map.m_ClientRect`, using 48x32 logical cells, and deliberately adds extra rows/columns around the client rectangle for edge coverage and tall images. The renderer then composites map and object surfaces into the final scene surface.

This means the original code is not simply "stretch an 800x600 bitmap to the monitor". It separates the output canvas, map working surfaces, map client rectangle, and scene composition. Its 800/1024 choices are compile-time desktop presets, not a suitable hard limit for Android.

## Android design decision

The Android renderer now uses the entire landscape GLSurfaceView as its scene viewport. The old centered 4:3 TV bezel is removed.

The camera uses a uniform world-to-screen scale:

`worldToScreenScale = (actualSurfaceHeight / 600) * cameraZoom`

- At `cameraZoom=1.0`, the vertical world view is 600 reference-world pixels.
- A wider phone therefore sees more world columns, rather than stretching the same 800-wide image or adding pillarbox bars.
- Source frame width/height ratio is preserved. There is one uniform scale for X and Y; no independent width/height scaling.
- `cameraZoom` is clamped to 0.60..2.00. Larger values zoom in; smaller values zoom out.
- UI controls are overlays outside the world coordinate system.

This first pass uses the test actor centered in the camera and scrolls a 48x32 debug grid beneath it. It does not yet load a real MAP or calculate real map-block requests.

## Correct future map-loading rule

The map loader must not decide how much to load from a fixed 800x600 constant. Each frame, derive the camera's world-space visible rectangle:

- `visibleWorldWidth = surfaceWidth / worldToScreenScale`
- `visibleWorldHeight = surfaceHeight / worldToScreenScale`

Convert that rectangle to map-cell bounds using the 48x32 logical grid, then expand it by a configurable overscan margin. The overscan must also account for the maximum object footprint / tall-image overhang, not merely one tile. Load or retain all map blocks, ground tiles, middle-layer objects, foreground objects, actors and effects intersecting that expanded region. Cull only after considering each object's actual image bounds and anchor.

Changing camera zoom changes the visible world rectangle and therefore the set of map cells/resources required. It must not mutate source image dimensions or impose a fixed sprite-height cap.

## UI and scene layers

Keep these coordinate spaces separate:

1. World/map coordinates: logical map cells and pixel offsets.
2. Camera coordinates: center, zoom, visible world rectangle.
3. Scene surface coordinates: actual phone framebuffer pixels.
4. UI coordinates: screen-anchored joystick, status, buttons, inventory and panels.

The scene is rendered full-bleed. UI panels may cover scene regions by design; they must not shrink or distort the world coordinate system. If a future UI layout requires a reserved HUD band, that should be an explicit camera viewport inset, not a hard-coded 155-pixel desktop subtraction.

## Current milestone limits

- Adaptive full-screen viewport, uniform scaling, camera zoom control and source-proportional actor frame rendering are implemented.
- Debug grid is a visualization only; no real MAP/MAP-block loader or dynamic resource culling has been connected yet.
- Tall-building overhang, multi-row occlusion, map collision and the official actor/object draw passes remain future engine work.
- The exact 10th-anniversary resource dimensions and target handset framebuffer must still be verified on the user's phone. No claim of no-black-bar real-map acceptance should be made until that test is performed.
