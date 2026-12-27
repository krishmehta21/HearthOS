<#
.SYNOPSIS
    Safe, reversible LineageOS 20/21 debloat script for HearthOS devices.
.DESCRIPTION
    Disables bloat packages via `adb shell pm disable-user --user 0` while enforcing
    a strict NeverTouch deny-list (never disables com.android.sdksandbox, SystemUI,
    providers, launcher3, etc.). Supports -DryRun, -Restore, and -IncludeOptional.
#>
param(
    [switch]$DryRun,
    [switch]$Restore,
    [switch]$IncludeOptional
)

$ErrorActionPreference = "Stop"

# Critical system packages that MUST NEVER be disabled (e.g., disabling sdksandbox causes fatal bootloop)
$NeverTouchExact = @(
    "com.android.sdksandbox",
    "com.android.systemui",
    "com.android.settings",
    "com.android.phone",
    "com.android.bluetooth",
    "com.android.networkstack",
    "com.android.networkstack.tethering",
    "com.android.webview",
    "com.android.launcher3",
    "android"
)
$NeverTouchPrefixes = @(
    "^com\.android\.providers\.",
    "^com\.android\.server\."
)

$SafeDefaultPackages = @(
    "org.lineageos.audiofx",
    "com.android.contacts",
    "org.calyxos.backup.contacts",
    "com.android.gallery3d",
    "com.android.messaging",
    "org.lineageos.eleven",
    "com.android.dialer",
    "org.lineageos.recorder",
    "com.android.stk",
    "org.lineageos.etar",
    "com.android.printspooler",
    "com.android.printservice.recommendation"
)

$OptionalPackages = @(
    "org.lineageos.jelly",
    "com.android.deskclock"
)

function Test-IsNeverTouch([string]$pkg) {
    if ($NeverTouchExact -contains $pkg) { return $true }
    foreach ($rx in $NeverTouchPrefixes) {
        if ($pkg -match $rx) { return $true }
    }
    return $false
}

$adb = Get-Command adb -ErrorAction SilentlyContinue
if (-not $adb) {
    throw "adb not found in PATH. Install Android Platform-Tools and ensure adb is on PATH."
}

$devOut = & adb devices | Select-String -Pattern "\tdevice$"
if (-not $devOut) {
    throw "No authorized ADB device detected. Connect your device with USB Debugging enabled."
}

$targets = @($SafeDefaultPackages)
if ($IncludeOptional) {
    $targets += $OptionalPackages
}

$modeLabel = if ($Restore) { "RESTORE" } elseif ($DryRun) { "DRY-RUN" } else { "DEBLOAT" }
Write-Host "=== HearthOS Safe LineageOS $modeLabel ===" -ForegroundColor Cyan

foreach ($pkg in $targets) {
    if (-not $Restore -and (Test-IsNeverTouch $pkg)) {
        Write-Warning "SKIPPED (NeverTouch safety guard): $pkg"
        continue
    }

    if ($DryRun) {
        $action = if ($Restore) { "pm enable" } else { "pm disable-user --user 0" }
        Write-Host "[DryRun] adb shell $action $pkg"
        continue
    }

    $installed = (& adb shell pm list packages $pkg 2>$null) -join "`n"
    if ($installed -notmatch "package:$([regex]::Escape($pkg))(\s|$)") {
        Write-Host "  [skip] Not installed: $pkg" -ForegroundColor DarkGray
        continue
    }

    if ($Restore) {
        & adb shell pm enable $pkg | Out-Null
        Write-Host "  [enabled] $pkg" -ForegroundColor Green
    } else {
        & adb shell pm disable-user --user 0 $pkg | Out-Null
        Write-Host "  [disabled] $pkg" -ForegroundColor Yellow
    }
}

Write-Host "`nVerifying critical package com.android.sdksandbox..." -ForegroundColor Cyan
$sdkCheck = (& adb shell pm list packages -e com.android.sdksandbox 2>$null) -join "`n"
if ($sdkCheck -match "package:com\.android\.sdksandbox") {
    Write-Host "OK: com.android.sdksandbox is enabled." -ForegroundColor Green
} else {
    Write-Warning "com.android.sdksandbox was NOT found in enabled packages! Re-enabling immediately..."
    if (-not $DryRun) {
        & adb shell pm enable com.android.sdksandbox | Out-Null
    }
}
