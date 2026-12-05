# MIR2 Android Engine

Isolated Android engine workspace. The original client and Crystal source trees under `references/` and `水晶-mir2/` remain read-only.

## Current milestone

- Kotlin Android host and fullscreen landscape surface.
- Continuous GLSurfaceView render loop.
- C++17 native renderer using OpenGL ES 2.0.
- EGL/context lifecycle delegated to GLSurfaceView.
- Requests Android all-files access for the user's local `/storage/emulated/0/mir2/` resource directory.

The current frame is deliberately a renderer smoke scene, **not** an imported character sprite. It proves the Android render surface and native frame loop only. The next milestone is to port the verified WIL/WIX reader into the engine, decode a real character frame, upload it as an RGBA texture, and draw that frame in the same scene.

## Build

From this directory, run `gradle :app:assembleDebug` with Android SDK and NDK installed.
