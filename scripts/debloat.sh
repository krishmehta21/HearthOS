#!/usr/bin/env sh
# Safe, reversible LineageOS 20/21 debloat script for HearthOS devices.
# Never disables com.android.sdksandbox, SystemUI, providers, launcher3, etc.

set -eu

DRY_RUN=0
RESTORE=0
INCLUDE_OPT=0

for arg in "$@"; do
  case "$arg" in
    --dry-run) DRY_RUN=1 ;;
    --restore) RESTORE=1 ;;
    --include-optional) INCLUDE_OPT=1 ;;
    -h|--help)
      echo "Usage: $0 [--dry-run] [--restore] [--include-optional]"
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

command -v adb >/dev/null 2>&1 || { echo "Error: adb not found in PATH." >&2; exit 1; }
if ! adb devices | grep -qE '[[:space:]]device$'; then
  echo "Error: No authorized ADB device detected." >&2
  exit 1
fi

is_never_touch() {
  case "$1" in
    com.android.sdksandbox|\
    com.android.systemui|\
    com.android.settings|\
    com.android.phone|\
    com.android.bluetooth|\
    com.android.networkstack|\
    com.android.networkstack.tethering|\
    com.android.webview|\
    com.android.launcher3|\
    android|\
    com.android.providers.*|\
    com.android.server.*)
      return 0
      ;;
    *)
      return 1
      ;;
  esac
}

SAFE_DEFAULT="
org.lineageos.audiofx
com.android.contacts
org.calyxos.backup.contacts
com.android.gallery3d
com.android.messaging
org.lineageos.eleven
com.android.dialer
org.lineageos.recorder
com.android.stk
org.lineageos.etar
com.android.printspooler
com.android.printservice.recommendation
"

OPTIONAL_PKGS="
org.lineageos.jelly
com.android.deskclock
"

TARGETS="$SAFE_DEFAULT"
if [ "$INCLUDE_OPT" -eq 1 ]; then
  TARGETS="$TARGETS $OPTIONAL_PKGS"
fi

echo "=== HearthOS Safe LineageOS Debloat ==="
for pkg in $TARGETS; do
  [ -n "$pkg" ] || continue

  if [ "$RESTORE" -eq 0 ] && is_never_touch "$pkg"; then
    echo "WARNING: SKIPPED (NeverTouch safety guard): $pkg" >&2
    continue
  fi

  if [ "$DRY_RUN" -eq 1 ]; then
    if [ "$RESTORE" -eq 1 ]; then
      echo "[DryRun] adb shell pm enable $pkg"
    else
      echo "[DryRun] adb shell pm disable-user --user 0 $pkg"
    fi
    continue
  fi

  if ! adb shell pm list packages "$pkg" 2>/dev/null | grep -qx "package:$pkg"; then
    echo "  [skip] Not installed: $pkg"
    continue
  fi

  if [ "$RESTORE" -eq 1 ]; then
    adb shell pm enable "$pkg" >/dev/null
    echo "  [enabled] $pkg"
  else
    adb shell pm disable-user --user 0 "$pkg" >/dev/null
    echo "  [disabled] $pkg"
  fi
done

echo ""
echo "Verifying critical package com.android.sdksandbox..."
if adb shell pm list packages -e com.android.sdksandbox 2>/dev/null | grep -qx "package:com.android.sdksandbox"; then
  echo "OK: com.android.sdksandbox is enabled."
else
  echo "WARNING: com.android.sdksandbox was NOT found in enabled packages! Re-enabling..." >&2
  if [ "$DRY_RUN" -eq 0 ]; then
    adb shell pm enable com.android.sdksandbox >/dev/null
  fi
fi
