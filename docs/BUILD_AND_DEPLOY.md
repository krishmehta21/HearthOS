# Build & Deploy Guide

This guide covers building **Hearth Dock** (`HearthDock`) and **IdeaTracker** from source on Windows, deploying to your Android phone or tablet over ADB, and setting up the optional Windows **PCStats** companion.

---

## 1. Prerequisites

1. **Windows 10/11** with PowerShell 5.1+.
2. **JDK 17** (Temurin / Eclipse Adoptium recommended):
   - Install from [adoptium.net](https://adoptium.net/) or ensure `JAVA_HOME` / `PATH` points to JDK 17.
3. **Android SDK** (via Android Studio or Android Command-line Tools):
   - Install at least one `build-tools` (e.g., `35.0.0` or `36.0.0`) and one `platforms/android-*` (`android-33` or newer, e.g., `android-35`).
   - `build.ps1` auto-detects `$env:ANDROID_HOME`, `$env:ANDROID_SDK_ROOT`, or `%LOCALAPPDATA%\Android\Sdk`.
4. **ADB (`platform-tools`)** in `PATH` and **USB Debugging** enabled on your device.

---

## 2. Build Hearth Dock (`HearthDock\build.ps1`)

`HearthDock` uses a fast zero-Gradle pipeline (`aapt2` → `javac -encoding UTF-8 --release 11` → `d8` → `zipalign` → `apksigner`):

```powershell
cd HearthDock
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

### Keystore Notes
- If `hearthdock.keystore` does not exist in `HearthDock\`, `build.ps1` automatically creates a local debug keystore using `keytool` (protected by `$env:HEARTH_KEYSTORE_PASS` if set, or a local placeholder).
- **Never commit `*.keystore` or `*.jks` files to git.**
- If upgrading an existing device install, always sign with the **same keystore** or Android will reject the update (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).

---

## 3. Install & Grant Permissions on Android

```powershell
# 1. Install the built APK
adb install -r .\HearthDock\HearthDock.apk

# 2. Allow Storage access (needed for Wi-Fi File Drop -> HearthFrame / HearthDrop)
adb shell appops set com.cyberos.dock MANAGE_EXTERNAL_STORAGE allow

# 3. Allow Floating Quick Dock overlay
adb shell appops set com.cyberos.dock SYSTEM_ALERT_WINDOW allow

# 4. Set Hearth Dock as default Home launcher
adb shell cmd role add-role-holder android.app.role.HOME com.cyberos.dock

# 5. Launch Hearth Dock
adb shell am start -n com.cyberos.dock/.MainActivity
```

### Enable Spotify Live Media Bridge (`NotificationListenerService`)
On your phone/tablet:
1. Open **Settings → Apps → Special app access → Notification access** (or *Notifications → Notification read, reply & control*).
2. Enable **Hearth Dock Spotify Media Bridge**.

Or verify via ADB:
```powershell
adb shell settings get secure enabled_notification_listeners
```

### Create Photo Frame & File Drop Folders (Optional)
Hearth Dock creates these automatically on upload, or you can pre-create them:
```powershell
adb shell mkdir -p /sdcard/Pictures/HearthFrame /sdcard/Download/HearthDrop
```

---

## 4. Optional: Windows PC Stats Companion (`PCStats`)

To stream live CPU, RAM, and CPU/GPU temperatures to StandBy Hub's **PC** page:

```powershell
cd PCStats
powershell -NoProfile -ExecutionPolicy Bypass -File .\install.ps1
```

This installs `psutil`, locates `pythonw.exe`, and registers a hidden logon Task Scheduler job (`HearthOS-PCStats`) broadcasting compact JSON on UDP port `47800`.

### LibreHardwareMonitor Setup (for Temps & GPU Load)
1. Download **LibreHardwareMonitor** and run it as **Administrator**.
2. Set it to start elevated at login (*Options → Run on Windows Startup*, or via Task Scheduler *"Run with highest privileges"*).
3. Enable its local web server: *Options → Remote Web Server → Port `8085` → Run*.
4. **Firewall Security Note:** LibreHardwareMonitor binds its HTTP server to `0.0.0.0:8085` rather than `localhost` only. Keep **Windows Firewall blocking inbound TCP 8085** (do not add an inbound allow rule) so only `http://localhost:8085/data.json` on your own PC can query it.

To remove the PCStats background task later:
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\PCStats\uninstall.ps1
```

---

## 5. Troubleshooting

- **`install-incremental` exception during `adb install -r`**: Harmless on LineageOS / older `adbd` builds; `adb` automatically falls back to streamed install and prints `Success`.
- **`status 2` when flashing a zip in LineageOS Recovery**: Stock LineageOS Recovery rejects unsigned zips. Flash Magisk modules from the Magisk app instead.
- **`adb root` disconnects USB**: Normal on some GSI/userdebug builds. Use `adb shell su -c "..."` instead of `adb root`.
- **Health check after any change**:
  ```powershell
  adb logcat -d -b crash
  adb shell pm list packages -e com.android.sdksandbox
  ```
