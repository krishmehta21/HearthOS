# Lightweight Apps Guide (Zero-GApps LineageOS)

Keeping an older Android phone or tablet snappy means avoiding heavy background services and ad-bloated Play Store apps. Below is a curated set of lean, mostly open-source (FOSS) apps that pair cleanly with **LineageOS** and **Hearth Dock** without requiring full Google Apps.

---

## Curated App Pack

| Category | Recommended Apps | Why It Fits |
| :--- | :--- | :--- |
| **App Store** | **F-Droid** + **Aurora Store** | F-Droid hosts clean FOSS apps; Aurora Store lets you download Play Store APKs (Spotify, Kindle, etc.) without installing Google Play Services. |
| **Browser** | **Cromite** or **LineageOS Jelly** | Cromite adds built-in adblocking and privacy hardening; Jelly is already built into LineageOS with a tiny footprint. |
| **File Manager** | **Material Files** | Open-source, zero ads, supports local storage, FTP/SMB, and optional root browsing. |
| **Gallery** | **Fossify Gallery** or **Aves Libre** | Fast offline photo/video browsing with zero cloud sync overhead. |
| **Maps & Navigation** | **Organic Maps** / **Magic Earth** / **Google Maps** | See the Google Maps vs. FOSS notes below before choosing. |
| **Music** | **Spotify** + **Auxio** | Spotify integrates directly with Hearth Dock's `MediaBridgeService` and synced LRCLIB lyrics; Auxio is a fast offline FOSS player for local MP3/FLAC files. |
| **E-Reader** | **KOReader** / **Librera Reader** / **Kindle** | KOReader and Librera are FOSS and handle EPUB/PDF cleanly; Amazon Kindle can be sideloaded for existing Kindle libraries. |
| **Notes & Ideas** | **Hearth Ideas (`IdeaTracker`)** or **Fossify Notes** | `IdeaTracker` is included in this repo (`ideas.json` local storage + ADB broadcast input); Fossify Notes is a clean offline checklist/note app. |

---

## Maps & Navigation: Google Maps vs. Zero-GApps Alternatives

- **Google Maps (APK without Play Services)**:
  - Installing the standalone Google Maps APK on a zero-GApps LineageOS device lets you open the app and browse maps, **but** account sign-in, saved places, reliable fused location, and voice turn-by-turn navigation often prompt for Google Play Services or behave inconsistently.
- **Best Options for Reliable Navigation**:
  1. **LineageOS for microG** (if you specifically need Google Maps): microG provides lightweight open-source Play Services stubs so Google Maps location and sign-in work without full GApps.
  2. **Organic Maps** (zero-GApps FOSS): Offline OpenStreetMap vectors, fast search, turn-by-turn directions, and zero tracking or background services.
  3. **Magic Earth** (zero-GApps freeware): Live traffic and turn-by-turn navigation without requiring Google Play Services.

---

## Quick Sideload & Install Tips

1. **Check your device's CPU ABI** before downloading APKs manually (e.g., from APKMirror):
   ```powershell
   adb shell getprop ro.product.cpu.abi
   ```
   - Most modern phones use `arm64-v8a`.
   - Older 32-bit phones and tablets use `armeabi-v7a` (or universal `nodpi` bundles).
2. **Install via ADB**:
   ```powershell
   adb install -r path\to\app.apk
   ```
3. **Use Aurora Store for automatic ABI matching**:
   - Install F-Droid first, then install **Aurora Store** from F-Droid (or download the Aurora Store APK directly).
   - Aurora automatically fetches the right split/ABI APK for your device without needing a Google Play Services framework.
4. **Keep Hearth Dock in control of Spotify**:
   - After installing Spotify, enable **Hearth Dock Spotify Media Bridge** under *Settings → Apps → Special app access → Notification access*.
