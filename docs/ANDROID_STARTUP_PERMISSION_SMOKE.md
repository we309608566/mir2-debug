# Android startup permission and resource smoke acceptance

This CI scenario verifies the first-launch path for the Android client.

## Automated checks

1. Install the debug APK with Android 11+ all-files access initially denied.
2. Start `com.dongyi.mir2/.MainActivity` and require the log marker
   `ALL_FILES_ACCESS_SETTINGS_OPENED`, proving the app proactively opened
   Android's all-files access settings page.
3. Simulate enabling `MANAGE_EXTERNAL_STORAGE`, return to the app, and require
   `ALL_FILES_ACCESS_GRANTED_ON_RESUME`.
4. Verify the embedded local server starts, the client completes its TCP
   handshake, and account/character requests work.
5. Verify a requested missing map ID fails with its own path and that movement
   is rejected when no valid map has been loaded.

## Device-only acceptance

CI does not create substitute game assets. The final client acceptance still
requires the user's original ten-year client files at
`/storage/emulated/0/mir2`, then checking the real MAP, WIL/WIX decoding,
map rendering, character frames, and movement on an Android device.
