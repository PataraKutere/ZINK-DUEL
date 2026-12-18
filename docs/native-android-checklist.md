# Native Android test checklist

The **ZINK Native FPS Test** launcher runs the OpenGL ES benchmark separately from the main game. Benchmark FPS does not measure the browser, WebView, online match, or LAN performance. Use an Android device with GLES 3.0 support and keep the main game and test launcher results separate.

1. Start with the device cool. Note Android version, model, selected refresh rate, and whether battery saver is on.
2. Open the native launcher in landscape. In the 35-object scene, check movement, touch look, reset, shot feedback, damage, and target respawn. Confirm the benchmark model renders instead of the fallback cube.
3. Repeat at 350 and 700 objects. For each, record idle, moving, and firing FPS, p95 frame interval, and count of frames over 34 ms after a warm-up, then repeat with battery saver on if evaluating a frame-rate cap.
4. Background and foreground the app. Look for stuck input, an unusable surface, or bogus FPS readings caused by the pause.
5. Run a separate two-device LAN test on the same Wi-Fi or hotspot. Confirm room discovery/join, a played round, and a clean second join. Do not substitute a loopback transport test for physical Wi-Fi.
6. Reopen the ordinary game launcher as a regression check.

A successful Actions build validates assembly, lint, unit tests and the debug APK signature, not GPU output or physical device performance. The Actions APK is a debug test build; the signed release workflow is separate. Do not uninstall an existing app with local settings merely to install an incompatible test APK.
