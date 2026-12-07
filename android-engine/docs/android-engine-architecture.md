# Android engine architecture — official-compatible, Android-native

Status: architecture baseline; implementation and device acceptance are separate milestones.

## 1. Non-negotiable compatibility contract

- Read the original client data files directly (including the matching WIL/WIX and MAP files). Do not require a proprietary repack, conversion, or BootstrapAssets-specific runtime format.
- Preserve source semantics: library/index addressing, palette and transparency, frame dimensions, anchors, map layers, animation metadata, actor action/direction tables, hit regions, sound triggers and depth rules.
- Reimplement platform services for Android. Do not port Win32 window messages, DirectDraw surfaces, Delphi object lifetimes, or desktop file-handle assumptions.
- The game-world logical canvas is fixed at **800 × 600**. Phone dimensions affect only presentation scale and letterbox/pillarbox placement, never the logical world width, camera field of view, asset coordinates, or hit-region coordinates.
- Third-party content must use the same documented source-compatible resource semantics. Extensibility must not introduce a second private asset format.

Reference note: `lzxsz/MIR2` is a source-behavior reference, not proof that every structure or index convention matches the user's 10th-anniversary client. Binary details must be checked against the actual 10th-anniversary files before being treated as final.

## 2. Platform architecture

```
Original client files (WIL/WIX, MAP, sound and UI data)
        |
        v
ResourceCore ---- file catalog, pair validation, version/layout detection
        |
        v
AssetIO --------- bounded random-access reads on IO workers
        |
        v
AssetDecoder ---- palette/index decode, frame bounds, anchor/transparency metadata
        |
        v
AssetScheduler -- priorities, deduplication, cancellation, visible-region prefetch
        |
        +-------------------- CPU decoded-frame cache
        |
        v
TextureManager -- render-thread-only GPU upload, residency and eviction
        |
        v
SceneWorld ------ map cells, actors, effects, collision and logical clocks
        |
        v
SceneRenderer --- ordered scene passes and 800x600 composition target
        |
        v
ViewportAdapter - uniform scale + centered 4:3 viewport + input inverse mapping
        |
        v
Android surface / present
```

### Ownership and thread rules

| Work | Owner | Rule |
|---|---|---|
| File open, seek, bounded read | IO workers | No GL calls; validate offsets and lengths before allocation |
| WIL/WIX/MAP parsing and CPU pixel decode | Decode workers | Produce immutable decoded-frame/map records |
| GPU texture create, upload, update, delete | Render thread | All graphics API calls stay on the context-owning thread |
| Scene state and actor simulation | Game/update thread | Publish immutable or safely synchronized render snapshots |
| UI touch and joystick sampling | Android UI/input adapter | Convert screen points to logical 800x600 before hit testing |

CPU decoded pixels and GPU texture handles are separate resources with separate budgets. A cache eviction must never destroy a texture from an arbitrary worker thread.

## 3. Resource pipeline

1. Build a catalog from the user's local client directory; pair each library with its matching index file and record file size/version metadata.
2. Validate headers, counts, offsets, dimensions and multiplication overflow before reading or allocating.
3. Resolve a frame through the original index convention. Do not assume that a declared record layout is necessarily the layout used by the reference reader; verify the actual WIX variants.
4. Decode the indexed pixels and palette without discarding source width, height, anchor `px/py`, transparent index, blend flags or row-layout/version information.
5. Deduplicate pending requests. Prioritize visible scene/UI frames, then near-visible map cells, current actor animation, imminent effects, and background prefetch.
6. Upload decoded data on the render thread. Batch compatible texture uploads and draw calls without changing per-frame ordering or transparency semantics.
7. Maintain independent CPU and GPU LRU budgets. Pin currently visible/active assets; evict least-recently-used unpinned resources. Re-request safely after eviction.
8. Report missing pair, malformed index, out-of-range frame, unsupported variant and decode failure distinctly. Never silently substitute a random frame.

## 4. Map and scene model

The checked reference source declares a 52-byte MAP header and a packed 12-byte map-cell record containing three 16-bit image fields plus door index/offset, animation frame/tick, area and light bytes. Its map data is column-major (X-major, Y within each column). The Android reader must use bounded random access and verify this layout against the 10th-anniversary data.

Keep source meanings separate:
- ground image;
- middle image;
- foreground/object image;
- area/object-library selector;
- door state and offset;
- animation frame count, interval and blend flag;
- light metadata and collision/passability.

