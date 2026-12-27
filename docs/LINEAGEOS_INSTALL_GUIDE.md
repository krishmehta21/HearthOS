# LineageOS Install Guide (Minimalist Phone or Tablet)

This guide walks you through converting an old Android phone or tablet into a fast, distraction-free **Spotify + Google Maps** (or custom apps) device running **LineageOS** and **Hearth Dock** — without bloated Google Apps (GApps).

---

## Step 1: Identify Your Exact Device & CPU ABI

Before downloading **any** recovery or ROM, connect your device via USB (or check *Settings → About phone*) and verify:

1. **Exact Model Number & Codename** (e.g., `SM-T515` / `gta3xl`, `Pixel 4a` / `sunfish`, `moto g7` / `river`).
   - Carrier variants (Verizon/AT&T) often have locked bootloaders. Confirm your exact variant is unlockable.
2. **CPU ABI** (needed when sideloading APKs like Spotify or Maps):
   ```powershell
   adb shell getprop ro.product.cpu.abi
   ```
   - Modern phones: usually `arm64-v8a`
   - Older 32-bit phones/tablets: `armeabi-v7a`

---

## Step 2: Back Up & Unlock the Bootloader

> [!WARNING]
> Unlocking the bootloader **erases all data** on the device. Back up everything you care about first.

1. On the phone/tablet: *Settings → About phone → tap Build number 7 times* to enable **Developer options**.
2. Open *Settings → System → Developer options*:
   - Enable **OEM unlocking**
   - Enable **USB debugging**
3. Unlock the bootloader using your brand's method:
   - **Pixel / Motorola / OnePlus / Nothing**:
     ```powershell
     adb reboot bootloader
     fastboot flashing unlock   # (or fastboot oem unlock on older devices)
     ```
     Confirm on the device screen with Volume + Power.
   - **Samsung (Odin / Download Mode)**:
     Power off, hold **Volume Up + Volume Down** while plugging in USB to enter Download Mode, then long-press **Volume Up** to unlock the bootloader.

---

## Step 3: Flash Recovery & Install LineageOS

1. Download the official **LineageOS** build + **LineageOS Recovery** (or **TWRP** if recommended for your device) from [download.lineageos.org](https://download.lineageos.org/) or XDA for your exact codename.
   - *Note:* If no official build exists, check if your device supports **Project Treble GSI** (e.g. LineageOS / TrebleDroid GSI matching your `arm64` / `arm` + `ab` / `aonly` partition layout).
2. Flash recovery:
   - **Fastboot devices**: `fastboot flash recovery recovery.img` (or `fastboot flash boot boot.img` on A/B devices without a separate recovery partition — follow your device's LineageOS wiki page!).
   - **Samsung**: Flash `recovery.tar` in Odin's `AP` slot.
3. Boot into Recovery, choose **Factory reset → Format data/factory reset**.
4. Choose **Apply update → Apply from ADB** and sideload LineageOS:
   ```powershell
   adb sideload lineage-*.zip
   ```
   *(Skip GApps if you want a fast, minimal setup!)*
5. Reboot to system and complete the minimal first-time setup.

---

## Step 4: Minimalist Spotify + Google Maps (Without Bloated GApps)

You do **not** need full Google Apps to run Spotify and navigation:

### Option A: Pure APK Sideload (Simplest)
- **Spotify**: Download the universal or matching-ABI APK (`arm64-v8a` or `armeabi-v7a`) from APKMirror or **Aurora Store** (open-source Play Store client) and install:
  ```powershell
  adb install spotify.apk
  ```
- **Maps without Play Services**:
  - **Google Maps APK** can open and browse maps without Play Services, **but** login, saved places, and some location/voice features may prompt for Google Play Services or behave inconsistently.
  - **Zero-GApps alternatives**: **Organic Maps** (offline OpenStreetMap, fast, zero tracking) or **Magic Earth** (free turn-by-turn + traffic, works with zero Google services).

### Option B: microG (Best if you specifically want Google Maps)
- If you want **Google Maps** to work reliably with location, login, and saved places without full GApps, install **LineageOS for microG** (or flash microG via Magisk) instead of plain LineageOS.
- microG implements lightweight open-source Play Services stubs with minimal RAM/battery overhead.

---

## Step 5: Safe Debloat Checklist

> [!CAUTION]
> **CRITICAL WARNING — READ BEFORE DISABLING ANY PACKAGE!**
>
> **NEVER disable:**
> - **`com.android.sdksandbox`** — Disabling this on Android 13+ / LineageOS 20+ causes an immediate **fatal `system_server` bootloop** (`There should exactly one sdk sandbox package; found 0`)!
> - **`com.android.systemui`**
> - **`com.android.providers.*`** (MediaProvider, SettingsProvider, etc.)
> - **`com.android.phone`** / **`com.android.server.telecom`** (needed for cellular/SIM/emergency services)
> - **`com.android.launcher3`** if you use **Quickstep swipe-up gesture navigation**!

Safe packages to disable on a dedicated media/dock/car device (skip any you actually use, e.g., keep Dialer/Contacts/Messaging if it's your daily phone):

```powershell
# Safe bloat removal (example — omit dialer/contacts/messaging on a daily phone!)
adb shell pm disable-user --user 0 org.lineageos.audiofx
adb shell pm disable-user --user 0 org.lineageos.eleven
adb shell pm disable-user --user 0 org.lineageos.recorder
adb shell pm disable-user --user 0 com.android.gallery3d
adb shell pm disable-user --user 0 org.lineageos.etar
adb shell pm disable-user --user 0 com.android.printspooler
adb shell pm disable-user --user 0 com.android.bips
adb shell pm disable-user --user 0 com.android.stk
```

Always verify `com.android.sdksandbox` is still enabled afterward:
```powershell
adb shell pm list packages -e com.android.sdksandbox
```

---

## Step 6: Gesture Navigation & Optional Root

1. **Enable Gesture Navigation & Hide Bottom Pill**:
   ```powershell
   adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural
   adb shell cmd overlay enable org.lineageos.overlay.customization.navbar.nohint
   ```
   *(Keep `com.android.launcher3` enabled so Quickstep swipe-up stays smooth, while setting `com.cyberos.dock` as the `HOME` role holder.)*
2. **Optional Magisk Root**:
   - Hearth Dock works **without root** (the RAM chip falls back to `ActivityManager.killBackgroundProcesses`).
   - If you want `am force-stop` on heavy background apps or custom boot animation modules (`boot-assets/`), install **Magisk** by patching `boot.img` (or `recovery.img`) and flashing via fastboot/Odin.
   - *Note:* Stock LineageOS Recovery rejects unsigned zips (`status 2`). Always flash Magisk modules inside the Magisk app, not stock Recovery.
