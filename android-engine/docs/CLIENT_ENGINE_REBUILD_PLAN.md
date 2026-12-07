# Client Engine Rebuild Plan

Status: approved direction; implementation has not yet been rebuilt or accepted.

## Scope decision

This branch is the clean rebuild track for the Android client. The existing resource-preview feature is the sole feature explicitly preserved. Its user-visible behavior and current WIL/WIX browsing workflow must remain unchanged while it is extracted behind a stable boundary. Do not redesign the preview screen as part of the engine rebuild.

All other client flow and gameplay presentation code is subject to audit, correction, replacement, or reconstruction. Existing APKs are diagnostic artifacts, not architecture constraints.

All work stays in `we309608566/mir2-debug`. The original Delphi reference trees and upstream repositories remain read-only. Keep the existing `main` branch intact while the rebuild is developed and verified on `engine-rebuild`.

## Non-negotiable compatibility goal

Reproduce the original client's behavior and responsibilities, not its Windows implementation details. Android may use different platform APIs, but must preserve source-grounded semantics for:

- scene lifecycle and scene transitions;
- parent/child window and control ownership;
- local, parent, world, logical-canvas and physical-screen coordinate transforms;
- draw order, clipping, transparency, anchors and hit testing;
- control state and event dispatch;
- WIL/WIX/MAP lookup, frame metadata, palette/transparency and animation timing;
- map composition, actor layering, occlusion and movement;
- protocol packet layout, session transitions and server response handling.

No coordinate, hitbox, animation, layer, protocol or resource-layout assumption is considered official until traced to source or validated against the target 10th-anniversary client data.

## Target architecture

### 1. Android platform adapter (Kotlin)
Owns Activity lifecycle, Android permissions, storage access, display/surface creation, touch collection, audio/device services and JNI boundary. It must not contain scene-specific layout logic or own game state.

### 2. Native client engine core (C++17)
Owns deterministic engine behavior and the hot paths shared by all scenes:

- main loop and fixed-step clocks;
- scene manager and scene lifecycle;
- window/control tree and event dispatch;
- coordinate spaces, viewport and input hit testing;
- resource catalogue, decoders, asynchronous I/O, CPU/GPU cache lifecycle;
- render command generation and ordered composition;
- map/world entities, actor animation, movement and occlusion;
- protocol codec, transport/session adapters and message queues.

The existing GLES implementation is a backend candidate, not a fixed design constraint. Retain GLES2 initially for device compatibility unless measured requirements prove it insufficient. Keep renderer APIs backend-independent so a later GLES3/Vulkan backend does not change scene/control/resource semantics.

### 3. Renderer backend
A single render thread owns the GL context and GPU objects. Scenes and controls submit render commands; they do not call GL directly. Composition must support off-screen scene rendering, ordered control/message/hint/cursor overlays, alpha blending, clipping, anchored sprites, map depth insertion and final presentation. Use original-source ordering, not an arbitrary fixed number of full-screen layers.

### 4. Resource subsystem
Separate file discovery, WIL/WIX/MAP indexing, frame metadata, decode, CPU cache, GPU upload, reference tracking, prefetch and eviction. Preserve raw source identity (library, image/frame index, dimensions, anchor, palette/transparency/version metadata). File reads and decoding occur off the render thread; GPU uploads occur on the GL-owning thread. Never evict resources still referenced by a live scene/frame.

### 5. Scene/window/control subsystem
Model the Delphi concepts explicitly: Scene -> Window -> Control, with TDControl-like base semantics, TDWindow ownership, TDButton state and callbacks. Child coordinates remain parent-local. Rendering and hit testing must use the same accumulated transforms and clipping rules. Do not implement original windows as unrelated Android ImageViews.

### 6. World and actor subsystem
Keep UI controls separate from world entities. Map tiles/objects, actors, NPCs, monsters, effects and players retain source metadata and map-space positions. Actor composition resolves body/hair/weapon/mount/effect parts and per-frame draw order. Occlusion follows the source map traversal/draw-level rules; screen-Y-only sorting and fixed actor layers are not acceptable substitutes.

### 7. Networking subsystem
Separate transport, packet framing/codec, session state, message dispatch and game services. Preserve the original login -> server list -> server selection -> endpoint/session transition -> character list flow. A local mock provider and real server provider implement the same business interfaces. Mock behavior must never be reported as real protocol verification.

### 8. Thread ownership
- Android main thread: platform lifecycle only.
- Engine/simulation thread: deterministic state updates and scene/control state.
- Resource workers: file I/O and CPU decoding with bounded concurrency.
- Render thread: sole owner of GL context, textures and GPU uploads.
- Network I/O: asynchronous receive/send and packet parsing, publishing immutable messages to engine queues.