Do not flatten a cell into one bitmap. The scene renderer should compose ordered passes equivalent in behavior to the reference client: ground/map base, middle layer, row-ordered objects, actors/effects inserted at the correct map depth, foreground/overhang, then UI/messages/cursor overlays. Exact pass boundaries are to be finalized from source methods and 10th-anniversary screenshots.

Depth must be based on map row, object footprint/overhang and source draw-level metadata—not screen-Y sorting alone. Do not impose a one-tile or fixed-height cap on buildings and other tall sprites. Visibility culling must use the full anchored image bounds plus a conservative overscan margin.

## 5. Actor and animation model

An actor is a composition of independently resolved parts, not a single `Hum.wil` sprite. The resolver must select the correct body, hair, weapon, mount and effect libraries from appearance/features; each part retains its own frame and anchor. Action, direction and frame address come from source-compatible action tables. Weapon-before/body/after ordering may vary by animation frame.

Keep animation clocks independent of render FPS. The checked reference includes a 50 ms scene-animation tick and a 100 ms movement update, while human action tables carry their own frame intervals. These values are reference observations, not universal constants until verified against the target client. Rendering may run at display cadence and interpolate presentation without changing simulation/action timing.

## 6. Fixed logical canvas and touch mapping

- Logical scene: exactly 800 × 600.
- Compute one uniform scale: `s = min(surfaceWidth / 800, surfaceHeight / 600)`.
- Center the 800 × 600 viewport in the physical surface; leave unused bands as letterbox/pillarbox space.
- Render the whole scene, including map, actor, effects and source-coordinate UI, through the same viewport transform.
- Convert input back with `logicalX = (screenX - viewportLeft) / s` and `logicalY = (screenY - viewportTop) / s`; reject touches outside the viewport.
- No adaptive extra map columns, camera zoom slider, independent X/Y scaling or full-bleed world expansion in this mode.
- A virtual joystick may be a mobile-specific input affordance, but its movement vector must feed the same game movement model; source UI hit regions remain in logical 800 × 600 coordinates.

## 7. Sound, UI and hit regions

Treat interface images, hot regions, scene transitions, animation sequences and sound cues as related source data, not unrelated Android buttons. A screen definition must bind its background/layers, frame animation, hit regions, action identifiers and associated sound cues. Touch dispatch occurs after inverse viewport mapping. Hot regions must remain available for the full lifetime of their screen and must not disappear after initial loading. Mobile-only controls (such as joystick) are an explicit overlay and must not replace or mutate original hot-region definitions.

## 8. Module boundaries

- `ResourceCore`: file catalog, format/version validation, index lookup.
- `AssetDecoder`: WIL/WIX frame and palette decoding; MAP record decoding.
- `AssetScheduler`: asynchronous request queue, priority, deduplication and prefetch.
- `TextureManager`: render-thread GPU residency, batching and eviction.
- `SceneWorld`: map state, actors, movement/collision and simulation clocks.
- `ActorSystem`: appearance resolver, action state, multipart composition and sound events.
- `SceneRenderer`: ordered map/object/actor/effect/UI passes.
- `InputAdapter`: touch-to-logical mapping, source hot regions and optional joystick.
- `ViewportAdapter`: fixed 800x600 presentation transform shared by rendering and input.

Dependencies point inward: platform/UI code may call engine interfaces, but resource decoding and world semantics must not depend on Android Views or a particular graphics API.

## 9. Implementation sequence and acceptance gates

1. **Format proof:** inspect real 10th-anniversary WIL/WIX pairs; validate headers, index offsets, frame sizes, anchors and palette/transparency.
2. **Single-frame proof:** load one selected source frame from local storage, decode it, upload on render thread and display at the correct anchor in the 800x600 viewport.
3. **Map proof:** parse a real MAP file and render ground/middle/foreground layers with verified tile coordinates and animation metadata.
4. **Actor proof:** resolve one real character appearance and render body/hair/weapon parts with source action/direction/anchor/order rules.
5. **Scene proof:** verify tall-object occlusion, effects, sound cues and screen transitions against reference screenshots.
6. **Input proof:** verify source hot regions and continuous joystick movement after screen-to-logical coordinate mapping.
7. **Performance proof:** stress map traversal and repeated animation; record frame pacing, decode/upload stalls, CPU/GPU memory and cache churn.
8. **Device acceptance:** install a versioned APK, capture real screenshots and demonstrate continuous movement on a device. A successful Gradle/APK build alone is not visual acceptance.

Every APK build increments the version. A milestone is marked complete only with its corresponding evidence. This document records the target architecture; it does not claim these implementation gates have passed.
