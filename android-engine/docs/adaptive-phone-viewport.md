# Fixed 800x600 logical viewport

## Decision (supersedes the earlier adaptive/full-bleed proposal)

The game scene uses one fixed logical canvas of **800 × 600** on every Android device. A phone's aspect ratio must not expose extra map columns, crop the scene, stretch the artwork, or change hit-region coordinates.

## Presentation transform

For a physical render surface of `surfaceWidth × surfaceHeight`:

```
scale = min(surfaceWidth / 800, surfaceHeight / 600)
viewportWidth  = 800 * scale
viewportHeight = 600 * scale
viewportLeft   = (surfaceWidth - viewportWidth) / 2
viewportTop    = (surfaceHeight - viewportHeight) / 2
```

Use the same uniform transform for all source-coordinate scene layers: map, objects, actors, effects and original UI. Unused surface bands are letterboxed/pillarboxed. Do not apply independent X/Y scale.

## Input inverse mapping

```
logicalX = (screenX - viewportLeft) / scale
logicalY = (screenY - viewportTop) / scale
```

Reject touches outside the viewport before dispatching source UI hot regions. Keep hot-region rectangles and anchors in original 800x600 logical coordinates.

A mobile virtual joystick may be placed as an explicit touch overlay, but its movement vector must feed the same game movement model. It must not expand the world viewport or replace source hot regions.

## Camera and map visibility

The camera may scroll within the map, but it does not zoom the logical canvas or reveal a wider world view on wide phones. Derive visible map cells from the fixed 800x600 scene rectangle and expand by an overscan margin that accounts for tall sprites and multi-row object overhang.

## Superseded behavior

The following earlier proposals are no longer valid for the game scene:
- full-bleed adaptive world viewport;
- showing extra map columns on wider phones;
- camera zoom range 0.60–2.00;
- using actual phone width to change the logical world view.

This viewport decision is a design baseline. It still requires implementation and on-device screenshot/touch verification.
