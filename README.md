# HearthOS & Hearth Dock

**Give your old phone a second life — a fast, low-RAM custom OS experience on LineageOS.**

Built with zero external Android dependencies and a pure zero-Gradle PowerShell build pipeline, **Hearth Dock** turns an old Android phone or tablet into a responsive obsidian-and-amber media player, StandBy desk/car display, and lightweight app hub.

> **Zero-Setup Install:** Download prebuilt **`HearthDock.apk`** and **`IdeaTracker.apk`** from **[GitHub Releases (`v1.0.0`)](https://github.com/krishmehta21/HearthOS/releases/tag/v1.0.0)** and install via `adb install -r HearthDock.apk`.
>
> **Branding:** All user-visible UI and assets use **`HearthOS`** or **`Hearth Dock`** (no slashes).

---

## Screenshots

### Home Layouts — Landscape & Portrait

| Landscape Home (`Classic v7`) | Landscape (`Apps First`) | Portrait (`Music Stand`) |
| :---: | :---: | :---: |
| ![Hearth Dock Landscape Home](screenshots/home-landscape.png) | ![Hearth Dock Landscape Apps First](screenshots/home-land-apps-first.png) | ![Hearth Dock Portrait Music Stand](screenshots/home-portrait.png) |

### Apps, Now Playing & Workbench

| App Drawer | Full-Screen Now Playing | Launcher Workbench |
| :---: | :---: | :---: |
| ![Hearth Dock App Drawer](screenshots/app-drawer.png) | ![Hearth Dock Now Playing](screenshots/now-playing.png) | ![Hearth Dock Workbench](screenshots/workbench.png) |

### StandBy Hub Clock Faces

| Editorial | Retro Flip | Minimal Mono |
| :---: | :---: | :---: |
| ![StandBy Editorial Clock](screenshots/standby-editorial.png) | ![StandBy Flip Clock](screenshots/standby-flip.png) | ![StandBy Mono Clock](screenshots/standby-mono.png) |

| Watchmaker Analog | Solar Glow |
| :---: | :---: |
| ![StandBy Analog Clock](screenshots/standby-analog.png) | ![StandBy Solar Clock](screenshots/standby-solar.png) |

### StandBy Duo, PC Stats & Settings

| Duo Widgets (Landscape) | Duo Widgets (Portrait) |
| :---: | :---: |
| ![StandBy Duo Landscape](screenshots/standby-duo-land.png) | ![StandBy Duo Portrait](screenshots/standby-duo-port.png) |

| Live PC Telemetry | In-StandBy Settings Overlay |
| :---: | :---: |
| ![StandBy PC Stats](screenshots/standby-pc-stats.png) | ![StandBy Settings Overlay](screenshots/standby-settings.png) |

### Boot Branding

| Boot Splash Logo | Boot Animation |
| :---: | :---: |
| ![HearthOS Boot Logo](boot-assets/preview_boot_logo.png) | ![HearthOS Boot Animation](boot-assets/preview_boot_anim.png) |

---

## Key Features

- **Phone + Tablet Adaptive UI**: Automatically scales padding, typography, tile grids, notch/cutout insets, and bottom pill scrolling for narrow portrait phones, short landscape phones, and full tablets.
- **Horizontal App Carousel & Presets**: Smooth 2-row all-apps carousel plus multiple landscape and portrait home presets.
- **Spotify Live Media Bridge & Cover Swipe**:
  - Live track metadata, album art, extracted dominant colors, frosted backdrop, peekaboo vinyl, and synced LRCLIB lyrics (`Now Playing`).
  - Full-card horizontal swipe left/right to skip next/previous track with fluid transition animations, plus a top-right snooze toggle (`⏸`/`▶`).
- **StandBy Hub (4 Swipeable Pages + Vertical Gestures)**:
  1. **5 Custom Clock Faces**: *Editorial*, *Flip*, *Mono*, *Analog*, and *Solar* (swipe up/down or tap pill to cycle).
  2. **Duo Side-by-Side Widgets**: Independent left & right vertical widget stacks (mini clocks, battery/temp, date, live RAM meter, focus timer, device status).
  3. **Local Photo Frame**: Reads `/sdcard/Pictures/HearthFrame`, downsamples cleanly (`RGB_565`), skips near-duplicates (`dHash`), and applies a cinematic vignette.
  4. **Live PC Stats**: Receives real-time CPU, CPU temp, RAM, GPU, and GPU temp over LAN UDP port `47800` with zero allocations inside `onDraw`.
  - **Night Red-Tint**: Sleep-safe red dim mode across both StandBy and Home dock.
- **Wi-Fi File Drop with QR Auto-PIN & WebP Transcoding**:
  - Built-in LAN HTTP upload server on port `8080` with a per-session 4-digit PIN, scannable QR code (`MiniQr`), mDNS (`HearthDrop`), and multi-photo upload.
  - Automatically downscales & transcodes incoming photos to compact `.webp` (`max 1280px`) in `/sdcard/Pictures/HearthFrame` and saves other files to `/sdcard/Download/HearthDrop`.
- **Root-Optional RAM Cleaner & Floating Quick Dock**:
  - Tap the RAM chip to clear background processes (uses `ActivityManager.killBackgroundProcesses`, plus `am force-stop` via Magisk if rooted).
  - Global floating bottom dock overlay (`HomeDotService`) that adapts to installed apps (such as Spotify, Google Maps, Kindle, Lamp, Ideas).

---

## Quick Start Guides & Scripts

- **[LineageOS Install Guide](docs/LINEAGEOS_INSTALL_GUIDE.md)** — Flash LineageOS on an old Android phone or tablet and set up a fast, minimalist Spotify + Google Maps device without bloated GApps.
- **[Lightweight Apps Guide](docs/LIGHTWEIGHT_APPS.md)** — Curated FOSS/lean app pack (browser, file manager, gallery, maps, music, e-reader, Aurora Store) for zero-GApps LineageOS.
- **[Build & Deploy Guide](docs/BUILD_AND_DEPLOY.md)** — Set up JDK 17 + Android SDK, run `HearthDock/build.ps1`, grant required ADB permissions, and configure Windows `PCStats`.
- **[Antigravity AI Guide](docs/ANTIGRAVITY_AI_GUIDE.md)** — Copy-pasteable prompts to customize HearthOS for your exact phone model using Antigravity.
- **[Safe Debloat Scripts](scripts/debloat.ps1)** ([POSIX shell](scripts/debloat.sh)) — Reversible debloat helpers with `-DryRun` / `-Restore` and a hard-coded `com.android.sdksandbox` guard.
- **[AGENTS.md](AGENTS.md)** — Architectural map, IPC contracts, and safety rules for AI coding assistants.

---

## Verified Benchmarks (SM-T515 — 1.8 GB RAM, Exynos 7904, LineageOS 20)

Real measurements captured over ADB on a Samsung Galaxy Tab A 10.1 (`SM-T515`, `armeabi-v7a`, LineageOS 20, zero GApps; no synthetic stock-ROM comparison was run):

| Metric | Measured Value |
| :--- | :--- |
| **Hearth Dock APK (`CyberDock.apk`)** | `123,357 bytes` (`120.5 KiB`) |
| **IdeaTracker APK (`IdeaTracker.apk`)** | `16,852 bytes` (`16.5 KiB`) |
| **Hearth Dock Launch (`am start -W -S`, 3 runs, `WARM`)** | `767 ms` / `787 ms` / `785 ms` (**Avg: `779.7 ms`** Total, `795.7 ms` Wait) |
| **IdeaTracker Launch (`am start -W -S`, 2 runs, `COLD`)** | `614 ms` / `577 ms` (**Avg: `595.5 ms`** Total, `603.5 ms` Wait) |
| **Hearth Dock Memory (`dumpsys meminfo`)** | `TOTAL PSS: 76,278 kB` (`74.5 MB`) · `TOTAL RSS: 122,716 kB` (`119.8 MB`) |
| **IdeaTracker Memory (`dumpsys meminfo`)** | `TOTAL PSS: 39,092 kB` (`38.2 MB`) · `TOTAL RSS: 81,324 kB` (`79.4 MB`) |
| **System RAM (`/proc/meminfo`)** | `1,818,904 kB` (`1,776.3 MB`) total · `481,428 kB` (`470.1 MB`) available |
| **`/data` Storage (`df -h /data`)** | `25G` total · `1.0G` used (`5%`) · `24G` available |

---

## Repository Layout

```text
HearthOS/
├── AGENTS.md                        # AI assistant architecture & safety rules
├── LICENSE                          # MIT License
├── README.md                        # Project overview, benchmarks & screenshots
├── .gitignore                       # Ignores build artifacts, keystores, and firmware blobs
├── HearthDock/                      # Main Android launcher & StandBy app (zero-Gradle)
│   ├── AndroidManifest.xml
│   ├── build.ps1                    # Portable aapt2 + javac + d8 + zipalign + apksigner script
│   ├── res/
│   └── src/com/cyberos/dock/
├── PCStats/                         # Optional Windows PC hardware telemetry broadcaster
│   ├── pc_stats.py
│   ├── requirements.txt
│   ├── install.ps1
│   └── uninstall.ps1
├── IdeaTracker/                     # Lightweight companion scratchpad app
│   ├── AndroidManifest.xml
│   ├── build.ps1
│   ├── res/
│   └── src/com/cyberos/ideas/
├── boot-assets/                     # Obsidian + amber boot logo & bootanimation generator
│   ├── build_boot_assets.py
│   ├── preview_boot_logo.png
│   └── preview_boot_anim.png
├── scripts/                         # Reversible LineageOS safe debloat scripts
│   ├── debloat.ps1
│   └── debloat.sh
├── screenshots/                     # Live tablet screenshots
└── docs/
    ├── LINEAGEOS_INSTALL_GUIDE.md
    ├── LIGHTWEIGHT_APPS.md
    ├── BUILD_AND_DEPLOY.md
    └── ANTIGRAVITY_AI_GUIDE.md
```

---

## Critical Safety Notice

> [!CAUTION]
> **NEVER disable `com.android.sdksandbox`** on Android 13+ / LineageOS 20+ devices! Doing so causes a fatal `system_server` bootloop (`There should exactly one sdk sandbox package; found 0`).
>
> **Never commit `*.keystore`, `*.jks`, or personal device backups** to git. `build.ps1` generates a local debug keystore if one is missing; keep your signing keys private.

---

## Credits & License

Created as a personal minimalist command dock for LineageOS devices. Released under the **[MIT License](LICENSE)** — feel free to fork, customize, and adapt for your own phones and tablets.
