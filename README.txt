GlassHome v5 (Android 12 / API 31 optimised source)
==================================================

Same exact layout, wallpaper (wall.png), clock font (o.ttf), dock, app drawer,
and customisable 4-column control centre as GlassHome v4, signed with the same
glasshome.keystore so it installs directly over your existing app.

What was fixed:
- AndroidManifest.xml: targetSdkVersion updated to 31 (Android 12), version 5.0
  (versionCode 5), added <queries> for Android 12 package visibility, added
  largeHeap="true" and screenLayout/smallestScreenSize configChanges.
- Glass.java: replaced the heavy per-frame drawVertices triangle mesh and
  per-frame LinearGradient allocations with cached shaders + fast frosted
  BitmapShader backdrop, and replaced naive blur with O(1) sliding-window blur
  at 1/10 scale. The Refraction option still adjusts bevel sheen and rim light.
- Control.java: cached all toggle states and slider levels so Tile.onDraw()
  makes zero Binder IPC calls; torch callbacks only invalidate the torch tile;
  removed per-pixel ScrollView invalidation; added Wi-Fi settings fallback.
- Tile.java: reused Path objects instead of allocating inside onDraw(), moved
  glass.setBounds() into onSizeChanged(), added zero-size guards.
- Main.java: removed the heavy RenderEffect blur on the full scene during
  drawer/control centre animations (replaced with a lightweight dim overlay),
  added .withLayer() on slide/fade animations, decoded wall.png as RGB_565
  (half the RAM), closed stream cleanly, added isDestroyed/isFinishing guards.
- build.sh / build.bat: auto-detects android-31 down to android-23, supports d8
  or dalvik-exchange, and builds GlassHome-v5.apk with glasshome.keystore.

How to build:
- Linux / macOS / Termux / Claude chat sandbox:
    chmod +x build.sh && ./build.sh
- Windows (JDK 17 + cmdline-tools at C:\android):
    build.bat
- Install via ADB:
    adb install -r GlassHome-v5.apk
