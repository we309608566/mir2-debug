# Shared WIL/WIX archive core

## Status

The native runtime and the WIL preview JNI entry points now call the same
`mir2::assets` archive API:

- `loadWilLibraryFiles()` validates and reads the paired WIL/WIX index.
- `decodeWilImage()` decodes one indexed image into RGBA pixels.
- `WilArchive` owns the validated offsets, palette, pixel depth, record size,
  and file-layout metadata.
- `Frame` is the shared decoded-image value type.

Implementation: `android-engine/app/src/main/cpp/engine/assets/ResourceArchive.{h,cpp}`.

## Compatibility rules retained

- Standard legacy layout: WIL/WIX headers 56/48 bytes, 8-byte image records.
- Standard modern layout: WIL/WIX headers 60/52 bytes, 12-byte image records.
- Anniversary `#ILIB/#INDX` layout: 56/48 byte headers; version flag at WIL
  offset 40 selects the existing 12-byte versus 8-byte image record behavior.
- Indexed 8-bit palette images and 16-bit RGB565 images remain supported.
- Row orientation, anchor coordinates, and palette index zero transparency
  remain unchanged.

The format rules above are compatibility behavior copied from the previously
working native reader. They are not a claim that every client variant has
been independently validated against every archive.

## Ownership boundary

The archive module performs file/index validation and CPU-side image decoding.
It must not depend on Android UI, JNI, OpenGL, scene state, or global resource
paths. Callers own path discovery and decide when/how decoded images are
uploaded to GPU memory.

The preview UI stays in Kotlin. Its native preview calls are routed through
the same archive API as runtime image decoding, preventing a second parser
from drifting away from the game reader.

## Remaining migration

1. Add fixture-based tests for both standard layouts and the anniversary
   layout, including malformed/truncated index and image records.
2. Move MAP parsing into a separate CPU-only map asset module.
3. Move actor action grouping and decode scheduling into the asset pipeline.
4. Keep GL texture creation and deletion on the GL owner thread.
5. Remove remaining archive helpers from `NativeEngine.cpp` after MAP and
   preview metadata queries have been migrated.

No device rendering or touch acceptance is implied by a successful CMake/APK
build. Android emulator validation remains disabled per project instruction.
