# Antigravity AI Guide

You can open this repository in **Antigravity** and use an AI assistant to customize **HearthOS / Hearth Dock** for your exact phone, tablet, or car setup. Antigravity automatically reads `AGENTS.md` at the repo root, so the AI already knows the zero-Gradle build pipeline and safety rules.

---

## Ready-to-Use Prompt Templates

### 1. Set up this repo for my specific phone model
```text
Read AGENTS.md first. I want to set up Hearth Dock on my <YOUR_PHONE_MODEL> running LineageOS.
Check my connected device via `adb shell getprop` (model, ABI, Android SDK version, screen density/resolution),
verify my JDK 17 and Android SDK paths, build HearthDock/build.ps1, and tell me if any layout or permission adjustments are needed.
```

### 2. Configure Hearth Dock as a minimalist Spotify + Google Maps car/daily phone
```text
Read AGENTS.md and HearthDock/src/com/cyberos/dock/HomeDotService.java + MainActivity.java.
Configure the default pinned apps and floating quick dock so Spotify and Google Maps (or Organic Maps) are front and center,
hide any unused smart-home widgets I don't have, rebuild HearthDock.apk, and deploy via `adb install -r`.
```

### 3. Change the color palette & theme name
```text
Read AGENTS.md. I want to customize Hearth Dock's accent color and theme palette to <YOUR_COLORS, e.g. Emerald & Charcoal>.
Update the theme constants in MainActivity.java, StandbyHub.java, and PcStatsView.java (keeping zero allocations in PcStatsView.onDraw
and zero slashes in HearthOS / Hearth Dock branding), then rebuild and verify with `adb logcat -d -b crash`.
```

### 4. Safely debloat my LineageOS phone
```text
Read docs/LINEAGEOS_INSTALL_GUIDE.md and AGENTS.md.
List currently enabled user-facing system apps on my connected phone via `adb shell pm list packages -e`,
propose a safe debloat list for a minimalist Spotify + Maps setup, and wait for my confirmation before disabling anything.
CRITICAL: Never touch com.android.sdksandbox, com.android.systemui, com.android.phone, or com.android.launcher3 (if using gesture nav).
```

### 5. Build, deploy, and run a full health/RAM/crash check
```text
Build HearthDock/build.ps1, install via `adb install -r` to my connected device, grant MANAGE_EXTERNAL_STORAGE and SYSTEM_ALERT_WINDOW via appops,
set com.cyberos.dock as the HOME role holder, launch MainActivity, and verify:
1) `adb logcat -d -b crash` has zero new crashes
2) `com.android.sdksandbox` is enabled
3) Available RAM (`cat /proc/meminfo`) and active NotificationListenerService status.
```

### 6. Set up live PC Stats on my Windows PC
```text
Read PCStats/pc_stats.py and PCStats/install.ps1.
Help me verify Python + psutil, test `python PCStats/pc_stats.py --once` to confirm UDP broadcast packets reach my phone on port 47800,
and walk me through enabling LibreHardwareMonitor on localhost:8085 safely.
```

---

## AI Safety Checklist

Before accepting or running AI-generated changes on your device, double-check:
- [ ] **`com.android.sdksandbox` is NEVER disabled** (disabling it causes a fatal bootloop).
- [ ] **No `*.keystore`, `*.jks`, or personal device serials/IPs** are staged for git commit.
- [ ] **`PcStatsView.onDraw(Canvas)`** has zero object allocations.
- [ ] **`HearthDock/build.ps1`** exits with code `0` and `adb logcat -d -b crash` shows zero crashes after launch.
- [ ] **User-visible strings** use `HearthOS` or `Hearth Dock` (no slashes).