Use explicit queues/snapshots and ownership rules. Avoid shared mutable UI/game state across threads.

## Preserve the resource preview

Before changing the current Activity, identify and extract the complete existing resource-preview workflow as a compatibility module. Preserve:
- library selection and WIL/WIX pairing behavior;
- image count/index inspection;
- batch thumbnail browsing and selection;
- full-size preview/enlargement;
- index entry and playback/display speed controls;
- local resource root and existing native decoder behavior.

Do not silently change the preview layout or interactions. First add regression evidence (screenshots/manual checklist and decoder comparisons), then move it with minimal behavior changes. It may temporarily remain hosted by the existing Android Activity while the engine is rebuilt.

## Migration plan

1. **Inventory and source trace**: map every current Kotlin/C++ responsibility; trace Delphi frame loop, DWinCtl, scene setup, WIL/WIX decoder and renderer, PlayScn/Actor draw order, and networking protocol paths. Record confidence and target-client verification gaps.
2. **Protect preview**: isolate its code and native entry points; add a preview-only smoke build/check before replacing the old scene flow.
3. **Engine skeleton**: establish platform bridge, engine lifecycle, clock, command queues, scene manager and logical viewport.
4. **Control system**: implement parent/child controls, visibility, state, clipping, draw traversal, reverse hit-test traversal and callbacks; port one original window as a vertical slice.
5. **Resource system**: port/audit the decoder and index structures; validate dimensions, anchors, transparency, frame count and offsets against actual 10th-anniversary assets.
6. **Renderer**: ordered off-screen composition, resource uploads, alpha, anchors, clipping and touch/render transform parity.
7. **Login flow**: rebuild login, region selection, character selection and gate animation from source data; preserve the requested button-function substitutions only.
8. **World/actors**: map parsing/composition, actor parts/actions, movement, depth and occlusion.
9. **Network**: validate packet/session behavior against original source and a compatible server; keep mock and real providers separate.
10. **Device acceptance**: repeated physical-device tests, screenshots, touch/hitbox tests, long-session memory and frame-time measurements.

Each stage must have source review, build verification and a testable acceptance checklist. APK build success alone is not visual or functional acceptance.

## Current known implementation risks

The current `MainActivity.kt` mixes Activity/platform setup, screen-specific Android View construction, resource decoding/caching, login flow, character selection, gate animation and preview UI. It contains repeated per-screen 800x600 transforms and separate ImageView/TextView touch behavior. This is not a reusable Delphi-style control tree.

The current native `NativeEngine.cpp` contains WIL/MAP decoding, GL setup, map/actor state, movement and rendering in one translation unit. It is a useful source of working code and must be audited before replacement; do not discard verified parser logic merely to achieve a clean directory structure.

The README and architecture documents describe a native rendering smoke engine, while the Activity has accumulated a separate View-based login/preview flow. Reconcile these two execution paths before adding features.

## Acceptance rule

A milestone is accepted only when its behavior is demonstrated on a real Android device or a reproducible test harness. Source-derived behavior must be linked to the relevant Delphi method/configuration and checked against the 10th-anniversary resources where applicable. Unknowns must be labelled unknown, not guessed.


## Implementation checkpoint — native core foundation

The first compiled native-core layer is now present:

- `app/src/main/cpp/EngineCore.h/.cpp`: backend-independent logical viewport transforms, scene lifecycle, scene manager, parent-local control bounds, visibility/enabled state, reverse-order child hit testing, and click callbacks.
- `NativeEngine.cpp`: the existing GLES render loop now owns a `ClientEngine` instance, forwards surface dimensions to its viewport, and advances the engine update clock each frame.
- `CMakeLists.txt`: compiles the new core as C++17 alongside the legacy native renderer.

This is an initial foundation, not a completed renderer or scene migration. The existing native map/actor renderer is still active, and the Kotlin screen flow still exists. The new control tree is not yet the owner of the login UI. Do not describe this checkpoint as the full engine being complete.

Next implementation work:
1. Add deterministic unit-level tests for viewport round trips, nested control transforms, clipping, and reverse hit order.
2. Inventory the exact preview-only functions and JNI calls; protect their current behavior before moving any code.
3. Trace Delphi `TDControl`, `TDWindow`, `TDButton` and scene creation paths, then implement the source-compatible control/render command contracts.
4. Move one small non-preview scene into the native scene system as a vertical slice before migrating the remaining flow.
