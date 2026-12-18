# Project notes — 2012scape Mobile (Darkan)

## Architecture / where things live
- This is a PojavLauncher-derived Android launcher. The actual game client (the software
  rasterizer, `ChoppyItemFixClass`, `CTCScreen`, etc.) is **not in this repo** — it is unpacked
  at runtime from `assets/singlerp` (single player) or downloaded. Rasterizer-level changes cannot
  be made here.
- Frame path: `AWTCanvasView` (presenter) polls `JREUtils.renderAWTScreenFrame(int[])` (native,
  in `src/main/jni/awt_bridge.c`), which pulls pixels from Cacio `CTCScreen.getCurrentScreenRGB()`
  in the game JVM, compares, and writes into the Android-side array; the presenter then blits it via
  `Bitmap.setPixels` + `canvas.drawBitmap`.
- `SinglePlayerSetup` passes `-Ddarkan.safemode=true`, forcing the client's software renderer
  (no GL for the world). GL env vars in `JREUtils.setJavaEnvironment` mostly matter for the
  LWJGL/Minecraft path, not this game.

## Build / verification limits
- This sandbox has no Android SDK/NDK/Gradle-Android toolchain and no C compiler, so the APK
  cannot be built or benchmarked here. Changes to `awt_bridge.c` / `AWTCanvasView.java` must be
  reviewed by hand; verify on a real device.

## Perf notes
- `renderAWTScreenFrame` uses a last-presented native snapshot (`screenLastScratch`) instead of
  re-reading the ART array, and the presenter backs off to 20 Hz when the picture is idle
  (`idlePolls`). `Debug.threadCpuTimeNanos()` is only called when `showStats` is on.
