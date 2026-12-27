# AGENTS.md — HearthOS & Hearth Dock

This file provides essential architectural context, build rules, and safety constraints for AI coding agents working in this repository.

---

## 1. Repository & Package Map

- **`HearthDock/`** (`com.cyberos.dock`) — Primary Android launcher, Spotify media dock, StandBy Hub, Wi-Fi File Drop server, and floating overlay.
  - `src/com/cyberos/dock/MainActivity.java` — Launcher home, landscape/portrait presets, horizontal app carousel, Workbench settings, Spotify cards + cover swipe, RAM chip, Night Red-Tint overlay, StandBy settings overlay.
  - `src/com/cyberos/dock/StandbyHub.java` — StandBy Hub (`SwipePager`, 5 clock faces: `FACE_EDITORIAL=0`, `FACE_FLIP=1`, `FACE_MONO=2`, `FACE_ANALOG=3`, `FACE_SOLAR=4`, independent Duo stacks, Local Photo Frame v2 with `dHash` dedupe & vignette, PC Stats page, `setHostActive(boolean)`).
  - `src/com/cyberos/dock/PcStatsView.java` — Custom `Canvas` view listening on UDP port `47800` (`"HearthPcStatsUdp"` thread, single `byte[1024]` buffer, `WifiManager.MulticastLock`, 6s `"PC offline"` timeout).
  - `src/com/cyberos/dock/FileDropServer.java` — Zero-dependency LAN HTTP server on port `8080` (Wi-Fi-only bind, 2-worker pool, 16 KB buffer, 500 MB cap, 4-digit random PIN, `< 5 KB` HTML, mDNS `_http._tcp.` `"HearthDrop"`, WebP downscale/transcode to `/sdcard/Pictures/HearthFrame`, other files to `/sdcard/Download/HearthDrop`).
  - `src/com/cyberos/dock/WorkbenchFileDropHelper.java` — In-StandBy File Drop toggle + `132dp` QR code card (`MiniQr`) + `clearOnColdBoot(Context)`.
  - `src/com/cyberos/dock/MiniQr.java` — Pure-Java ISO/IEC 18004 QR Code encoder (`encode`, `render`).
  - `src/com/cyberos/dock/HomeDotService.java` — Floating bottom dock overlay (`TYPE_APPLICATION_OVERLAY`).
  - `src/com/cyberos/dock/MediaBridgeService.java` — `NotificationListenerService` for Spotify `MediaSession` metadata, album art, and dominant color extraction.
  - `src/com/cyberos/dock/LyricsBridge.java` — Synced LRC fetcher (`https://lrclib.net/api/get`, `User-Agent: HearthDock/13.0`).
  - `src/com/cyberos/dock/CyberJazzWidgets.java` & `CyberFrameDrawable.java` — Custom Canvas views and zero-allocation panel drawables.
- **`IdeaTracker/`** (`com.cyberos.ideas`) — Lightweight companion note/idea app (`ideas.json`).
- **`PCStats/`** — Windows Python (`psutil` + optional LibreHardwareMonitor `localhost:8085`) UDP broadcaster on port `47800`.
- **`boot-assets/`** — Python script (`build_boot_assets.py`) generating obsidian/amber `bootanimation.zip`, `param.bin`, and Magisk module zips.

---

## 2. Hard Constraints (Do Not Violate)

1. **Zero-Gradle Build**:
   - `HearthDock` and `IdeaTracker` compile directly via `build.ps1`: `aapt2 compile` -> `aapt2 link` -> `javac -encoding UTF-8 --release 11` -> `d8 --min-api 26` -> `zipalign -f 4` -> `apksigner sign`.
   - **NO third-party Android/Java libraries**, **NO AndroidX**, **NO Gradle** (`minSdkVersion="26"`, `targetSdkVersion="33"`).
   - Always pass `-encoding UTF-8` to `javac` on Windows so Unicode symbols compile cleanly.
2. **Branding**:
   - All user-visible strings must say **`HearthOS`** or **`Hearth Dock`** (**strictly NO slashes**).
   - Keep internal Android package IDs (`com.cyberos.dock`, `com.cyberos.ideas`), class names, broadcast actions, and SharedPreferences keys (`"cyberdock"`, `"cyber_jazz_prefs"`) intact for upgrade compatibility.
3. **CRITICAL Android Safety**:
   - **NEVER disable `com.android.sdksandbox`** (causes a fatal `system_server` bootloop on Android 13+ / LineageOS 20+).
   - **Keep `com.android.launcher3` enabled** if Quickstep gesture navigation (`navigation_mode=2`) is used.
   - **Never commit `*.keystore`, `*.jks`, `*.apk`, `*.idsig`, `*.bin`, `*.tar`, or `*.zip` files** to git.
4. **Performance & Memory Rules**:
   - **`PcStatsView.onDraw(Canvas)` MUST have ZERO object allocations** (`new`, `String.format`, string concatenation, etc.). Pre-allocate all `Paint`, `RectF`, `Path`, and `String` fields when packets arrive or themes change.
   - Keep `PcStatsView` UDP socket/thread (`"HearthPcStatsUdp"`) active **only** when the PC page is visible, attached, and host resumed (`setHostActive(true)`).
   - Keep photo decoding memory-safe (`inSampleSize` + `Bitmap.Config.RGB_565`, recycle bitmaps cleanly).

---

## 3. IPC & Network Contracts

- **Bedside Lamp (`com.local.bedsidelamp`)**:
  - Outgoing from Hearth Dock: `com.local.bedsidelamp.dock.POWER` (`"on"`), `.RGB` (`"rgb"`), `.STATUS`.
  - Incoming to Hearth Dock: `com.cyberos.dock.LAMP_STATE`.
- **Ideas Tracker (`com.cyberos.ideas`)**:
  - Broadcast: `adb shell am broadcast -a com.cyberos.ideas.ADD -n com.cyberos.ideas/.IdeaReceiver --es title "..." --es tag "App"`.
- **Wi-Fi File Drop (`FileDropServer`)**:
  - HTTP `GET /?pin=XXXX`, `POST /upload` (`X-Pin` header or `?pin=`, multipart `file`), TCP port `8080`, Wi-Fi IPv4 interface only, never auto-starts at cold boot (`clearOnColdBoot`).
- **Live PC Stats (`PcStatsView` <-> `pc_stats.py`)**:
  - UDP broadcast on port `47800`, compact UTF-8 JSON `< 256` bytes every `2s`:
    `{"cpu":23.5,"cpu_temp":54.0,"ram":61.2,"gpu":12.0,"gpu_temp":46.0}`
  - Validated ranges: `cpu`/`ram`/`gpu` in `0..100`, `cpu_temp`/`gpu_temp` in `-20..150` (`null` allowed for optional fields -> displays `"--"`).

---

## 4. Verification Checklist After Edits

1. Run `HearthDock\build.ps1` and confirm exit code `0`.
2. If deploying to a connected device:
   - `adb install -r HearthDock\HearthDock.apk` (or `CyberDock.apk` output)
   - `adb shell appops set com.cyberos.dock MANAGE_EXTERNAL_STORAGE allow`
   - `adb logcat -d -b crash` -> verify **0** crash entries
   - `adb shell pm list packages -e com.android.sdksandbox` -> verify still enabled
