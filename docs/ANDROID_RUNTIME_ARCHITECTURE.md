# Android Runtime Architecture

## Platform rule

The PC client is a behavioral and file-format reference, not an execution template. Preserve compatible MAP/WIL/WIX data, movement rules, animation definitions, and wire protocol where verified. Replace DirectDraw/GDI, the Windows message pump, synchronous disk access, and mouse-only input with Android-native runtime services.

## Runtime layers

1. **Input/UI** — touch joystick, walk/run mode, HUD and menus. UI events publish input state; they do not perform movement or resource I/O.
2. **Simulation** — fixed-step movement, direction quantization, map collision, door state, actor occupancy, animation state, and camera target. Simulation cadence is independent of display refresh.
3. **Renderer** — hardware-accelerated Android rendering initially; evaluate an OpenGL ES 3.0 sprite-batch backend after measuring the Canvas baseline. Renderer consumes immutable visible-scene snapshots and must not read files or wait on sockets.
4. **Resource pipeline** — scan, validate, decode and preload on a dedicated worker. WIL decoding must be validated against real 10th-anniversary WIL data before declaring the format complete. Keep CPU decode cache and GPU texture cache separate.
5. **Transport** — socket requests on a network executor; never share its queue with resource decoding or frame rendering.
6. **Local server/storage** — embedded TCP server and SQLite persistence; independent of rendering lifecycle.

## Resource loading policy

- Read only the visible map region plus a small directional prefetch margin.
- Decode an image once per cache residency; never decode or seek a WIL file from the drawing callback.
- Preload all frames of a visible animated object cycle, then advance frame selection using the original 50 ms map animation tick.
- Bound memory by a device-aware global budget. Do not allocate a fixed large cache independently for every Objects library.
- Upload textures lazily and batch by texture/page where the GPU backend supports it.
- Release/recreate GPU objects across surface/context loss; retain validated CPU-side source data as budget permits.

## Rendering policy

- Preserve the original visual order and Y-depth interleaving of tall objects and actors.
- Build a visible draw list when the camera/map state changes, rather than scanning every map cell for every display frame.
- Separate static ground, middle layer, animated objects, actors, and HUD invalidation.
- Use nearest-neighbor sampling for original pixel art unless device tests show a specific compatibility requirement.
- Keep logical map coordinates independent from device pixels and screen refresh rate.

## Movement policy

- Joystick input is a continuous direction state, not a packet generator.
- A fixed simulation step evaluates direction, walk/run mode, diagonal constraints, destination and intermediate-cell collision, doors, and actor occupancy.
- The local client may predict responsive movement, but server authority and reconciliation must be explicit; do not blindly send one request per rendered frame.
- Animation timing follows action state and movement cadence, not Android view invalidation timing.

## Current implementation assessment (2026-12-02)

- The current MapRendererView is an experimental hardware-accelerated Canvas path, not the final renderer.
- WIL decode layout and palette semantics remain unverified against the actual 10th-anniversary Hum.wil LFS payload.
- Object WIL libraries are lazily opened; cache budgets are still per-library and require consolidation into a device-aware global budget.
- A first performance correction removed forced software rendering and preloads visible animation frames instead of scanning/reloading on every 50 ms animation tick.
- Resource decoding has been separated from the single-thread socket executor.
- The renderer still scans visible cells on each draw and issues individual bitmap draw calls. Next work: immutable visible draw lists, instrumentation, then decide Canvas batching versus GLES 3.0 from measured frame time and memory.
- Existing emulator smoke validates installation, startup, and local socket flow only; it does not validate real-resource visual correctness or sustained frame rate.

## Acceptance gates

1. Verify real MAP/WIL/WIX headers and image samples from the official 10th-anniversary dataset.
2. Show a real map and character with correct scale, transparency, and offsets.
3. Demonstrate stable camera scrolling and correct foreground/actor occlusion.
4. Demonstrate eight-direction joystick movement, collision, walk/run cadence, and stop-on-release.
5. Measure frame time, decode latency, cache hit rate, CPU, memory, and thermal behavior on at least one low/mid-range Android device.
6. Only then select and optimize the final rendering backend.
