package com.cyberos.dock;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * CYBER JAZZ v10.0 — Multi-Preset Studio Launcher (Apps-First + Top Player + Split + Bento).
 * - Switch between 4 landscape layouts right inside Workbench -> LAYOUT:
 *   0: Apps First (Hero)
 *   1: Split Studio (Apps + Vertical Spotify)
 *   2: Top Player + Big Apps (user's exact 12x8 JSON layout, default)
 *   3: Balanced Bento
 * - Permanently removes VOL/RAM/BAT rotary dials.
 * - Zero continuous animation loops, cached 96x144 backdrop, 30s telemetry polling.
 * - Empty slots stay empty when unpinned (never auto-refills).
 * - 12-hour clock format everywhere.
 */
public class MainActivity extends Activity {

    private static final int SCR_HOME = 0;
    private static final int SCR_NOW_PLAYING = 1;
    private static final int SCR_DRAWER = 2;
    private static final int SCR_WORKBENCH = 3;
    private static final int SCR_STANDBY = 4;

    private static final int PRESET_APPS_FIRST = 0;
    private static final int PRESET_SPLIT_STUDIO = 1;
    private static final int PRESET_TOP_PLAYER = 2;
    private static final int PRESET_BENTO = 3;
    private static final int PRESET_CLASSIC_V7 = 4;

    private static final int PORT_THUMB_HERO = 0;
    private static final int PORT_EDITORIAL = 1;
    private static final int PORT_MUSIC_STAND = 2;

    private static final String[] LAND_PRESET_NAMES = {
            "Apps First (Hero)",
            "Split Studio",
            "Top Player + Big Apps",
            "Balanced Bento",
            "Classic (v7)"
    };
    private static final String[] LAND_PRESET_DESCS = {
            "Slim top bar, huge apps center, wide Spotify bottom",
            "Big apps left, tall Spotify + timer right",
            "Header + Spotify top, timer/note rail, massive apps",
            "Clock & timer left, apps right, wide Spotify bottom",
            "Original clock, wave, dials, player left & apps right"
    };

    private static final String[] PORT_PRESET_NAMES = {
            "Thumb-Zone Player + Big Apps",
            "Editorial Clock + Balanced Grid",
            "Music Stand (Big Art)"
    };
    private static final String[] PORT_PRESET_DESCS = {
            "Clock top, big apps middle, Spotify in thumb zone",
            "Clock + timer/note top, balanced apps, Spotify bottom",
            "Large album art showcase top, apps & timer below"
    };

    private static final int WB_LAYOUT = 0;
    private static final int WB_THEMES = 1;
    private static final int WB_WIDGETS = 2;
    private static final int WB_DOCK = 3;
    private static final int WB_GESTURES = 4;

    private static final String PREFS = "cyber_jazz_prefs";
    private static final String K_NAME = "user_name";
    private static final String K_NOTE = "focus_note";
    private static final String K_PRESET = "layout_preset";
    private static final String K_PORT_PRESET = "port_preset";
    private static final String K_THEME = "theme_idx";
    private static final String K_FONT = "font_mode";
    private static final String K_OPACITY = "card_opacity";
    private static final String K_WARMTH = "warmth_pct";
    private static final String K_GLOW = "accent_glow";
    private static final String K_DYNAMIC_BG = "dynamic_bg";
    private static final String K_PINNED = "pinned_pkgs";
    private static final String K_DOCK_PKGS = "dock_pkgs";
    private static final String K_TIMER_MIN = "timer_min";
    private static final String K_GRID_COLS = "grid_cols";
    private static final String K_PORT_COLS = "port_cols";
    private static final String K_ICON_SIZE = "icon_size_mode"; // 0=S, 1=M, 2=L

    private static final String K_W_CLOCK = "w_clock";
    private static final String K_W_TIMER = "w_timer";
    private static final String K_W_PLAYER = "w_player";
    private static final String K_W_LABELS = "w_labels";
    private static final String K_W_GRID = "w_grid";
    private static final String K_W_TILE_BG = "w_tile_bg";
    private static final String K_W_TILE_GLOW = "w_tile_glow";
    private static final String K_W_NOTE = "w_note";
    private static final String K_W_STATUS = "w_status";
    private static final String K_W_LAMP = "w_lamp";

    private static final String LAMP_PKG = "com.local.bedsidelamp";
    private static final String LAMP_ACTION_POWER = "com.local.bedsidelamp.dock.POWER";
    private static final String LAMP_ACTION_RGB = "com.local.bedsidelamp.dock.RGB";
    private static final String LAMP_ACTION_STATUS = "com.local.bedsidelamp.dock.STATUS";
    private static final String LAMP_ACTION_STATE = "com.cyberos.dock.LAMP_STATE";

    private static class ThemeSpec {
        final String name, sub;
        final int bg, glowA, glowB, glowC, accent, accentSoft, cardRgb, borderRgb, textMain, textMuted;
        ThemeSpec(String name, String sub, int bg, int gA, int gB, int gC,
                  int accent, int accentSoft,
                  int cardRgb, int borderRgb, int textMain, int textMuted) {
            this.name = name; this.sub = sub; this.bg = bg;
            this.glowA = gA; this.glowB = gB; this.glowC = gC;
            this.accent = accent; this.accentSoft = accentSoft;
            this.cardRgb = cardRgb; this.borderRgb = borderRgb;
            this.textMain = textMain; this.textMuted = textMuted;
        }
    }

    private static final ThemeSpec[] THEMES = {
            new ThemeSpec("HEARTH JAZZ", "Warm brass & smoky obsidian",
                    0xFF0A0C10, 0x3CD9923B, 0x22206478, 0x244D2468,
                    0xFFE8AD57, 0xFF2B2214,
                    0x171A21, 0x2D3340, 0xFFF5F0E7, 0xFF939BA8),
            new ThemeSpec("MIDNIGHT BRASS", "Deep vinyl & burnished gold",
                    0xFF07080B, 0x3CC69C46, 0x1E3D3122, 0x1C1D2430,
                    0xFFD7AD5A, 0xFF272013,
                    0x14151A, 0x2C2A24, 0xFFF2ECE0, 0xFF8F8B82),
            new ThemeSpec("SMOKE & NEON", "OLED cyan & violet phase",
                    0xFF06090F, 0x3600D4E6, 0x242A4E7A, 0x2A542282,
                    0xFF33E6F5, 0xFF10252E,
                    0x111720, 0x23384B, 0xFFE8F6FF, 0xFF819AB0),
            new ThemeSpec("VELVET NOIR", "Jazz club rose & plum",
                    0xFF0B0810, 0x3CD96C8E, 0x285B2A7A, 0x24321C44,
                    0xFFF08CA8, 0xFF2E1B26,
                    0x18121E, 0x35283C, 0xFFF8ECF1, 0xFF9E8CA0)
    };

    private SharedPreferences prefs;
    private PackageManager pm;
    private AudioManager audioManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isVisible = false;
    private int currentScreen = SCR_HOME;
    private int wbTab = WB_LAYOUT;

    // Personalization state (defaults match user's Top Player JSON)
    private String userName = "Krish";
    private String focusNote = "Tonight: test new recipe & log DreamList expenses.";
    private int layoutPreset = PRESET_TOP_PLAYER;
    private int portPreset = PORT_THUMB_HERO;
    private int themeIdx = 3; // Velvet Noir
    private int fontMode = 0; // 0=Serif, 1=Sans, 2=Mono
    private int cardOpacity = 64;
    private int warmthPct = 18;
    private int glowPct = 45;
    private boolean dynamicSongBg = true;
    private int gridColsPref = 4;
    private int portColsPref = 3;
    private int iconSizeMode = 1; // 0=Compact, 1=Balanced, 2=Large
    private boolean showClockW = true;
    private boolean showTimerW = true;
    private boolean showPlayerW = true;
    private boolean showLabelsW = true;
    private boolean showGridW = true;
    private boolean showTileBg = true;
    private boolean showTileGlow = true;
    private boolean showNoteW = true;
    private boolean showStatusW = true;
    private boolean showLampW = true;
    private boolean lampIsOn = false;
    private int lampRgb = 0xFFB534;
    private float lampHue = 38f;
    private String lampStatusText = "OFF";
    private Set<String> pinnedPkgs = new LinkedHashSet<>();
    private List<String> dockPkgs = new ArrayList<>();

    private int timerPresetMin = 25;
    private long timerRemainingSec = 25 * 60;
    private boolean timerRunning = false;

    private String drawerCategory = "ALL";
    private String drawerQuery = "";
    private final List<AppEntry> allApps = new ArrayList<>();

    private FrameLayout root;
    private CyberJazzWidgets.AmbientBgView bgView;
    private FrameLayout screenHost;
    private View nightRedOverlay;
    private FrameLayout standbySettingsOverlay;
    private FileDropServer fileDropServer;

    // Standby Hub settings (persisted in SharedPreferences "cyberdock")
    private static final String PREFS_DOCK = "cyberdock";
    private static final String K_SB_NIGHT_RED = "sb_night_red";
    private static final String K_SB_CLOCK_FACE = "sb_clock_face";
    private static final String K_SB_DUO = "sb_duo";
    private static final String K_SB_PHOTO = "sb_photo";
    private static final String K_SB_PC = "sb_pc";
    private static final String K_SB_AUTO_CHARGE = "sb_auto_charge";
    private static final String K_SB_AUTO_LAND = "sb_auto_land";

    private boolean sbNightRed = false;
    private int sbClockFace = StandbyHub.FACE_EDITORIAL;
    private boolean sbDuo = true;
    private boolean sbPhoto = true;
    private boolean sbPc = true;
    private boolean sbAutoCharge = false;
    private boolean sbAutoLand = false;
    private boolean standbyDismissedSession = false;
    private boolean lastAutoChg = false;
    private boolean lastAutoLand = false;

    // Live references updated on tick
    private TextView topLeftTv, topStatusTv;
    private TextView greetingTv, subGreetingTv;
    private TextView headerClockTv, headerAmPmTv, classicDateTv, classicStatusMainTv, classicStatusSubTv;
    private TextView timerDisplayTv, timerToggleBtn;
    private View lampOrbView;
    private TextView lampStateBtn, lampSubTv;
    private SeekBar lampHueSeek;
    private CyberJazzWidgets.WaveformBadgeView playerWave, classicStatusWave;
    private CyberJazzWidgets.RotaryKnobView volKnob, ramKnob, batKnob;
    private TextView musicStateTv, musicTitleTv, musicSubTv, musicAlbumTv, lyricsLineTv;
    private boolean musicSyncPaused = false;
    private TextView syncToggleBtn;
    private TextView trackPosTv, trackDurTv;
    private SeekBar trackSeek, volSeek;
    private LinearLayout activeMusicCard;
    private float activeMusicRadiusDp = 22f;
    private String lastMusicCardKey = "";
    private android.graphics.Bitmap cachedFrostedCardBmp = null;
    private CyberJazzWidgets.CoverArtView coverView;
    private TextView npClockTv, npTimerTv, playPauseBtn;

    private LinearLayout drawerGridHost;
    private EditText drawerSearchEt;

    private long lastDurationMs = 0L;
    private boolean isScrubbing = false;
    private long lastSysPollMs = 0L;
    private String lastBgKey = "";
    private int cachedActiveAccent = 0;

    // Cached 30s system stats
    private int cBatPct = 0;
    private boolean cChg = false;
    private boolean cWifi = false;
    private float cRamUsed = 0.5f;

    private final SimpleDateFormat fmtHM = new SimpleDateFormat("h:mm a", Locale.US);
    private final SimpleDateFormat fmtHNum = new SimpleDateFormat("h:mm", Locale.US);
    private final SimpleDateFormat fmtAmPm = new SimpleDateFormat("a", Locale.US);
    private final SimpleDateFormat fmtFullDate = new SimpleDateFormat("EEEE, MMMM d", Locale.US);
    private final SimpleDateFormat fmtShortDate = new SimpleDateFormat("EEE, MMM d", Locale.US);

    private static class AppEntry {
        final String label, pkg;
        final ComponentName cn;
        final Drawable icon;
        final boolean isSystem;
        AppEntry(String l, String p, ComponentName c, Drawable i, boolean s) {
            label = l; pkg = p; cn = c; icon = i; isSystem = s;
        }
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!isVisible) return;
            if (timerRunning && timerRemainingSec > 0) {
                timerRemainingSec--;
                if (timerRemainingSec == 0) {
                    timerRunning = false;
                    Toast.makeText(MainActivity.this, "Timer complete!", Toast.LENGTH_LONG).show();
                }
            }
            updateTick(false);
            handler.postDelayed(this, 1000L);
        }
    };

    private final BroadcastReceiver pkgRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { loadApps(); renderScreen(currentScreen); }
    };

    private final BroadcastReceiver lampRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!LAMP_ACTION_STATE.equals(i.getAction())) return;
            boolean ok = i.getBooleanExtra("ok", false);
            lampIsOn = i.getBooleanExtra("is_on", lampIsOn);
            int rgb = i.getIntExtra("rgb", lampRgb) & 0xFFFFFF;
            lampRgb = rgb;
            float[] hsv = new float[3];
            Color.RGBToHSV((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, hsv);
            if (hsv[1] > 0.08f) lampHue = hsv[0];
            String st = i.getStringExtra("status");
            lampStatusText = ok ? (lampIsOn ? "ON" : "OFF") : (st != null ? st : "ERR");
            refreshLampUi();
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        pm = getPackageManager();
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        loadPrefs();
        WorkbenchFileDropHelper.clearOnColdBoot(this);
        fileDropServer = new FileDropServer(this, new FileDropServer.Callback() {
            @Override public void onPhotoSaved(final java.io.File file) {
                handler.post(() -> Toast.makeText(MainActivity.this,
                        "Photo saved to HearthFrame: " + file.getName(), Toast.LENGTH_SHORT).show());
            }

            @Override public void onFileSaved(final java.io.File file) {
                handler.post(() -> Toast.makeText(MainActivity.this,
                        "Saved to HearthDrop: " + file.getName(), Toast.LENGTH_SHORT).show());
            }
        });

        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(theme().bg);
        w.setNavigationBarColor(theme().bg);

        loadApps();
        ensureObsidianWallpaper();
        buildRoot();
        renderScreen(SCR_HOME);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(pkgRx, f);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (fileDropServer != null) fileDropServer.stop();
        try { unregisterReceiver(pkgRx); } catch (Exception ignored) {}
    }

    @Override protected void onResume() {
        super.onResume();
        isVisible = true;
        StandbyHub.setHostActive(true);
        if (Settings.canDrawOverlays(this)) {
            startService(new Intent(this, HomeDotService.class));
        }
        HomeDotService.setDockVisible(true);
        lastSysPollMs = 0L;
        try { registerReceiver(lampRx, new IntentFilter(LAMP_ACTION_STATE)); } catch (Exception ignored) {}
        requestLampStatus();
        updateTick(true);
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000L);
    }

    @Override protected void onPause() {
        super.onPause();
        isVisible = false;
        StandbyHub.setHostActive(false);
        HomeDotService.setDockVisible(false);
        try { unregisterReceiver(lampRx); } catch (Exception ignored) {}
        handler.removeCallbacks(ticker);
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean landNow = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (!landNow) {
            standbyDismissedSession = false;
        }
        lastAutoLand = landNow;
        buildRoot();
        if (sbAutoLand && landNow && !standbyDismissedSession && currentScreen == SCR_HOME) {
            renderScreen(SCR_STANDBY);
        } else {
            renderScreen(currentScreen);
        }
    }

    @Override public void onBackPressed() {
        if (standbySettingsOverlay != null) {
            dismissStandbySettingsOverlay();
        } else if (currentScreen == SCR_STANDBY) {
            standbyDismissedSession = true;
            renderScreen(SCR_HOME);
        } else if (currentScreen != SCR_HOME) {
            renderScreen(SCR_HOME);
        }
    }

    private ThemeSpec theme() { return THEMES[Math.max(0, Math.min(THEMES.length - 1, themeIdx))]; }
    private boolean isLand() { return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE; }

    private boolean isPhone() { return getResources().getConfiguration().smallestScreenWidthDp < 500; }
    private int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }

    private Typeface headingType(boolean bold) {
        if (fontMode == 0) return Typeface.create(Typeface.SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
        if (fontMode == 2) return Typeface.create(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return Typeface.create(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    private Typeface bodyType(boolean bold) {
        if (fontMode == 2) return Typeface.create(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return Typeface.create(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    private int cardBgColor() { return (Math.round(cardOpacity * 2.55f) << 24) | theme().cardRgb; }
    private int borderColor() {
        int alpha = Math.round(92 + (glowPct * 0.65f));
        return (Math.min(200, alpha) << 24) | theme().borderRgb;
    }
    private int accentBorderColor() {
        int alpha = Math.round(48 + glowPct * 1.4f);
        return (Math.min(230, alpha) << 24) | (theme().accent & 0x00FFFFFF);
    }
    private int uiAccent() { return (dynamicSongBg && cachedActiveAccent != 0 && currentScreen == SCR_NOW_PLAYING) ? cachedActiveAccent : theme().accent; }

    private GradientDrawable roundCard(float rDp, int bg, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(rDp));
        g.setColor(bg);
        g.setStroke(dp(1), stroke);
        return g;
    }

    private GradientDrawable heroCardBg(float rDp) {
        ThemeSpec th = theme();
        int cStart = (Math.round(Math.min(92, cardOpacity + 8) * 2.55f) << 24) | (th.accentSoft & 0x00FFFFFF);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{cStart, cardBgColor()});
        g.setCornerRadius(dp(rDp));
        g.setStroke(dp(1), accentBorderColor());
        return g;
    }

    private StateListDrawable appHeroTileBg(float rDp, boolean dashedStyle) {
        ThemeSpec th = theme();
        if (!showTileBg) {
            StateListDrawable s = new StateListDrawable();
            s.addState(new int[]{android.R.attr.state_pressed}, roundCard(rDp, 0x33FFFFFF, th.accent));
            s.addState(new int[]{}, new GradientDrawable());
            return s;
        }
        int topRgb = blend(th.cardRgb, 0xFFFFFF, 0.06f) & 0x00FFFFFF;
        int alpha = Math.round(Math.min(94, cardOpacity + 6) * 2.55f);
        int cTop = (alpha << 24) | topRgb;
        int cBot = (Math.round(cardOpacity * 2.55f) << 24) | th.cardRgb;
        GradientDrawable idle = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{cTop, cBot});
        idle.setCornerRadius(dp(rDp));
        if (dashedStyle) {
            idle.setStroke(dp(1), (th.accent & 0x00FFFFFF) | 0x66000000, dp(5), dp(4));
        } else {
            idle.setStroke(dp(1), showTileGlow ? accentBorderColor() : borderColor());
        }

        GradientDrawable pressed = new GradientDrawable();
        pressed.setShape(GradientDrawable.RECTANGLE);
        pressed.setCornerRadius(dp(rDp));
        pressed.setColor(0xDD24303F);
        pressed.setStroke(dp(2), th.accent);

        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, pressed);
        s.addState(new int[]{}, idle);
        return s;
    }

    private StateListDrawable roundTileBg(float rDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, roundCard(rDp, 0xCC24303F, theme().accent));
        s.addState(new int[]{}, roundCard(rDp, cardBgColor(), borderColor()));
        return s;
    }

    private StateListDrawable pillBtnBg(int bg, int stroke) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, roundCard(999, theme().accent, theme().accent));
        s.addState(new int[]{}, roundCard(999, bg, stroke));
        return s;
    }

    private void loadPrefs() {
        userName = prefs.getString(K_NAME, "Krish");
        focusNote = prefs.getString(K_NOTE, "Tonight: test new recipe & log DreamList expenses.");

        // Apply the user's exact Top Player JSON defaults once on first v10 launch
        if (!prefs.getBoolean("v10_defaults", false)) {
            layoutPreset = PRESET_TOP_PLAYER;
            themeIdx = 3; // Velvet Noir
            cardOpacity = 64;
            gridColsPref = 4;
            showLabelsW = true;
            showTileBg = true;
            showClockW = true;
            showPlayerW = true;
            showTimerW = true;
            showStatusW = true;
            showNoteW = true;
            showGridW = true;
            showTileGlow = true;
            prefs.edit()
                    .putBoolean("v10_defaults", true)
                    .putInt(K_PRESET, layoutPreset)
                    .putInt(K_THEME, themeIdx)
                    .putInt(K_OPACITY, cardOpacity)
                    .putInt(K_GRID_COLS, gridColsPref)
                    .putBoolean(K_W_LABELS, showLabelsW)
                    .putBoolean(K_W_TILE_BG, showTileBg)
                    .putBoolean(K_W_CLOCK, showClockW)
                    .putBoolean(K_W_PLAYER, showPlayerW)
                    .putBoolean(K_W_TIMER, showTimerW)
                    .putBoolean(K_W_STATUS, showStatusW)
                    .putBoolean(K_W_NOTE, showNoteW)
                    .putBoolean(K_W_GRID, showGridW)
                    .putBoolean(K_W_TILE_GLOW, showTileGlow)
                    .apply();
        } else {
            layoutPreset = Math.max(0, Math.min(4, prefs.getInt(K_PRESET, PRESET_TOP_PLAYER)));
            portPreset = Math.max(0, Math.min(2, prefs.getInt(K_PORT_PRESET, PORT_THUMB_HERO)));
            themeIdx = prefs.getInt(K_THEME, 3);
            cardOpacity = prefs.getInt(K_OPACITY, 64);
            gridColsPref = Math.max(2, Math.min(5, prefs.getInt(K_GRID_COLS, 4)));
            portColsPref = Math.max(2, Math.min(4, prefs.getInt(K_PORT_COLS, 3)));
            showLabelsW = prefs.getBoolean(K_W_LABELS, true);
            showTileBg = prefs.getBoolean(K_W_TILE_BG, true);
            showClockW = prefs.getBoolean(K_W_CLOCK, true);
            showPlayerW = prefs.getBoolean(K_W_PLAYER, true);
            showTimerW = prefs.getBoolean(K_W_TIMER, true);
            showStatusW = prefs.getBoolean(K_W_STATUS, true);
            showNoteW = prefs.getBoolean(K_W_NOTE, true);
            showGridW = prefs.getBoolean(K_W_GRID, true);
            showTileGlow = prefs.getBoolean(K_W_TILE_GLOW, true);
            showLampW = prefs.getBoolean(K_W_LAMP, true);
        }

        fontMode = prefs.getInt(K_FONT, 0);
        warmthPct = prefs.getInt(K_WARMTH, 18);
        glowPct = prefs.getInt(K_GLOW, 45);
        dynamicSongBg = prefs.getBoolean(K_DYNAMIC_BG, true);
        iconSizeMode = Math.max(0, Math.min(2, prefs.getInt(K_ICON_SIZE, 1)));
        timerPresetMin = prefs.getInt(K_TIMER_MIN, 25);
        timerRemainingSec = timerPresetMin * 60L;

        if (prefs.contains(K_PINNED)) {
            Set<String> sp = prefs.getStringSet(K_PINNED, new HashSet<>());
            pinnedPkgs = new LinkedHashSet<>(sp != null ? sp : new HashSet<>());
        } else {
            pinnedPkgs = defaultPinned();
        }

        dockPkgs = new ArrayList<>();
        if (prefs.contains(K_DOCK_PKGS)) {
            String sd = prefs.getString(K_DOCK_PKGS, "");
            if (sd != null && !sd.isEmpty()) {
                for (String s : sd.split(",")) if (!s.trim().isEmpty()) dockPkgs.add(s.trim());
            }
        } else {
            dockPkgs = defaultDock();
        }
        loadStandbyPrefs();
    }

    private void loadStandbyPrefs() {
        SharedPreferences dp = getSharedPreferences(PREFS_DOCK, MODE_PRIVATE);
        sbNightRed = dp.getBoolean(K_SB_NIGHT_RED, false);
        sbClockFace = Math.max(0, Math.min(4, dp.getInt(K_SB_CLOCK_FACE, StandbyHub.FACE_EDITORIAL)));
        sbDuo = dp.getBoolean(K_SB_DUO, true);
        sbPhoto = dp.getBoolean(K_SB_PHOTO, true);
        sbPc = dp.getBoolean(K_SB_PC, true);
        sbAutoCharge = dp.getBoolean(K_SB_AUTO_CHARGE, false);
        sbAutoLand = dp.getBoolean(K_SB_AUTO_LAND, false);
    }

    private void saveStandbyPrefs() {
        getSharedPreferences(PREFS_DOCK, MODE_PRIVATE).edit()
                .putBoolean(K_SB_NIGHT_RED, sbNightRed)
                .putInt(K_SB_CLOCK_FACE, sbClockFace)
                .putBoolean(K_SB_DUO, sbDuo)
                .putBoolean(K_SB_PHOTO, sbPhoto)
                .putBoolean(K_SB_PC, sbPc)
                .putBoolean(K_SB_AUTO_CHARGE, sbAutoCharge)
                .putBoolean(K_SB_AUTO_LAND, sbAutoLand)
                .apply();
    }

    private void savePrefs() {
        prefs.edit()
                .putString(K_NAME, userName)
                .putString(K_NOTE, focusNote)
                .putInt(K_PRESET, layoutPreset)
                .putInt(K_PORT_PRESET, portPreset)
                .putInt(K_THEME, themeIdx)
                .putInt(K_FONT, fontMode)
                .putInt(K_OPACITY, cardOpacity)
                .putInt(K_WARMTH, warmthPct)
                .putInt(K_GLOW, glowPct)
                .putBoolean(K_DYNAMIC_BG, dynamicSongBg)
                .putInt(K_GRID_COLS, gridColsPref)
                .putInt(K_PORT_COLS, portColsPref)
                .putInt(K_ICON_SIZE, iconSizeMode)
                .putBoolean(K_W_CLOCK, showClockW)
                .putBoolean(K_W_TIMER, showTimerW)
                .putBoolean(K_W_PLAYER, showPlayerW)
                .putBoolean(K_W_LABELS, showLabelsW)
                .putBoolean(K_W_GRID, showGridW)
                .putBoolean(K_W_TILE_BG, showTileBg)
                .putBoolean(K_W_TILE_GLOW, showTileGlow)
                .putBoolean(K_W_NOTE, showNoteW)
                .putBoolean(K_W_STATUS, showStatusW)
                .putBoolean(K_W_LAMP, showLampW)
                .putInt(K_TIMER_MIN, timerPresetMin)
                .putBoolean("pins_v6_init", true)
                .putBoolean("v10_defaults", true)
                .putStringSet(K_PINNED, new HashSet<>(pinnedPkgs))
                .putString(K_DOCK_PKGS, TextUtils.join(",", dockPkgs))
                .apply();
    }

    private void applyPresetDefaults(int p) {
        layoutPreset = p;
        if (p == PRESET_APPS_FIRST) {
            gridColsPref = 4;
            showClockW = true; showStatusW = true; showGridW = true; showPlayerW = true;
            showTimerW = false; showNoteW = false;
        } else if (p == PRESET_SPLIT_STUDIO) {
            gridColsPref = 3;
            showClockW = true; showStatusW = true; showGridW = true; showPlayerW = true;
            showTimerW = true; showNoteW = false;
        } else if (p == PRESET_TOP_PLAYER) {
            gridColsPref = 4;
            showClockW = true; showStatusW = true; showGridW = true; showPlayerW = true;
            showTimerW = true; showNoteW = true;
        } else if (p == PRESET_CLASSIC_V7) {
            gridColsPref = 4;
            showClockW = true; showStatusW = true; showGridW = true; showPlayerW = true;
            showTimerW = true; showNoteW = true;
        } else {
            gridColsPref = 4;
            showClockW = true; showStatusW = true; showGridW = true; showPlayerW = true;
            showTimerW = true; showNoteW = false;
        }
        savePrefs();
    }

    private Set<String> defaultPinned() {
        return new LinkedHashSet<>(Arrays.asList(
                "com.spotify.music", "com.krish.cook_tonight", "com.krishmehta21.dreamlist",
                "com.example.habit_aod", "com.moodrings.app", "com.android.settings"
        ));
    }

    private List<String> defaultDock() {
        return new ArrayList<>(Arrays.asList(
                "com.spotify.music", "com.krish.cook_tonight", "com.krishmehta21.dreamlist",
                "com.android.documentsui", "com.android.settings"
        ));
    }

    private void loadApps() {
        allApps.clear();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
        String self = getPackageName();
        for (ResolveInfo ri : ris) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (self.equals(pkg)) continue;
            String label = ri.loadLabel(pm) != null ? ri.loadLabel(pm).toString() : pkg;
            Drawable icon = null;
            try { icon = ri.loadIcon(pm); } catch (Exception ignored) {}
            boolean sys = (ri.activityInfo.applicationInfo.flags & 1) != 0;
            allApps.add(new AppEntry(label, pkg, new ComponentName(pkg, ri.activityInfo.name), icon, sys));
        }
        Collections.sort(allApps, (a, b) -> a.label.compareToIgnoreCase(b.label));

        // Only auto-pin once on first setup — never undo user unpins!
        if (!prefs.getBoolean("pins_v6_init", false)) {
            LinkedHashSet<String> front = new LinkedHashSet<>();
            for (String key : new String[]{"com.spotify.music", "com.krish.cook_tonight"}) {
                if (findApp(key) != null) {
                    front.add(key);
                    dockPkgs.remove(key);
                    dockPkgs.add(0, key);
                }
            }
            if (!front.isEmpty()) {
                LinkedHashSet<String> merged = new LinkedHashSet<>(front);
                merged.addAll(pinnedPkgs);
                pinnedPkgs = merged;
            }
            while (dockPkgs.size() > 6) dockPkgs.remove(dockPkgs.size() - 1);
            savePrefs();
        }
    }

    private AppEntry findApp(String pkg) {
        for (AppEntry a : allApps) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    private void ensureObsidianWallpaper() {
        if (prefs.getBoolean("obsidian_wall_v1", false)) return;
        new Thread(() -> {
            try {
                android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888);
                bmp.eraseColor(0xFF07080C);
                android.app.WallpaperManager.getInstance(getApplicationContext()).setBitmap(bmp);
                bmp.recycle();
                prefs.edit().putBoolean("obsidian_wall_v1", true).apply();
            } catch (Exception ignored) {}
        }).start();
    }

    private void buildRoot() {
        ThemeSpec th = theme();
        Window w = getWindow();
        w.setStatusBarColor(th.bg);
        w.setNavigationBarColor(th.bg);

        root = new FrameLayout(this);
        bgView = new CyberJazzWidgets.AmbientBgView(this);
        bgView.setTuning(warmthPct, glowPct);
        bgView.setPalette(th.bg, th.glowA, th.glowB, th.glowC);
        lastBgKey = "";
        root.addView(bgView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        screenHost = new FrameLayout(this);
        screenHost.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bot = insets.getSystemWindowInsetBottom();
            int left = insets.getSystemWindowInsetLeft();
            int right = insets.getSystemWindowInsetRight();
            if (Build.VERSION.SDK_INT >= 28) {
                android.view.DisplayCutout dc = insets.getDisplayCutout();
                if (dc != null) {
                    top = Math.max(top, dc.getSafeInsetTop());
                    bot = Math.max(bot, dc.getSafeInsetBottom());
                    left = Math.max(left, dc.getSafeInsetLeft());
                    right = Math.max(right, dc.getSafeInsetRight());
                }
            }
            v.setPadding(left, top, right, bot);
            return insets;
        });
        root.addView(screenHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        nightRedOverlay = new View(this);
        nightRedOverlay.setBackgroundColor(0x2E260000);
        nightRedOverlay.setClickable(false);
        nightRedOverlay.setFocusable(false);
        nightRedOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        nightRedOverlay.setVisibility(View.GONE);
        root.addView(nightRedOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        updateNightRedOverlay();
        setContentView(root);
    }

    private void updateNightRedOverlay() {
        if (nightRedOverlay != null) {
            nightRedOverlay.setVisibility((sbNightRed && currentScreen == SCR_HOME) ? View.VISIBLE : View.GONE);
        }
    }

    private void applyBackdropForTrack(MediaBridgeService.TrackInfo tr) {
        ThemeSpec th = theme();
        bgView.setTuning(warmthPct, glowPct);
        if (dynamicSongBg && currentScreen == SCR_NOW_PLAYING && tr.art != null) {
            String key = "artbg|" + tr.trackKey + "|" + warmthPct + "|" + glowPct;
            if (!key.equals(lastBgKey)) {
                lastBgKey = key;
                bgView.setAlbumBackdrop(tr.trackKey, tr.art, tr.domColor, tr.domAccent);
                int statusBase = blend(0xFF06080C, tr.domColor != 0 ? tr.domColor : th.bg, 0.35f);
                getWindow().setStatusBarColor(statusBase);
                getWindow().setNavigationBarColor(0xFF04060A);
            }
            cachedActiveAccent = tr.domAccent;
        } else if (dynamicSongBg && tr.domColor != 0 && (currentScreen == SCR_NOW_PLAYING || tr.isPlaying)) {
            String key = "song|" + tr.domColor + "|" + tr.domAccent + "|" + currentScreen + "|" + warmthPct + "|" + glowPct;
            if (!key.equals(lastBgKey)) {
                lastBgKey = key;
                int base = currentScreen == SCR_NOW_PLAYING ? blend(0xFF05070B, tr.domColor, 0.42f) : th.bg;
                int gA = (tr.domAccent & 0x00FFFFFF) | (currentScreen == SCR_NOW_PLAYING ? 0x66000000 : 0x38000000);
                int gB = (tr.domColor & 0x00FFFFFF) | (currentScreen == SCR_NOW_PLAYING ? 0x55000000 : 0x26000000);
                int gC = (th.glowC & 0x00FFFFFF) | 0x24000000;
                bgView.setPalette(base, gA, gB, gC);
                getWindow().setStatusBarColor(base);
                getWindow().setNavigationBarColor(base);
            }
            cachedActiveAccent = tr.domAccent;
        } else {
            String key = "theme|" + themeIdx + "|" + warmthPct + "|" + glowPct;
            if (!key.equals(lastBgKey)) {
                lastBgKey = key;
                bgView.setPalette(th.bg, th.glowA, th.glowB, th.glowC);
                getWindow().setStatusBarColor(th.bg);
                getWindow().setNavigationBarColor(th.bg);
            }
            cachedActiveAccent = 0;
        }
    }

    private static int blend(int c1, int c2, float ratio) {
        float ir = 1f - ratio;
        return Color.rgb(
                Math.round(Color.red(c1) * ir + Color.red(c2) * ratio),
                Math.round(Color.green(c1) * ir + Color.green(c2) * ratio),
                Math.round(Color.blue(c1) * ir + Color.blue(c2) * ratio));
    }

    private void renderScreen(int scr) {
        currentScreen = scr;
        coverView = null;
        headerClockTv = null; headerAmPmTv = null; classicDateTv = null;
        classicStatusMainTv = null; classicStatusSubTv = null;
        timerDisplayTv = null; timerToggleBtn = null;
        lampOrbView = null; lampStateBtn = null; lampSubTv = null; lampHueSeek = null;
        playerWave = null; classicStatusWave = null;
        volKnob = null; ramKnob = null; batKnob = null;
        trackSeek = null; volSeek = null; trackPosTv = null; trackDurTv = null;
        activeMusicCard = null; lastMusicCardKey = "";
        npClockTv = null; npTimerTv = null; playPauseBtn = null; musicAlbumTv = null; lyricsLineTv = null;
        topLeftTv = null; topStatusTv = null;
        greetingTv = null; subGreetingTv = null;
        lastBgKey = "";

        if (scr != SCR_STANDBY && standbySettingsOverlay != null) {
            dismissStandbySettingsOverlay();
        }
        screenHost.removeAllViews();
        if (scr == SCR_HOME) screenHost.addView(buildHomeScreen());
        else if (scr == SCR_NOW_PLAYING) screenHost.addView(buildNowPlayingScreen());
        else if (scr == SCR_DRAWER) screenHost.addView(buildDrawerScreen());
        else if (scr == SCR_STANDBY) screenHost.addView(StandbyHub.buildStandbyView(
                this, sbClockFace, sbDuo, sbPhoto, sbPc, sbNightRed, () -> {
                    standbyDismissedSession = true;
                    renderScreen(SCR_HOME);
                }, this::showStandbySettingsOverlay));
        else screenHost.addView(buildWorkbenchScreen());
        updateNightRedOverlay();
        updateTick(true);
    }

    // -------------------------------------------------------------
    // SHARED: Sub-screen Top Bar & Centered Floating Glass Dock
    // -------------------------------------------------------------
    private LinearLayout makeTopBar(String rightTag, View.OnClickListener rightClick) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), 0, dp(4), dp(8));

        topLeftTv = tv(theme().name + "  ·  " + (isLand() ? LAND_PRESET_NAMES[layoutPreset] : PORT_PRESET_NAMES[portPreset]).toUpperCase(Locale.US), 10, theme().textMuted, true, false);
        topLeftTv.setLetterSpacing(0.12f);
        bar.addView(topLeftTv);
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        if (rightTag != null) {
            TextView pill = tv(rightTag, 10, theme().accent, true, false);
            pill.setPadding(dp(12), dp(5), dp(12), dp(5));
            pill.setLetterSpacing(0.08f);
            pill.setBackground(pillBtnBg(cardBgColor(), borderColor()));
            pill.setOnClickListener(rightClick);
            bar.addView(pill);
            bar.addView(gapW(10));
        }

        topStatusTv = tv("WIFI · --%", 11, theme().textMuted, true, false);
        bar.addView(topStatusTv);
        return bar;
    }

    private FrameLayout makeFloatingDock() {
        boolean phone = isPhone();
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(0, dp(phone ? 6 : 8), 0, dp(2));

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(phone ? 8 : 12), dp(phone ? 5 : 6), dp(phone ? 8 : 12), dp(phone ? 5 : 6));
        pill.setBackground(roundCard(28, 0xCC11151D, borderColor()));

        if (currentScreen != SCR_HOME) {
            pill.addView(makeDockBtn("HOME", false, false, v -> renderScreen(SCR_HOME)));
            pill.addView(gapW(phone ? 2 : 4));
        }

        int iconDp = phone ? 36 : (isLand() ? 40 : 44);
        int shown = 0;
        for (String pkg : dockPkgs) {
            if (shown >= (phone ? 3 : (isLand() ? 5 : 4))) break;
            AppEntry app = findApp(pkg);
            if (app == null) continue;
            ImageView iv = new ImageView(this);
            if (app.icon != null) iv.setImageDrawable(app.icon);
            iv.setPadding(dp(phone ? 4 : 6), dp(phone ? 4 : 6), dp(phone ? 4 : 6), dp(phone ? 4 : 6));
            iv.setBackground(pillBtnBg(0x00000000, 0x00000000));
            iv.setOnClickListener(v -> launchApp(app));
            iv.setOnLongClickListener(v -> { showAppMenu(app); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp));
            lp.leftMargin = dp(2); lp.rightMargin = dp(2);
            pill.addView(iv, lp);
            shown++;
        }

        View div = new View(this);
        div.setBackgroundColor(borderColor());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(1), dp(phone ? 20 : 24));
        dlp.leftMargin = dp(phone ? 4 : 6); dlp.rightMargin = dp(phone ? 4 : 6);
        pill.addView(div, dlp);

        pill.addView(makeDockBtn("⊞", currentScreen == SCR_DRAWER, currentScreen == SCR_HOME,
                v -> renderScreen(currentScreen == SCR_DRAWER ? SCR_HOME : SCR_DRAWER)));
        pill.addView(gapW(phone ? 2 : 3));
        pill.addView(makeDockBtn("♫", currentScreen == SCR_NOW_PLAYING, false,
                v -> renderScreen(currentScreen == SCR_NOW_PLAYING ? SCR_HOME : SCR_NOW_PLAYING)));
        pill.addView(gapW(phone ? 2 : 3));
        pill.addView(makeDockBtn("◐", currentScreen == SCR_STANDBY, false,
                v -> {
                    if (currentScreen == SCR_STANDBY) {
                        standbyDismissedSession = true;
                        renderScreen(SCR_HOME);
                    } else {
                        standbyDismissedSession = false;
                        renderScreen(SCR_STANDBY);
                    }
                }));
        pill.addView(gapW(phone ? 2 : 3));
        pill.addView(makeDockBtn("⚙", currentScreen == SCR_WORKBENCH, false,
                v -> renderScreen(currentScreen == SCR_WORKBENCH ? SCR_HOME : SCR_WORKBENCH)));

        if (phone) {
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            hsv.addView(pill, new HorizontalScrollView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            wrap.addView(hsv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        } else {
            wrap.addView(pill, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }
        return wrap;
    }

    private View makeDockBtn(String sym, boolean active, boolean showDot, View.OnClickListener click) {
        FrameLayout box = new FrameLayout(this);
        int w = sym.length() > 1 ? dp(54) : dp(40);
        box.setBackground(roundCard(14, active ? theme().accentSoft : 0x1EFFFFFF, active ? uiAccent() : 0x00000000));
        TextView b = tv(sym, sym.length() > 1 ? 10 : 18, active ? uiAccent() : theme().textMain, true, false);
        b.setGravity(Gravity.CENTER);
        box.addView(b, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (showDot) {
            View dot = new View(this);
            dot.setBackground(roundCard(99, theme().accent, 0x00000000));
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(5), dp(5), Gravity.TOP | Gravity.END);
            dlp.topMargin = dp(6); dlp.rightMargin = dp(6);
            box.addView(dot, dlp);
        }
        box.setOnClickListener(click);
        box.setLayoutParams(new LinearLayout.LayoutParams(w, dp(40)));
        return box;
    }

    // -------------------------------------------------------------
    // SCREEN 01: MULTI-PRESET HOME LAUNCHER
    // -------------------------------------------------------------
    private View buildHomeScreen() {
        boolean land = isLand();
        boolean phone = isPhone();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        int hPad = dp(phone ? 12 : (land ? 22 : 18));
        int vPad = dp(phone ? 8 : (land ? 12 : 16));
        outer.setPadding(hPad, vPad, hPad, dp(phone ? 6 : 10));

        if (!land) {
            if (phone) {
                ScrollView psv = new ScrollView(this);
                psv.setVerticalScrollBarEnabled(false);
                psv.setFillViewport(true);
                LinearLayout portBody = new LinearLayout(this);
                portBody.setOrientation(LinearLayout.VERTICAL);
                buildPortraitHome(portBody);
                psv.addView(portBody);
                outer.addView(psv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            } else {
                buildPortraitHome(outer);
            }
        } else if (layoutPreset == PRESET_TOP_PLAYER) {
            buildTopPlayerHome(outer);
        } else if (layoutPreset == PRESET_SPLIT_STUDIO) {
            buildSplitStudioHome(outer);
        } else if (layoutPreset == PRESET_BENTO) {
            buildBentoHome(outer);
        } else if (layoutPreset == PRESET_CLASSIC_V7) {
            buildClassicV7Home(outer);
        } else {
            buildAppsFirstHome(outer);
        }

        outer.addView(makeFloatingDock());
        return outer;
    }

    /** PRESET 2 (DEFAULT): Header(5)+Spotify(7) top, Rail(Timer/Status/Note)+Proportional Apps(10) middle. */
    private void buildTopPlayerHome(LinearLayout outer) {
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        int topH = dp(112);
        if (showClockW && showPlayerW) {
            topRow.addView(buildHeaderCard(false), new LinearLayout.LayoutParams(0, topH, 5f));
            topRow.addView(gapW(12));
            topRow.addView(buildWideSpotifyCard(true), new LinearLayout.LayoutParams(0, topH, 7f));
        } else if (showPlayerW) {
            topRow.addView(buildWideSpotifyCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, topH));
        } else if (showClockW) {
            topRow.addView(buildHeaderCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(88)));
        }
        outer.addView(topRow);
        outer.addView(gapH(12));

        LinearLayout midRow = new LinearLayout(this);
        midRow.setOrientation(LinearLayout.HORIZONTAL);
        boolean hasRail = showTimerW || showStatusW || showNoteW;
        if (hasRail) {
            LinearLayout rail = new LinearLayout(this);
            rail.setOrientation(LinearLayout.VERTICAL);
            if (showTimerW) {
                rail.addView(buildTimerCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 2.1f));
                if (showStatusW || showNoteW) rail.addView(gapH(10));
            }
            if (showStatusW) {
                rail.addView(buildStatusPillCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
                if (showNoteW) rail.addView(gapH(10));
            }
            if (showNoteW && !showLampW) {
                rail.addView(buildNoteCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.9f));
            } else if (showLampW) {
                rail.addView(buildLampCard(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.95f));
            }
            midRow.addView(rail, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, showGridW ? 2.45f : 1f));
            if (showGridW) midRow.addView(gapW(14));
        }
        if (showGridW) {
            midRow.addView(buildHeroAppsGrid(true, 136, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 9.55f));
        }
        outer.addView(midRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    /** PRESET 0: Slim header+status top, full-height proportional apps middle, wide Spotify bottom. */
    private void buildAppsFirstHome(LinearLayout outer) {
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        if (showClockW) topRow.addView(buildHeaderCard(true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 9f));
        if (showStatusW) {
            topRow.addView(gapW(10));
            topRow.addView(buildStatusPillCard(), new LinearLayout.LayoutParams(0, dp(46), 3f));
        }
        outer.addView(topRow);
        outer.addView(gapH(10));

        if (showGridW) {
            outer.addView(buildHeroAppsGrid(true, 132, true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            outer.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        }

        if (showPlayerW && showLampW) {
            outer.addView(gapH(12));
            LinearLayout botRow = new LinearLayout(this);
            botRow.setOrientation(LinearLayout.HORIZONTAL);
            botRow.addView(buildWideSpotifyCard(true), new LinearLayout.LayoutParams(0, dp(104), 0.72f));
            botRow.addView(gapW(12));
            botRow.addView(buildLampCard(false), new LinearLayout.LayoutParams(0, dp(104), 0.28f));
            outer.addView(botRow);
        } else if (showPlayerW) {
            outer.addView(gapH(12));
            outer.addView(buildWideSpotifyCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)));
        } else if (showLampW) {
            outer.addView(gapH(12));
            outer.addView(buildLampCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(74)));
        }
    }

    /** PRESET 1: Header+status top, proportional apps left (8/12), tall Spotify + timer right (4/12). */
    private void buildSplitStudioHome(LinearLayout outer) {
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        if (showClockW) topRow.addView(buildHeaderCard(true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 8.8f));
        if (showStatusW) {
            topRow.addView(gapW(10));
            topRow.addView(buildStatusPillCard(), new LinearLayout.LayoutParams(0, dp(46), 3.2f));
        }
        outer.addView(topRow);
        outer.addView(gapH(12));

        LinearLayout midRow = new LinearLayout(this);
        midRow.setOrientation(LinearLayout.HORIZONTAL);
        if (showGridW) {
            midRow.addView(buildHeroAppsGrid(true, 128, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 8f));
            midRow.addView(gapW(14));
        }
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        if (showPlayerW) {
            right.addView(buildTallSpotifyCard(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 4f));
            if (showTimerW) right.addView(gapH(12));
        }
        if (showTimerW) {
            right.addView(buildTimerCard(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.8f));
            if (showLampW) right.addView(gapH(10));
        }
        if (showLampW) {
            right.addView(buildLampCard(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.8f));
        }
        midRow.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 4f));
        outer.addView(midRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    /** PRESET 3: Clock+Timer+Status left (4/12), proportional apps right (8/12), wide Spotify bottom (12/12). */
    private void buildBentoHome(LinearLayout outer) {
        LinearLayout topArea = new LinearLayout(this);
        topArea.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        if (showClockW) {
            left.addView(buildHeaderCard(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 2f));
            left.addView(gapH(10));
        }
        if (showTimerW) {
            left.addView(buildTimerCard(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.9f));
            left.addView(gapH(10));
        }
        if (showLampW) {
            left.addView(buildLampCard(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.7f));
            left.addView(gapH(10));
        }
        if (showStatusW) {
            left.addView(buildStatusPillCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        }
        topArea.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 4f));

        if (showGridW) {
            topArea.addView(gapW(14));
            topArea.addView(buildHeroAppsGrid(true, 124, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 8f));
        }
        outer.addView(topArea, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (showPlayerW && showLampW) {
            outer.addView(gapH(12));
            LinearLayout botRow = new LinearLayout(this);
            botRow.setOrientation(LinearLayout.HORIZONTAL);
            botRow.addView(buildWideSpotifyCard(true), new LinearLayout.LayoutParams(0, dp(104), 0.72f));
            botRow.addView(gapW(12));
            botRow.addView(buildLampCard(false), new LinearLayout.LayoutParams(0, dp(104), 0.28f));
            outer.addView(botRow);
        } else if (showPlayerW) {
            outer.addView(gapH(12));
            outer.addView(buildWideSpotifyCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)));
        } else if (showLampW) {
            outer.addView(gapH(12));
            outer.addView(buildLampCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(74)));
        }
    }

    /** PRESET 4: Original Classic (v7) — Clock+Wave / Focus+Dials / Spotify left, App Grid right. */
    private void buildClassicV7Home(LinearLayout outer) {
        ThemeSpec th = theme();
        outer.addView(makeTopBar("WORKBENCH", v -> renderScreen(SCR_WORKBENCH)));

        LinearLayout greetRow = new LinearLayout(this);
        greetRow.setOrientation(LinearLayout.VERTICAL);
        greetRow.setPadding(dp(4), dp(2), dp(4), dp(12));
        greetingTv = tv(greetingText(), 26, th.accent, true, true);
        greetingTv.setOnLongClickListener(v -> { renderScreen(SCR_WORKBENCH); return true; });
        subGreetingTv = tv(sessionSubtitle(), 11, th.textMuted, false, false);
        subGreetingTv.setPadding(0, dp(2), 0, 0);
        greetRow.addView(greetingTv);
        greetRow.addView(subGreetingTv);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(greetRow);

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);

        // Row 1: Clock + Status Wave
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        if (showClockW) {
            LinearLayout cCard = new LinearLayout(this);
            cCard.setOrientation(LinearLayout.VERTICAL);
            cCard.setGravity(Gravity.CENTER_VERTICAL);
            cCard.setPadding(dp(16), dp(12), dp(14), dp(12));
            cCard.setBackground(roundTileBg(20));
            cCard.setOnClickListener(v -> renderScreen(SCR_NOW_PLAYING));
            LinearLayout tr = new LinearLayout(this);
            tr.setOrientation(LinearLayout.HORIZONTAL);
            tr.setGravity(Gravity.BOTTOM);
            headerClockTv = tv(fmtHNum.format(new Date()), 38, th.textMain, true, true);
            headerClockTv.setIncludeFontPadding(false);
            headerAmPmTv = tv(fmtAmPm.format(new Date()), 11, th.accent, true, false);
            headerAmPmTv.setPadding(dp(6), 0, 0, dp(6));
            tr.addView(headerClockTv);
            tr.addView(headerAmPmTv);
            cCard.addView(tr);
            classicDateTv = tv(fmtFullDate.format(new Date()).toUpperCase(Locale.US), 9.5f, th.textMuted, true, false);
            classicDateTv.setLetterSpacing(0.08f);
            classicDateTv.setSingleLine(true);
            classicDateTv.setPadding(0, dp(4), 0, 0);
            cCard.addView(classicDateTv);
            row1.addView(cCard, new LinearLayout.LayoutParams(0, dp(112), 1f));
            if (showStatusW) row1.addView(gapW(10));
        }
        if (showStatusW) {
            LinearLayout sCard = new LinearLayout(this);
            sCard.setOrientation(LinearLayout.HORIZONTAL);
            sCard.setGravity(Gravity.CENTER_VERTICAL);
            sCard.setPadding(dp(14), dp(12), dp(10), dp(12));
            sCard.setBackground(roundTileBg(20));
            sCard.setOnClickListener(v -> openIntent(new Intent(Settings.ACTION_WIFI_SETTINGS)));
            LinearLayout sl = new LinearLayout(this);
            sl.setOrientation(LinearLayout.VERTICAL);
            classicStatusMainTv = tv(cBatPct + "%", 22, th.textMain, true, true);
            classicStatusSubTv = tv((cWifi ? "Wi-Fi Ready" : "Offline") + "\n" + (cChg ? "Charging" : "Battery"), 9.5f, th.textMuted, false, false);
            classicStatusSubTv.setLineSpacing(dp(2), 1f);
            sl.addView(classicStatusMainTv);
            sl.addView(classicStatusSubTv);
            sCard.addView(sl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            classicStatusWave = new CyberJazzWidgets.WaveformBadgeView(this, true);
            classicStatusWave.setAccent(th.accent, true);
            sCard.addView(classicStatusWave, new LinearLayout.LayoutParams(dp(66), dp(66)));
            row1.addView(sCard, new LinearLayout.LayoutParams(0, dp(112), 1f));
        }
        if (showClockW || showStatusW) {
            leftCol.addView(row1);
            leftCol.addView(gapH(10));
        }

        // Row 2: Today Note + Classic VOL / RAM / BAT Rotary Dials
        if (showNoteW || showTimerW) {
            LinearLayout row2 = new LinearLayout(this);
            row2.setOrientation(LinearLayout.HORIZONTAL);
            if (showNoteW) {
                row2.addView(buildNoteCard(), new LinearLayout.LayoutParams(0, dp(104), 0.96f));
                if (showTimerW) row2.addView(gapW(10));
            }
            if (showTimerW) {
                LinearLayout kCard = new LinearLayout(this);
                kCard.setOrientation(LinearLayout.HORIZONTAL);
                kCard.setGravity(Gravity.CENTER);
                kCard.setPadding(dp(8), dp(8), dp(8), dp(8));
                kCard.setBackground(roundCard(20, cardBgColor(), borderColor()));
                volKnob = new CyberJazzWidgets.RotaryKnobView(this, "VOL");
                volKnob.setAccent(th.accent);
                volKnob.setOnKnobChange(v -> {
                    if (audioManager != null) {
                        int maxV = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        int target = Math.round(v * maxV);
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                        volKnob.setState(v, Math.round(v * 100) + "%");
                        if (volSeek != null) volSeek.setProgress(target);
                    }
                });
                ramKnob = new CyberJazzWidgets.RotaryKnobView(this, "RAM");
                ramKnob.setAccent(0xFF4BE09A);
                batKnob = new CyberJazzWidgets.RotaryKnobView(this, "BAT");
                batKnob.setAccent(th.textMain);
                kCard.addView(volKnob, new LinearLayout.LayoutParams(0, dp(86), 1f));
                kCard.addView(ramKnob, new LinearLayout.LayoutParams(0, dp(86), 1f));
                kCard.addView(batKnob, new LinearLayout.LayoutParams(0, dp(86), 1f));
                row2.addView(kCard, new LinearLayout.LayoutParams(0, dp(104), 1.04f));
            }
            leftCol.addView(row2);
            leftCol.addView(gapH(10));
        }

        if (showPlayerW) leftCol.addView(buildWideSpotifyCard(true));
        if (showLampW) {
            leftCol.addView(gapH(10));
            leftCol.addView(buildLampCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(68)));
        }

        split.addView(leftCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, showGridW ? 0.49f : 1f));
        if (showGridW) {
            split.addView(gapW(18));
            split.addView(buildHeroAppsGrid(true, 92, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.51f));
        }
        content.addView(split, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        sv.addView(content);
        outer.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    /** Independent Portrait Home with 3 proportional presets (zero dead space!). */
    private void buildPortraitHome(LinearLayout outer) {
        if (portPreset == PORT_MUSIC_STAND) {
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            if (showClockW) top.addView(buildHeaderCard(true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (showStatusW) {
                top.addView(gapW(8));
                top.addView(buildStatusPillCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
            }
            outer.addView(top);
            outer.addView(gapH(12));

            if (showPlayerW) {
                outer.addView(buildTallSpotifyCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 4.6f));
                outer.addView(gapH(12));
            }
            if (showGridW) {
                outer.addView(buildHeroAppsGrid(false, 114, true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 3.6f));
                outer.addView(gapH(12));
            }
            if (showTimerW || showNoteW) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                if (showTimerW) {
                    row.addView(buildTimerCard(true), new LinearLayout.LayoutParams(0, dp(104), 1f));
                    if (showNoteW) row.addView(gapW(10));
                }
                if (showNoteW) row.addView(buildNoteCard(), new LinearLayout.LayoutParams(0, dp(104), 1f));
                outer.addView(row);
            }
            if (showLampW) {
                outer.addView(gapH(10));
                outer.addView(buildLampCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(68)));
            }
        } else if (portPreset == PORT_EDITORIAL) {
            // EDITORIAL: Iconic giant desk clock + waveform top, Timer+Note, tight big-icon apps, Lamp bar, larger Spotify bottom
            outer.addView(buildEditorialClockHero(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 2.3f));
            outer.addView(gapH(12));
            if (showTimerW || showNoteW) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                if (showTimerW) {
                    row.addView(buildTimerCard(true), new LinearLayout.LayoutParams(0, dp(112), 1f));
                    if (showNoteW) row.addView(gapW(12));
                }
                if (showNoteW) row.addView(buildNoteCard(), new LinearLayout.LayoutParams(0, dp(112), 1f));
                outer.addView(row);
                outer.addView(gapH(12));
            }
            if (showGridW) {
                outer.addView(buildHeroAppsGrid(false, 134, true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 3.2f));
                outer.addView(gapH(10));
            }
            if (showLampW) {
                outer.addView(buildLampCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(68)));
                outer.addView(gapH(10));
            }
            if (showPlayerW) {
                outer.addView(buildWideSpotifyCard(false, true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(134)));
            }
        } else {
            // PORT_THUMB_HERO: Slim top greeting, BIG tight-fit apps, Timer+Note strip, Lamp bar, LARGE Spotify card in thumb zone
            if (showClockW || showStatusW) {
                LinearLayout top = new LinearLayout(this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                if (showClockW) top.addView(buildHeaderCard(true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (showStatusW) {
                    top.addView(gapW(8));
                    top.addView(buildStatusPillCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
                }
                outer.addView(top);
                outer.addView(gapH(10));
            }
            if (showGridW) {
                outer.addView(buildHeroAppsGrid(false, 146, true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 3.4f));
                outer.addView(gapH(10));
            }
            if (showTimerW || showNoteW) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                if (showTimerW) {
                    row.addView(buildTimerCard(true), new LinearLayout.LayoutParams(0, dp(108), 1f));
                    if (showNoteW) row.addView(gapW(12));
                }
                if (showNoteW) row.addView(buildNoteCard(), new LinearLayout.LayoutParams(0, dp(108), 1f));
                outer.addView(row);
                outer.addView(gapH(10));
            }
            if (showLampW) {
                outer.addView(buildLampCard(true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(68)));
                outer.addView(gapH(10));
            }
            if (showPlayerW) {
                outer.addView(buildTallSpotifyCard(false, true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 3.1f));
            }
        }
    }

    // -------------------------------------------------------------
    // MODULAR CARDS (Matching CyberDock Designer!)
    // -------------------------------------------------------------
    private View buildHeaderCard(boolean inlineRow) {
        ThemeSpec th = theme();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(inlineRow ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        wrap.setGravity(inlineRow ? Gravity.CENTER_VERTICAL : Gravity.CENTER_VERTICAL);
        wrap.setPadding(dp(8), dp(inlineRow ? 4 : 6), dp(8), dp(inlineRow ? 4 : 6));
        wrap.setOnLongClickListener(v -> { renderScreen(SCR_WORKBENCH); return true; });

        LinearLayout greetBlock = new LinearLayout(this);
        greetBlock.setOrientation(LinearLayout.VERTICAL);
        greetingTv = tv(greetingText(), inlineRow ? 22 : 24, th.accent, true, true);
        greetingTv.setSingleLine(true);
        greetingTv.setEllipsize(TextUtils.TruncateAt.END);
        subGreetingTv = tv(sessionSubtitle(), 11, th.textMuted, false, false);
        greetBlock.addView(greetingTv);
        greetBlock.addView(subGreetingTv);

        LinearLayout clockRow = new LinearLayout(this);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setGravity(Gravity.BOTTOM);
        clockRow.setOnClickListener(v -> renderScreen(SCR_NOW_PLAYING));
        headerClockTv = tv(fmtHNum.format(new Date()), inlineRow ? 26 : 36, th.textMain, true, true);
        headerClockTv.setIncludeFontPadding(false);
        headerAmPmTv = tv(fmtAmPm.format(new Date()), 11, th.accent, true, false);
        headerAmPmTv.setPadding(dp(5), 0, 0, dp(inlineRow ? 3 : 6));
        clockRow.addView(headerClockTv);
        clockRow.addView(headerAmPmTv);

        if (inlineRow) {
            wrap.addView(greetBlock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            wrap.addView(gapW(10));
            wrap.addView(clockRow);
        } else {
            wrap.addView(greetBlock);
            wrap.addView(gapH(6));
            wrap.addView(clockRow);
        }
        return wrap;
    }

    private View buildStatusPillCard() {
        ThemeSpec th = theme();
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(10), dp(5), dp(6), dp(5));
        pill.setBackground(roundTileBg(16));

        LinearLayout infoPart = new LinearLayout(this);
        infoPart.setOrientation(LinearLayout.HORIZONTAL);
        infoPart.setGravity(Gravity.CENTER);
        infoPart.setOnClickListener(v -> openIntent(new Intent(Settings.ACTION_WIFI_SETTINGS)));

        View dot = new View(this);
        dot.setBackground(roundCard(99, cWifi ? 0xFF4BE09A : 0xFFEF4444, 0x00000000));
        infoPart.addView(dot, new LinearLayout.LayoutParams(dp(7), dp(7)));
        infoPart.addView(gapW(6));

        topStatusTv = tv((cWifi ? "Wi-Fi" : "Off") + " · " + (cChg ? "⚡" : "") + cBatPct + "%", 10.5f, th.textMain, true, false);
        topStatusTv.setSingleLine(true);
        topStatusTv.setEllipsize(TextUtils.TruncateAt.END);
        infoPart.addView(topStatusTv);
        pill.addView(infoPart);

        pill.addView(gapW(7));
        View div = new View(this);
        div.setBackgroundColor(borderColor());
        pill.addView(div, new LinearLayout.LayoutParams(dp(1), dp(14)));
        pill.addView(gapW(5));

        View ramDot = new View(this);
        TextView cleanBtn = tv("RAM", 9f, th.accent, true, false);
        cleanBtn.setGravity(Gravity.CENTER);
        cleanBtn.setSingleLine(true);

        LinearLayout ramChip = new LinearLayout(this);
        ramChip.setOrientation(LinearLayout.HORIZONTAL);
        ramChip.setGravity(Gravity.CENTER);
        ramChip.setPadding(dp(7), dp(3), dp(7), dp(3));
        ramChip.addView(ramDot, new LinearLayout.LayoutParams(dp(6), dp(6)));
        ramChip.addView(gapW(5));
        ramChip.addView(cleanBtn);
        updateRamChip(ramChip, ramDot, cleanBtn);
        ramChip.setOnClickListener(v -> killBackgroundApps(ramChip, ramDot, cleanBtn));
        pill.addView(ramChip);
        return pill;
    }

    private void updateRamChip(LinearLayout chip, View dot, TextView tv) {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return;
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        double totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
        double usedGb = (mi.totalMem - mi.availMem) / (1024.0 * 1024.0 * 1024.0);
        int pct = mi.totalMem > 0 ? (int) Math.round(100.0 * (mi.totalMem - mi.availMem) / mi.totalMem) : 0;

        int color;
        if (pct < 65) color = 0xFF4BE09A;      // Green: smooth
        else if (pct <= 82) color = 0xFFE8AD57; // Amber: warm
        else color = 0xFFEF4444;                // Red: tight, tap to clear

        dot.setBackground(roundCard(99, color, 0x00000000));
        tv.setText(String.format(Locale.US, "%.1f/%.1fG", usedGb, totalGb));
        tv.setTextColor(color);
        chip.setBackground(roundCard(99, (color & 0x00FFFFFF) | 0x20000000, (color & 0x00FFFFFF) | 0x55000000));
    }

    private void killBackgroundApps(LinearLayout chip, View dot, TextView tv) {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return;
        ActivityManager.MemoryInfo before = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(before);
        final long beforeAvail = before.availMem;

        final String self = getPackageName();
        final List<String> targets = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (AppEntry a : allApps) {
            if (a == null || a.pkg == null) continue;
            String pkg = a.pkg;
            if (pkg.equals(self) || pkg.equals("com.android.launcher3")
                    || pkg.equals("com.android.systemui") || pkg.equals("com.topjohnwu.magisk")) continue;
            if (seen.add(pkg)) targets.add(pkg);
        }

        // Always do fast API kill immediately
        for (String pkg : targets) am.killBackgroundProcesses(pkg);

        // Also run real `am force-stop` via Magisk root so foreground/cached apps (Spotify, Kindle, Settings) actually exit
        new Thread(() -> {
            boolean usedRoot = false;
            int stopped = 0;
            try {
                StringBuilder cmd = new StringBuilder();
                for (String pkg : targets) {
                    if (pkg.matches("[a-zA-Z0-9._]+")) {
                        cmd.append("am force-stop ").append(pkg).append("; ");
                        stopped++;
                    }
                }
                if (cmd.length() > 0) {
                    Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd.toString()});
                    int rc = p.waitFor();
                    usedRoot = (rc == 0);
                }
            } catch (Exception ignored) {
                usedRoot = false;
            }
            try { Thread.sleep(450); } catch (InterruptedException ignored) {}
            final boolean didRoot = usedRoot;
            final int count = didRoot ? stopped : targets.size();
            new Handler(Looper.getMainLooper()).post(() -> {
                ActivityManager.MemoryInfo after = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(after);
                updateRamChip(chip, dot, tv);
                long freedMb = Math.max(0L, (after.availMem - beforeAvail) / (1024L * 1024L));
                String msg = didRoot
                        ? "Force-stopped " + count + " apps · +" + freedMb + " MB free"
                        : "Cleared " + count + " background apps (root optional)";
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            });
        }).start();
    }

    private View buildTimerCard(boolean compactRail) {
        ThemeSpec th = theme();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(compactRail ? 10 : 14), dp(10), dp(compactRail ? 10 : 14), dp(10));
        card.setBackground(roundCard(18, cardBgColor(), borderColor()));

        TextView lbl = tv(compactRail ? "TIMER" : "COOKING / FOCUS TIMER", 8.5f, th.textMuted, true, false);
        lbl.setLetterSpacing(0.12f);
        if (compactRail) lbl.setGravity(Gravity.CENTER);
        card.addView(lbl, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        timerDisplayTv = tv(formatTimer(timerRemainingSec), compactRail ? 24 : 30, timerRunning ? 0xFF1ED760 : th.textMain, true, false);
        timerDisplayTv.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        timerDisplayTv.setGravity(compactRail ? Gravity.CENTER : Gravity.START);
        timerDisplayTv.setPadding(0, dp(2), 0, dp(6));
        card.addView(timerDisplayTv);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER);

        TextView minusBtn = miniTimerBtn("−5", v -> adjustTimer(-5));
        timerToggleBtn = tv(timerRunning ? "PAUSE" : "START", 9, 0xFF0E1116, true, false);
        timerToggleBtn.setGravity(Gravity.CENTER);
        timerToggleBtn.setPadding(dp(6), dp(6), dp(6), dp(6));
        timerToggleBtn.setBackground(roundCard(99, timerRunning ? 0xFF1ED760 : th.accent, 0x00000000));
        timerToggleBtn.setOnClickListener(v -> {
            if (timerRemainingSec == 0) timerRemainingSec = timerPresetMin * 60L;
            timerRunning = !timerRunning;
            refreshTimerUi();
        });
        TextView plusBtn = miniTimerBtn("+5", v -> adjustTimer(5));

        btnRow.addView(minusBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
        btnRow.addView(gapW(4));
        btnRow.addView(timerToggleBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        btnRow.addView(gapW(4));
        btnRow.addView(plusBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
        card.addView(btnRow);
        return card;
    }

    private TextView miniTimerBtn(String label, View.OnClickListener click) {
        TextView b = tv(label, 9.5f, theme().textMain, true, false);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(2), dp(6), dp(2), dp(6));
        b.setBackground(pillBtnBg(0x22FFFFFF, borderColor()));
        b.setOnClickListener(click);
        return b;
    }

    private void adjustTimer(int deltaMin) {
        timerPresetMin = Math.max(1, Math.min(120, timerPresetMin + deltaMin));
        timerRunning = false;
        timerRemainingSec = timerPresetMin * 60L;
        savePrefs();
        refreshTimerUi();
    }

    private void refreshTimerUi() {
        if (timerDisplayTv != null) {
            timerDisplayTv.setText(formatTimer(timerRemainingSec));
            timerDisplayTv.setTextColor(timerRunning ? 0xFF1ED760 : theme().textMain);
        }
        if (timerToggleBtn != null) {
            timerToggleBtn.setText(timerRunning ? "PAUSE" : "START");
            timerToggleBtn.setBackground(roundCard(99, timerRunning ? 0xFF1ED760 : theme().accent, 0x00000000));
        }
        if (npTimerTv != null) {
            npTimerTv.setText("◷ " + formatTimer(timerRemainingSec));
            npTimerTv.setTextColor(timerRunning ? 0xFF1ED760 : theme().textMain);
        }
    }

    private void openLampApp() {
        AppEntry app = findApp(LAMP_PKG);
        if (app != null) launchApp(app);
        else Toast.makeText(this, "Bedside Lamp app not installed", Toast.LENGTH_SHORT).show();
    }

    private void requestLampStatus() {
        try {
            Intent i = new Intent(LAMP_ACTION_STATUS);
            i.setPackage(LAMP_PKG);
            sendBroadcast(i);
        } catch (Exception ignored) {}
    }

    private void sendLampPower(boolean on) {
        if (findApp(LAMP_PKG) == null) {
            lampStatusText = "Not installed";
            refreshLampUi();
            Toast.makeText(this, "Lamp app not installed", Toast.LENGTH_SHORT).show();
            return;
        }
        lampIsOn = on;
        lampStatusText = "…";
        refreshLampUi();
        try {
            Intent i = new Intent(LAMP_ACTION_POWER);
            i.setPackage(LAMP_PKG);
            i.putExtra("on", on);
            i.putExtra("rgb", lampRgb);
            sendBroadcast(i);
        } catch (Exception ignored) {}
    }

    private void sendLampRgb(int rgb24) {
        if (findApp(LAMP_PKG) == null) {
            lampStatusText = "Not installed";
            refreshLampUi();
            Toast.makeText(this, "Lamp app not installed", Toast.LENGTH_SHORT).show();
            return;
        }
        lampRgb = rgb24 & 0xFFFFFF;
        lampIsOn = true;
        lampStatusText = "…";
        refreshLampUi();
        try {
            Intent i = new Intent(LAMP_ACTION_RGB);
            i.setPackage(LAMP_PKG);
            i.putExtra("rgb", lampRgb);
            sendBroadcast(i);
        } catch (Exception ignored) {}
    }

    private void styleRainbowSeekBar(SeekBar sb) {
        int[] rainbow = {
                0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759,
                0xFF00C7BE, 0xFF007AFF, 0xFFAF52DE, 0xFFFF2D55, 0xFFFF3B30
        };
        GradientDrawable track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, rainbow);
        track.setCornerRadius(dp(99));
        track.setSize(-1, dp(7));
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new Drawable[]{track});
        ld.setLayerGravity(0, Gravity.CENTER_VERTICAL);
        ld.setLayerHeight(0, dp(7));
        sb.setProgressDrawable(ld);
        sb.setSplitTrack(false);

        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(0xFFFFFFFF);
        thumb.setStroke(dp(2), 0xAA000000);
        thumb.setSize(dp(16), dp(16));
        sb.setThumb(thumb);
        sb.setMinimumHeight(dp(24));
    }

    private void refreshLampUi() {
        int liveColor = 0xFF000000 | (lampRgb & 0xFFFFFF);
        if (lampOrbView != null) {
            GradientDrawable orb = new GradientDrawable();
            orb.setShape(GradientDrawable.OVAL);
            if (lampIsOn) {
                orb.setColor(liveColor);
                orb.setStroke(dp(2), 0x88FFFFFF);
            } else {
                orb.setColor(0xFF22252E);
                orb.setStroke(dp(1), 0x55FFFFFF);
            }
            lampOrbView.setBackground(orb);
        }
        if (lampSubTv != null) {
            lampSubTv.setText(lampStatusText);
            lampSubTv.setTextColor(lampIsOn ? liveColor : theme().textMuted);
        }
        if (lampStateBtn != null) {
            lampStateBtn.setText(lampIsOn ? "ON" : "OFF");
            lampStateBtn.setTextColor(lampIsOn ? 0xFF0D1016 : theme().textMain);
            lampStateBtn.setBackground(roundCard(999, lampIsOn ? liveColor : 0x26FFFFFF, lampIsOn ? 0x44FFFFFF : borderColor()));
        }
        if (lampHueSeek != null && !lampHueSeek.isPressed()) {
            lampHueSeek.setProgress(Math.round(lampHue));
        }
    }

    /** Sleek, minimal Bedside Lamp 2 card: glowing color orb + ON/OFF pill + full-spectrum RGB slider. */
    private View buildLampCard(boolean horizontalStrip) {
        ThemeSpec th = theme();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(horizontalStrip ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(horizontalStrip ? 14 : 12), dp(horizontalStrip ? 10 : 10), dp(horizontalStrip ? 14 : 12), dp(horizontalStrip ? 10 : 10));
        card.setBackground(roundCard(18, cardBgColor(), borderColor()));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        lampOrbView = new View(this);
        lampOrbView.setOnClickListener(v -> openLampApp());
        int orbSz = dp(horizontalStrip ? 26 : 22);
        header.addView(lampOrbView, new LinearLayout.LayoutParams(orbSz, orbSz));
        header.addView(gapW(8));

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setOnClickListener(v -> openLampApp());
        TextView title = tv("LAMP", horizontalStrip ? 10 : 9, th.textMain, true, false);
        title.setLetterSpacing(0.14f);
        lampSubTv = tv(lampStatusText, 9, th.textMuted, true, false);
        tx.addView(title);
        tx.addView(lampSubTv);
        header.addView(tx, horizontalStrip
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!horizontalStrip) {
            lampStateBtn = tv(lampIsOn ? "ON" : "OFF", 9.5f, lampIsOn ? 0xFF0D1016 : th.textMain, true, false);
            lampStateBtn.setGravity(Gravity.CENTER);
            lampStateBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
            lampStateBtn.setOnClickListener(v -> sendLampPower(!lampIsOn));
            header.addView(lampStateBtn);
        }

        lampHueSeek = new SeekBar(this);
        lampHueSeek.setMax(360);
        lampHueSeek.setProgress(Math.round(lampHue));
        styleRainbowSeekBar(lampHueSeek);
        lampHueSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) {
                    lampHue = p;
                    int previewRgb = Color.HSVToColor(new float[]{p, 0.92f, 1f}) & 0xFFFFFF;
                    lampRgb = previewRgb;
                    if (lampOrbView != null) {
                        GradientDrawable orb = new GradientDrawable();
                        orb.setShape(GradientDrawable.OVAL);
                        orb.setColor(0xFF000000 | previewRgb);
                        orb.setStroke(dp(2), 0x88FFFFFF);
                        lampOrbView.setBackground(orb);
                    }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                int rgb = Color.HSVToColor(new float[]{sb.getProgress(), 0.92f, 1f}) & 0xFFFFFF;
                sendLampRgb(rgb);
            }
        });

        if (horizontalStrip) {
            card.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            card.addView(gapW(12));
            card.addView(lampHueSeek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(gapW(12));
            lampStateBtn = tv(lampIsOn ? "ON" : "OFF", 10, lampIsOn ? 0xFF0D1016 : th.textMain, true, false);
            lampStateBtn.setGravity(Gravity.CENTER);
            lampStateBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
            lampStateBtn.setOnClickListener(v -> sendLampPower(!lampIsOn));
            card.addView(lampStateBtn);
        } else {
            card.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            card.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
            card.addView(lampHueSeek, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        refreshLampUi();
        return card;
    }

    private View buildNoteCard() {
        ThemeSpec th = theme();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.setBackground(roundTileBg(18));
        card.setOnClickListener(v -> editNoteDialog());

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        bar.setBackground(roundCard(99, th.accent, 0x00000000));
        hdr.addView(bar, new LinearLayout.LayoutParams(dp(3), dp(12)));
        hdr.addView(gapW(6));
        TextView t = tv("TODAY", 8.5f, th.textMuted, true, false);
        t.setLetterSpacing(0.14f);
        hdr.addView(t);
        card.addView(hdr);
        card.addView(gapH(6));

        TextView body = tv(focusNote, 11.5f, th.textMain, false, false);
        body.setMaxLines(4);
        body.setLineSpacing(dp(2), 1f);
        body.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(body);
        return card;
    }

    /** Iconic full-width Editorial Desk Clock hero card for Portrait Editorial preset. */
    private View buildEditorialClockHero() {
        ThemeSpec th = theme();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(22), dp(18), dp(18), dp(18));
        card.setBackground(heroCardBg(24));
        card.setOnClickListener(v -> renderScreen(SCR_NOW_PLAYING));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        greetingTv = tv(greetingText(), 18, th.accent, true, true);
        subGreetingTv = tv(fmtFullDate.format(new Date()).toUpperCase(Locale.US), 10, th.textMuted, true, false);
        subGreetingTv.setLetterSpacing(0.12f);
        subGreetingTv.setPadding(0, dp(2), 0, dp(6));

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.BOTTOM);
        headerClockTv = tv(fmtHNum.format(new Date()), 68, th.textMain, true, true);
        headerClockTv.setIncludeFontPadding(false);
        headerAmPmTv = tv(fmtAmPm.format(new Date()), 16, th.accent, true, false);
        headerAmPmTv.setPadding(dp(8), 0, 0, dp(10));
        timeRow.addView(headerClockTv);
        timeRow.addView(headerAmPmTv);

        left.addView(greetingTv);
        left.addView(subGreetingTv);
        left.addView(timeRow);
        card.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        right.setMinimumWidth(dp(116));
        if (showStatusW) {
            View pill = buildStatusPillCard();
            right.addView(pill, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)));
            right.addView(gapH(10));
        }
        classicStatusWave = new CyberJazzWidgets.WaveformBadgeView(this, true);
        classicStatusWave.setAccent(th.accent, true);
        right.addView(classicStatusWave, new LinearLayout.LayoutParams(dp(92), dp(92)));
        card.addView(right);
        return card;
    }

    private View buildWideSpotifyCard(boolean land) {
        return buildWideSpotifyCard(land, false);
    }

    private View buildWideSpotifyCard(boolean land, boolean roomyPortrait) {
        ThemeSpec th = theme();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(roomyPortrait ? 18 : 14), dp(roomyPortrait ? 14 : 10), dp(roomyPortrait ? 18 : 14), dp(roomyPortrait ? 14 : 10));
        activeMusicRadiusDp = roomyPortrait ? 22f : 20f;
        card.setBackground(heroCardBg(activeMusicRadiusDp));
        activeMusicCard = card;

        coverView = new CyberJazzWidgets.CoverArtView(this);
        coverView.setCornerRatio(0.14f);
        attachCoverSwipe(coverView, () -> renderScreen(SCR_NOW_PLAYING));
        int artSz = dp(land ? 76 : (roomyPortrait ? 92 : 66));
        card.addView(coverView, new LinearLayout.LayoutParams(artSz, artSz));
        card.addView(gapW(roomyPortrait ? 16 : 12));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);

        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        metaRow.setOnClickListener(v -> renderScreen(SCR_NOW_PLAYING));

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        musicStateTv = tv("● SPOTIFY", 8.5f, 0xFF1ED760, true, false);
        musicStateTv.setLetterSpacing(0.14f);
        musicTitleTv = tv("Nothing Playing", land ? 18 : (roomyPortrait ? 20 : 16), th.textMain, true, true);
        musicTitleTv.setSingleLine(true);
        musicTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        musicSubTv = tv("Tap cover for full-screen player", roomyPortrait ? 12 : 10.5f, th.textMuted, false, false);
        musicSubTv.setSingleLine(true);
        musicSubTv.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(musicStateTv);
        meta.addView(musicTitleTv);
        meta.addView(musicSubTv);
        metaRow.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (land) {
            playerWave = new CyberJazzWidgets.WaveformBadgeView(this, false);
            playerWave.setAccent(th.accent, false);
            metaRow.addView(playerWave, new LinearLayout.LayoutParams(dp(58), dp(26)));
        }
        attachCoverSwipe(metaRow, () -> renderScreen(SCR_NOW_PLAYING));
        mid.addView(metaRow);
        mid.addView(buildProgressRow(false));
        card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(gapW(10));
        View div = new View(this);
        div.setBackgroundColor(0x24FFFFFF);
        card.addView(div, new LinearLayout.LayoutParams(dp(1), dp(roomyPortrait ? 60 : 48)));
        card.addView(gapW(10));

        LinearLayout trans = new LinearLayout(this);
        trans.setOrientation(LinearLayout.HORIZONTAL);
        trans.setGravity(Gravity.CENTER_VERTICAL);
        trans.addView(transportBtn("⏮", 0, false, false));
        trans.addView(gapW(6));
        playPauseBtn = transportBtn("▶", 1, true, false);
        trans.addView(playPauseBtn);
        trans.addView(gapW(6));
        trans.addView(transportBtn("⏭", 2, false, false));
        card.addView(trans);
        return wrapWithSyncToggle(card);
    }

    private View buildTallSpotifyCard(boolean heroPortrait) {
        return buildTallSpotifyCard(heroPortrait, false);
    }

    private View buildTallSpotifyCard(boolean heroPortrait, boolean compactThumb) {
        ThemeSpec th = theme();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(heroPortrait ? 22 : 18), dp(heroPortrait ? 18 : 14), dp(heroPortrait ? 22 : 18), dp(heroPortrait ? 18 : 14));
        activeMusicRadiusDp = 24f;
        card.setBackground(heroCardBg(24f));
        activeMusicCard = card;

        if (compactThumb) {
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            coverView = new CyberJazzWidgets.CoverArtView(this);
            coverView.setCornerRatio(0.11f);
            attachCoverSwipe(coverView, () -> renderScreen(SCR_NOW_PLAYING));
            top.addView(coverView, new LinearLayout.LayoutParams(dp(124), dp(124)));
            top.addView(gapW(18));

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);

            LinearLayout metaZone = new LinearLayout(this);
            metaZone.setOrientation(LinearLayout.VERTICAL);
            musicStateTv = tv("● SPOTIFY", 9.5f, 0xFF1ED760, true, false);
            musicStateTv.setLetterSpacing(0.16f);
            musicTitleTv = tv("Nothing Playing", 23, th.textMain, true, true);
            musicTitleTv.setMaxLines(2);
            musicTitleTv.setEllipsize(TextUtils.TruncateAt.END);
            musicTitleTv.setPadding(0, dp(4), 0, dp(2));
            musicSubTv = tv("Tap cover for full-screen", 12.5f, th.textMuted, false, false);
            musicSubTv.setSingleLine(true);
            musicSubTv.setEllipsize(TextUtils.TruncateAt.END);
            metaZone.addView(musicStateTv);
            metaZone.addView(musicTitleTv);
            metaZone.addView(musicSubTv);
            attachCoverSwipe(metaZone, () -> renderScreen(SCR_NOW_PLAYING));
            info.addView(metaZone);
            info.addView(gapH(12));

            LinearLayout trans = new LinearLayout(this);
            trans.setOrientation(LinearLayout.HORIZONTAL);
            trans.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            trans.addView(transportBtn("⏮", 0, false, false));
            trans.addView(gapW(12));
            playPauseBtn = transportBtn("▶", 1, true, false);
            trans.addView(playPauseBtn);
            trans.addView(gapW(12));
            trans.addView(transportBtn("⏭", 2, false, false));
            info.addView(trans);
            top.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(top);
            card.addView(gapH(12));
            card.addView(buildProgressRow(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return wrapWithSyncToggle(card);
        }

        LinearLayout upperZone = new LinearLayout(this);
        upperZone.setOrientation(LinearLayout.VERTICAL);
        upperZone.setGravity(Gravity.CENTER_HORIZONTAL);

        coverView = new CyberJazzWidgets.CoverArtView(this);
        coverView.setCornerRatio(0.10f);
        int artSz = dp(heroPortrait ? 216 : 118);
        upperZone.addView(coverView, new LinearLayout.LayoutParams(artSz, artSz));
        upperZone.addView(gapH(heroPortrait ? 14 : 10));

        musicStateTv = tv("● SPOTIFY", 9.5f, 0xFF1ED760, true, false);
        musicStateTv.setLetterSpacing(0.16f);
        musicStateTv.setGravity(Gravity.CENTER);
        musicTitleTv = tv("Nothing Playing", heroPortrait ? 25 : 19, th.textMain, true, true);
        musicTitleTv.setGravity(Gravity.CENTER);
        musicTitleTv.setSingleLine(true);
        musicTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        musicSubTv = tv("Tap cover for full-screen", heroPortrait ? 13 : 11, th.textMuted, false, false);
        musicSubTv.setGravity(Gravity.CENTER);
        musicSubTv.setSingleLine(true);
        musicSubTv.setEllipsize(TextUtils.TruncateAt.END);
        upperZone.addView(musicStateTv);
        upperZone.addView(musicTitleTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        upperZone.addView(musicSubTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (heroPortrait) {
            upperZone.addView(gapH(6));
            lyricsLineTv = tv("", 12, 0xE6FFFFFF, false, true);
            lyricsLineTv.setGravity(Gravity.CENTER);
            lyricsLineTv.setSingleLine(true);
            lyricsLineTv.setEllipsize(TextUtils.TruncateAt.END);
            lyricsLineTv.setVisibility(View.GONE);
            upperZone.addView(lyricsLineTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            upperZone.addView(gapH(6));
            playerWave = new CyberJazzWidgets.WaveformBadgeView(this, false);
            playerWave.setAccent(th.accent, false);
            upperZone.addView(playerWave, new LinearLayout.LayoutParams(dp(140), dp(24)));
        }
        attachCoverSwipe(upperZone, () -> renderScreen(SCR_NOW_PLAYING));
        card.addView(upperZone, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(gapH(heroPortrait ? 8 : 6));

        card.addView(buildProgressRow(false), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(gapH(heroPortrait ? 14 : 12));

        LinearLayout trans = new LinearLayout(this);
        trans.setOrientation(LinearLayout.HORIZONTAL);
        trans.setGravity(Gravity.CENTER);
        trans.addView(transportBtn("⏮", 0, false, false));
        trans.addView(gapW(heroPortrait ? 18 : 10));
        playPauseBtn = transportBtn("▶", 1, true, false);
        trans.addView(playPauseBtn);
        trans.addView(gapW(heroPortrait ? 18 : 10));
        trans.addView(transportBtn("⏭", 2, false, false));
        card.addView(trans);
        return wrapWithSyncToggle(card);
    }

    private View wrapWithSyncToggle(View card) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ThemeSpec th = theme();
        musicSyncPaused = getSharedPreferences("cyberdock", MODE_PRIVATE).getBoolean("music_sync_paused", false);
        TextView btn = tv(musicSyncPaused ? "▶" : "⏸", 9.5f, musicSyncPaused ? th.accent : 0xB3FFFFFF, true, false);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(8), dp(4), dp(8), dp(4));
        btn.setBackground(roundCard(99, musicSyncPaused ? ((th.accent & 0x00FFFFFF) | 0x2A000000) : 0x550E1116,
                musicSyncPaused ? ((th.accent & 0x00FFFFFF) | 0x66000000) : 0x33FFFFFF));
        btn.setOnClickListener(v -> {
            musicSyncPaused = !musicSyncPaused;
            getSharedPreferences("cyberdock", MODE_PRIVATE).edit()
                    .putBoolean("music_sync_paused", musicSyncPaused).apply();
            updateSyncToggleLook();
            if (musicSyncPaused) {
                if (coverView != null) {
                    coverView.setArt(null, theme().accent);
                    coverView.setPlaying(false);
                }
                if (playerWave != null) playerWave.setAccent(theme().accent, false);
                if (activeMusicCard != null) activeMusicCard.setBackground(heroCardBg(activeMusicRadiusDp));
                if (musicStateTv != null) {
                    musicStateTv.setText("SNOOZED");
                    musicStateTv.setTextColor(theme().accent);
                }
                if (musicTitleTv != null) musicTitleTv.setText("Widget Paused");
                if (musicSubTv != null) musicSubTv.setText("Speaker keeps playing · Tap ▶ to resume");
                if (playPauseBtn != null) playPauseBtn.setText("▶");
            } else {
                updateTick(false);
            }
        });
        syncToggleBtn = btn;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        lp.setMargins(0, dp(9), dp(11), 0);
        wrap.addView(btn, lp);
        return wrap;
    }

    private void updateSyncToggleLook() {
        if (syncToggleBtn == null) return;
        ThemeSpec th = theme();
        syncToggleBtn.setText(musicSyncPaused ? "▶" : "⏸");
        syncToggleBtn.setTextColor(musicSyncPaused ? th.accent : 0xB3FFFFFF);
        syncToggleBtn.setBackground(roundCard(99, musicSyncPaused ? ((th.accent & 0x00FFFFFF) | 0x2A000000) : 0x550E1116,
                musicSyncPaused ? ((th.accent & 0x00FFFFFF) | 0x66000000) : 0x33FFFFFF));
    }
    private View buildHeroAppsGrid(boolean land, int baseTileDp, boolean fillParent) {
        ThemeSpec th = theme();

        List<AppEntry> gridApps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (AppEntry a : allApps) {
            if (a != null && a.pkg != null && !a.pkg.equals(getPackageName()) && seen.add(a.pkg)) {
                gridApps.add(a);
            }
        }

        int rows = gridApps.size() <= 4 ? 1 : 2;
        int tileH = baseTileDp;
        if (iconSizeMode == 0) tileH = Math.round(baseTileDp * 0.84f);
        else if (iconSizeMode == 2) tileH = Math.round(baseTileDp * 1.12f);

        int maxTileH = land ? 138 : 154;
        int cappedH = Math.min(maxTileH, Math.max(tileH, fillParent ? (land ? 120 : 136) : tileH));
        int tileW = land ? 136 : 148;
        if (iconSizeMode == 0) tileW = Math.round(tileW * 0.86f);
        else if (iconSizeMode == 2) tileW = Math.round(tileW * 1.10f);

        int iconDp = Math.round(cappedH * 0.56f);
        if (iconSizeMode == 0) iconDp = Math.round(cappedH * 0.46f);
        else if (iconSizeMode == 2) iconDp = Math.round(cappedH * 0.62f);
        int gap = dp(land ? 12 : 12);

        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setGravity(Gravity.CENTER_VERTICAL);
        track.setPadding(dp(2), 0, dp(8), 0);

        int totalItems = gridApps.size() + 1;
        int cols = Math.max(1, (totalItems + rows - 1) / rows);

        int idx = 0;
        for (int c = 0; c < cols; c++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_VERTICAL);

            for (int r = 0; r < rows; r++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(tileW), dp(cappedH));
                if (r < rows - 1) lp.bottomMargin = gap;

                if (idx < gridApps.size()) {
                    final AppEntry app = gridApps.get(idx);
                    LinearLayout tile = new LinearLayout(this);
                    tile.setOrientation(LinearLayout.VERTICAL);
                    tile.setGravity(Gravity.CENTER);
                    tile.setPadding(dp(8), dp(10), dp(8), dp(10));
                    tile.setBackground(appHeroTileBg(24, false));

                    ImageView iv = new ImageView(this);
                    if (app.icon != null) iv.setImageDrawable(app.icon);
                    tile.addView(iv, new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp)));

                    if (showLabelsW) {
                        TextView lbl = tv(app.label, land ? 12f : 12f, th.textMain, true, false);
                        lbl.setGravity(Gravity.CENTER);
                        lbl.setSingleLine(true);
                        lbl.setEllipsize(TextUtils.TruncateAt.END);
                        lbl.setPadding(dp(4), dp(7), dp(4), 0);
                        tile.addView(lbl, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    }
                    tile.setOnClickListener(v -> launchApp(app));
                    tile.setOnLongClickListener(v -> { showAppMenu(app); return true; });
                    col.addView(tile, lp);
                } else if (idx == gridApps.size()) {
                    LinearLayout tile = new LinearLayout(this);
                    tile.setOrientation(LinearLayout.VERTICAL);
                    tile.setGravity(Gravity.CENTER);
                    tile.setPadding(dp(8), dp(10), dp(8), dp(10));
                    tile.setBackground(appHeroTileBg(24, true));

                    TextView plus = tv("+", land ? 34 : 34, th.accent, false, false);
                    plus.setGravity(Gravity.CENTER);
                    plus.setIncludeFontPadding(false);
                    tile.addView(plus);

                    if (showLabelsW) {
                        TextView pl = tv("All Apps", land ? 11.5f : 11.5f, th.textMuted, true, false);
                        pl.setGravity(Gravity.CENTER);
                        pl.setSingleLine(true);
                        pl.setPadding(0, dp(4), 0, 0);
                        tile.addView(pl);
                    }
                    tile.setOnClickListener(v -> renderScreen(SCR_DRAWER));
                    col.addView(tile, lp);
                } else {
                    col.addView(new View(this), lp);
                }
                idx++;
            }

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (c < cols - 1) clp.rightMargin = gap;
            track.addView(col, clp);
        }

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setFillViewport(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        hsv.setHorizontalFadingEdgeEnabled(true);
        hsv.setFadingEdgeLength(dp(20));

        LinearLayout centerHost = new LinearLayout(this);
        centerHost.setOrientation(LinearLayout.VERTICAL);
        centerHost.setGravity(Gravity.CENTER_VERTICAL);
        centerHost.addView(track, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        hsv.addView(centerHost, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return hsv;
    }

    // -------------------------------------------------------------
    // SCREEN 02: GALLERY-MINIMAL FULL-SCREEN NOW PLAYING
    // -------------------------------------------------------------
    private View buildNowPlayingScreen() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(isLand() ? 32 : 26), dp(16), dp(isLand() ? 32 : 26), dp(22));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView backChevron = tv("⌄", 24, 0xE6FFFFFF, false, false);
        backChevron.setGravity(Gravity.CENTER);
        backChevron.setPadding(0, 0, 0, dp(4));
        backChevron.setBackground(pillBtnBg(0x20FFFFFF, 0x26FFFFFF));
        backChevron.setOnClickListener(v -> renderScreen(SCR_HOME));
        topBar.addView(backChevron, new LinearLayout.LayoutParams(dp(42), dp(42)));

        npClockTv = tv(fmtHM.format(new Date()) + "  ·  " + cBatPct + "%", 12, 0xCCFFFFFF, true, false);
        npClockTv.setLetterSpacing(0.14f);
        npClockTv.setGravity(Gravity.CENTER);
        topBar.addView(npClockTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView openSp = tv("SPOTIFY ↗", 10, 0xFF1ED760, true, false);
        openSp.setLetterSpacing(0.08f);
        openSp.setPadding(dp(14), dp(8), dp(14), dp(8));
        openSp.setBackground(roundCard(999, 0x241ED760, 0x551ED760));
        openSp.setOnClickListener(v -> openSpotify());
        topBar.addView(openSp);
        outer.addView(topBar);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(isLand() ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER);

        coverView = new CyberJazzWidgets.CoverArtView(this);
        coverView.setCornerRatio(0.07f);
        attachCoverSwipe(coverView, null);
        int artSize = dp(isLand() ? 330 : 368);

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setGravity(isLand() ? Gravity.START : Gravity.CENTER_HORIZONTAL);
        infoCol.setPadding(dp(isLand() ? 38 : 6), dp(isLand() ? 0 : 28), dp(isLand() ? 10 : 6), 0);

        musicStateTv = tv("●  SPOTIFY", 10, 0xFF1ED760, true, false);
        musicStateTv.setLetterSpacing(0.20f);
        musicStateTv.setGravity(isLand() ? Gravity.START : Gravity.CENTER);

        musicTitleTv = tv("Nothing Playing", isLand() ? 32 : 30, 0xFFF8F5F0, true, true);
        musicTitleTv.setGravity(isLand() ? Gravity.START : Gravity.CENTER);
        musicTitleTv.setMaxLines(2);
        musicTitleTv.setLineSpacing(0f, 1.08f);
        musicTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        musicTitleTv.setPadding(0, dp(10), 0, dp(6));

        musicSubTv = tv("Play any track on Spotify", 15, 0xCCFFFFFF, false, false);
        musicSubTv.setGravity(isLand() ? Gravity.START : Gravity.CENTER);
        musicSubTv.setSingleLine(true);
        musicSubTv.setEllipsize(TextUtils.TruncateAt.END);

        musicAlbumTv = tv("", 12, 0x80FFFFFF, false, false);
        musicAlbumTv.setGravity(isLand() ? Gravity.START : Gravity.CENTER);
        musicAlbumTv.setSingleLine(true);
        musicAlbumTv.setEllipsize(TextUtils.TruncateAt.END);
        musicAlbumTv.setPadding(0, dp(3), 0, 0);

        LinearLayout npMetaZone = new LinearLayout(this);
        npMetaZone.setOrientation(LinearLayout.VERTICAL);
        npMetaZone.setGravity(isLand() ? Gravity.START : Gravity.CENTER_HORIZONTAL);
        npMetaZone.addView(musicStateTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        npMetaZone.addView(musicTitleTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        npMetaZone.addView(musicSubTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        npMetaZone.addView(musicAlbumTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        lyricsLineTv = tv("", 14, 0xF2FFFFFF, false, true);
        lyricsLineTv.setGravity(isLand() ? Gravity.START : Gravity.CENTER);
        lyricsLineTv.setMaxLines(2);
        lyricsLineTv.setEllipsize(TextUtils.TruncateAt.END);
        lyricsLineTv.setPadding(0, dp(10), 0, 0);
        lyricsLineTv.setVisibility(View.GONE);
        npMetaZone.addView(lyricsLineTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        attachCoverSwipe(npMetaZone, null);
        infoCol.addView(npMetaZone, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        infoCol.addView(gapH(20));

        infoCol.addView(buildProgressRow(true));
        infoCol.addView(gapH(24));

        LinearLayout trans = new LinearLayout(this);
        trans.setOrientation(LinearLayout.HORIZONTAL);
        trans.setGravity(Gravity.CENTER);
        trans.addView(transportBtn("⏮", 0, false, true));
        trans.addView(gapW(30));
        playPauseBtn = transportBtn("▶", 1, true, true);
        trans.addView(playPauseBtn);
        trans.addView(gapW(30));
        trans.addView(transportBtn("⏭", 2, false, true));
        infoCol.addView(trans, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        infoCol.addView(gapH(26));

        LinearLayout utilRow = new LinearLayout(this);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        utilRow.setGravity(Gravity.CENTER_VERTICAL);
        utilRow.setPadding(dp(18), dp(10), dp(18), dp(10));
        utilRow.setBackground(roundCard(999, 0x26FFFFFF, 0x24FFFFFF));

        utilRow.addView(tv("VOL", 9, 0xAAFFFFFF, true, false));
        utilRow.addView(gapW(6));
        volSeek = new SeekBar(this);
        int maxV = audioManager != null ? audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) : 15;
        int curV = audioManager != null ? audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) : 7;
        volSeek.setMax(maxV);
        volSeek.setProgress(curV);
        styleSleekSeekBar(volSeek, 0xE6FFFFFF, 0x30FFFFFF, 10);
        volSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u && audioManager != null) audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        utilRow.addView(volSeek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View sep = new View(this);
        sep.setBackgroundColor(0x2EFFFFFF);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(1), dp(18));
        slp.leftMargin = dp(12); slp.rightMargin = dp(12);
        utilRow.addView(sep, slp);

        npTimerTv = tv("◷ " + formatTimer(timerRemainingSec), 11, timerRunning ? 0xFF1ED760 : 0xE6FFFFFF, true, false);
        npTimerTv.setPadding(dp(6), dp(4), dp(6), dp(4));
        npTimerTv.setOnClickListener(v -> {
            if (timerRemainingSec == 0) timerRemainingSec = timerPresetMin * 60L;
            timerRunning = !timerRunning;
            refreshTimerUi();
        });
        npTimerTv.setOnLongClickListener(v -> {
            int[] pr = {5, 10, 15, 25, 45, 60};
            int nx = pr[0];
            for (int i = 0; i < pr.length; i++) if (pr[i] == timerPresetMin) { nx = pr[(i + 1) % pr.length]; break; }
            timerPresetMin = nx; timerRunning = false; timerRemainingSec = nx * 60L; savePrefs();
            Toast.makeText(this, "Timer set: " + nx + "m", Toast.LENGTH_SHORT).show();
            refreshTimerUi();
            return true;
        });
        utilRow.addView(npTimerTv);
        infoCol.addView(utilRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (isLand()) {
            mid.addView(coverView, new LinearLayout.LayoutParams(artSize, artSize));
            mid.addView(infoCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            mid.addView(coverView, new LinearLayout.LayoutParams(artSize, artSize));
            mid.addView(infoCol, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        outer.addView(mid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return outer;
    }

    private void styleSleekSeekBar(SeekBar sb, int activeColor, int trackColor, int thumbDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(99));
        bg.setColor(trackColor);
        bg.setSize(-1, dp(3));

        GradientDrawable fg = new GradientDrawable();
        fg.setShape(GradientDrawable.RECTANGLE);
        fg.setCornerRadius(dp(99));
        fg.setColor(activeColor);
        fg.setSize(-1, dp(3));

        android.graphics.drawable.ClipDrawable clipFg = new android.graphics.drawable.ClipDrawable(
                fg, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new Drawable[]{bg, clipFg});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        layers.setLayerGravity(0, Gravity.CENTER_VERTICAL);
        layers.setLayerGravity(1, Gravity.CENTER_VERTICAL);
        layers.setLayerHeight(0, dp(3));
        layers.setLayerHeight(1, dp(3));

        sb.setProgressDrawable(layers);
        sb.setSplitTrack(false);

        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(activeColor);
        thumb.setSize(dp(thumbDp), dp(thumbDp));
        sb.setThumb(thumb);
        sb.setMinimumHeight(dp(20));
    }

    private LinearLayout buildProgressRow(boolean large) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(large ? 0 : 6), 0, 0);

        trackPosTv = tv("0:00", large ? 10 : 9, large ? 0xE6FFFFFF : theme().textMain, true, false);
        trackPosTv.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        trackPosTv.setPadding(dp(7), dp(2), dp(7), dp(2));
        trackPosTv.setBackground(roundCard(99, 0x26FFFFFF, 0x22FFFFFF));
        trackDurTv = tv("--:--", large ? 10 : 9, large ? 0xB3FFFFFF : theme().textMuted, true, false);
        trackDurTv.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        trackDurTv.setPadding(dp(7), dp(2), dp(7), dp(2));
        trackDurTv.setBackground(roundCard(99, 0x1AFFFFFF, 0x1CFFFFFF));
        trackSeek = new SeekBar(this);
        trackSeek.setMax(1000);
        trackSeek.setProgress(0);
        styleSleekSeekBar(trackSeek, large ? 0xFFFFFFFF : theme().accent, 0x30FFFFFF, large ? 12 : 9);
        trackSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u && lastDurationMs > 0 && trackPosTv != null) {
                    trackPosTv.setText(formatShortTime((lastDurationMs * p) / 1000000L));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { isScrubbing = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                isScrubbing = false;
                if (lastDurationMs > 0) MediaBridgeService.seekTo(MainActivity.this, (lastDurationMs * sb.getProgress()) / 1000L);
            }
        });
        row.addView(trackPosTv);
        row.addView(gapW(6));
        row.addView(trackSeek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gapW(6));
        row.addView(trackDurTv);
        return row;
    }

    private TextView transportBtn(String sym, int action, boolean primary, boolean large) {
        ThemeSpec th = theme();
        int sz = dp(primary ? (large ? 72 : 44) : (large ? 52 : 34));
        TextView t = tv(sym, primary ? (large ? 24 : 15) : (large ? 21 : 12),
                primary ? 0xFF0A0D12 : (large ? 0xE6FFFFFF : th.textMain), true, false);
        t.setGravity(Gravity.CENTER);
        if (primary) {
            t.setBackground(roundCard(999, large ? 0xFFF7F4EF : th.accent, large ? 0x44FFFFFF : th.accent));
        } else {
            t.setBackground(pillBtnBg(large ? 0x00000000 : 0x22FFFFFF, large ? 0x00000000 : 0x28FFFFFF));
        }
        t.setOnClickListener(v -> {
            boolean ok;
            if (action == 0) ok = MediaBridgeService.skipPrev(this);
            else if (action == 1) ok = MediaBridgeService.togglePlayPause(this);
            else ok = MediaBridgeService.skipNext(this);
            if (!ok) {
                int kc = action == 0 ? KeyEvent.KEYCODE_MEDIA_PREVIOUS
                        : action == 1 ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE : KeyEvent.KEYCODE_MEDIA_NEXT;
                sendMediaKey(kc);
            }
            handler.postDelayed(() -> updateTick(false), 260L);
        });
        t.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        return t;
    }

    // -------------------------------------------------------------
    // SCREEN 03: APP DRAWER
    // -------------------------------------------------------------
    private View buildDrawerScreen() {
        ThemeSpec th = theme();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(24), dp(12), dp(24), dp(12));
        outer.addView(makeTopBar("HOME", v -> renderScreen(SCR_HOME)));

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(0, dp(6), 0, dp(10));

        drawerSearchEt = new EditText(this);
        drawerSearchEt.setHint("Search apps...");
        drawerSearchEt.setText(drawerQuery);
        drawerSearchEt.setHintTextColor(th.textMuted);
        drawerSearchEt.setTextColor(th.textMain);
        drawerSearchEt.setTypeface(bodyType(false));
        drawerSearchEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        drawerSearchEt.setSingleLine(true);
        drawerSearchEt.setPadding(dp(14), dp(9), dp(14), dp(9));
        drawerSearchEt.setBackground(roundCard(14, cardBgColor(), borderColor()));
        drawerSearchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { drawerQuery = s.toString(); fillDrawerGrid(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchRow.addView(drawerSearchEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchRow.addView(gapW(8));

        for (String c : new String[]{"ALL", "PINNED", "MY APPS", "SYSTEM"}) {
            boolean act = c.equals(drawerCategory);
            TextView pill = tv(c, 9.5f, act ? 0xFF101318 : th.textMuted, true, false);
            pill.setPadding(dp(11), dp(8), dp(11), dp(8));
            pill.setBackground(roundCard(999, act ? th.accent : cardBgColor(), act ? th.accent : borderColor()));
            pill.setOnClickListener(v -> { drawerCategory = c; renderScreen(SCR_DRAWER); });
            searchRow.addView(pill);
            searchRow.addView(gapW(5));
        }
        outer.addView(searchRow);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        drawerGridHost = new LinearLayout(this);
        drawerGridHost.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(drawerGridHost);
        outer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        fillDrawerGrid();
        outer.addView(makeFloatingDock());
        return outer;
    }

    private void fillDrawerGrid() {
        if (drawerGridHost == null) return;
        drawerGridHost.removeAllViews();
        String q = drawerQuery.trim().toLowerCase(Locale.US);
        List<AppEntry> filtered = new ArrayList<>();
        for (AppEntry app : allApps) {
            if (!q.isEmpty() && !app.label.toLowerCase(Locale.US).contains(q) && !app.pkg.toLowerCase(Locale.US).contains(q)) continue;
            if ("PINNED".equals(drawerCategory) && !pinnedPkgs.contains(app.pkg)) continue;
            if ("MY APPS".equals(drawerCategory) && app.isSystem) continue;
            if ("SYSTEM".equals(drawerCategory) && !app.isSystem) continue;
            filtered.add(app);
        }

        int cols = isLand() ? 5 : 4;
        int rows = (filtered.size() + cols - 1) / cols;
        int idx = 0;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < cols; c++) {
                if (idx < filtered.size()) {
                    final AppEntry app = filtered.get(idx);
                    LinearLayout cell = new LinearLayout(this);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER);
                    cell.setPadding(dp(8), dp(14), dp(8), dp(12));
                    cell.setBackground(appHeroTileBg(20, false));
                    ImageView iv = new ImageView(this);
                    if (app.icon != null) iv.setImageDrawable(app.icon);
                    cell.addView(iv, new LinearLayout.LayoutParams(dp(50), dp(50)));
                    TextView lbl = tv(app.label, 11.5f, theme().textMain, true, false);
                    lbl.setSingleLine(true); lbl.setEllipsize(TextUtils.TruncateAt.END);
                    lbl.setGravity(Gravity.CENTER); lbl.setPadding(0, dp(8), 0, 0);
                    cell.addView(lbl, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    if (pinnedPkgs.contains(app.pkg)) cell.addView(tv("• PINNED", 8, theme().accent, true, false));
                    cell.setOnClickListener(v -> launchApp(app));
                    cell.setOnLongClickListener(v -> { showAppMenu(app); return true; });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    lp.setMargins(dp(6), dp(6), dp(6), dp(6));
                    row.addView(cell, lp);
                } else {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
                    lp.setMargins(dp(6), dp(6), dp(6), dp(6));
                    row.addView(new View(this), lp);
                }
                idx++;
            }
            drawerGridHost.addView(row);
        }
    }

    // -------------------------------------------------------------
    // SCREEN 04: WORKBENCH // PRESET SWITCHER + PERSONALIZATION
    // -------------------------------------------------------------
    private View buildWorkbenchScreen() {
        ThemeSpec th = theme();
        boolean land = isLand();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(land ? 22 : 16), dp(12), dp(land ? 22 : 16), dp(12));
        outer.addView(makeTopBar("DONE", v -> renderScreen(SCR_HOME)));

        TextView hdr = tv("LAUNCHER WORKBENCH  //  PERSONALIZATION", 12, th.textMain, true, false);
        hdr.setLetterSpacing(0.11f);
        hdr.setPadding(dp(4), dp(4), 0, dp(10));
        outer.addView(hdr);

        View sidebar = buildWbSidebar(land);
        View centerPane = buildWbCenterPane(land);
        View rightThemePanel = buildWbThemePanel();

        ScrollView wrapScroll = new ScrollView(this);
        wrapScroll.setVerticalScrollBarEnabled(false);

        if (land) {
            LinearLayout panes = new LinearLayout(this);
            panes.setOrientation(LinearLayout.HORIZONTAL);
            panes.addView(sidebar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.19f));
            panes.addView(gapW(12));
            panes.addView(centerPane, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.50f));
            panes.addView(gapW(12));
            panes.addView(rightThemePanel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.31f));
            wrapScroll.addView(panes);
        } else {
            LinearLayout stack = new LinearLayout(this);
            stack.setOrientation(LinearLayout.VERTICAL);
            stack.addView(sidebar);
            stack.addView(gapH(12));
            stack.addView(centerPane);
            stack.addView(gapH(12));
            stack.addView(rightThemePanel);
            wrapScroll.addView(stack);
        }
        outer.addView(wrapScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(makeFloatingDock());
        return outer;
    }

    private View buildWbSidebar(boolean land) {
        ThemeSpec th = theme();
        if (wbTab < 0 || wbTab > WB_GESTURES) wbTab = WB_LAYOUT;
        String[] labels = {"LAYOUT", "THEMES", "WIDGETS", "DOCK & APPS", "GESTURES"};
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(land ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        nav.setPadding(dp(land ? 8 : 6), dp(land ? 10 : 6), dp(land ? 8 : 6), dp(land ? 10 : 6));
        nav.setBackground(roundCard(18, cardBgColor(), borderColor()));

        for (int i = 0; i < labels.length; i++) {
            final int ti = i;
            boolean act = wbTab == i;
            TextView b = tv(labels[i], land ? 10 : 9, act ? th.accent : th.textMuted, true, false);
            b.setLetterSpacing(0.06f);
            b.setGravity(land ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER);
            b.setSingleLine(true);
            b.setPadding(dp(land ? 12 : 6), dp(10), dp(land ? 10 : 6), dp(10));
            b.setBackground(roundCard(12, act ? th.accentSoft : 0x00000000, act ? accentBorderColor() : 0x00000000));
            b.setOnClickListener(v -> { wbTab = ti; renderScreen(SCR_WORKBENCH); });
            if (land) {
                nav.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                if (i < labels.length - 1) nav.addView(gapH(4));
            } else {
                nav.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
        }
        return nav;
    }

    private View buildWbCenterPane(boolean land) {
        ThemeSpec th = theme();
        if (wbTab < 0 || wbTab > WB_GESTURES) wbTab = WB_LAYOUT;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(14), dp(14), dp(14));
        box.setBackground(roundCard(18, cardBgColor(), borderColor()));

        if (wbTab == WB_LAYOUT) {
            box.addView(tv("HORIZONTAL (LANDSCAPE) PRESETS", 9.5f, th.textMuted, true, false));
            box.addView(gapH(6));

            for (int i = 0; i < LAND_PRESET_NAMES.length; i++) {
                final int pi = i;
                boolean act = layoutPreset == i;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                row.setBackground(roundCard(12, act ? th.accentSoft : 0x1AFFFFFF, act ? th.accent : borderColor()));

                LinearLayout tx = new LinearLayout(this);
                tx.setOrientation(LinearLayout.VERTICAL);
                tx.addView(tv(LAND_PRESET_NAMES[i], 11.5f, act ? th.accent : th.textMain, true, false));
                tx.addView(tv(LAND_PRESET_DESCS[i], 9f, th.textMuted, false, false));
                row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (act) {
                    TextView b = tv("ACTIVE", 8.5f, 0xFF0E1116, true, false);
                    b.setPadding(dp(7), dp(3), dp(7), dp(3));
                    b.setBackground(roundCard(99, th.accent, 0x00000000));
                    row.addView(b);
                }
                row.setOnClickListener(v -> { applyPresetDefaults(pi); renderScreen(SCR_WORKBENCH); });
                box.addView(row);
                box.addView(gapH(5));
            }

            box.addView(gapH(8));
            box.addView(tv("VERTICAL (PORTRAIT) PRESETS", 9.5f, th.textMuted, true, false));
            box.addView(gapH(6));

            for (int i = 0; i < PORT_PRESET_NAMES.length; i++) {
                final int pi = i;
                boolean act = portPreset == i;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                row.setBackground(roundCard(12, act ? th.accentSoft : 0x1AFFFFFF, act ? th.accent : borderColor()));

                LinearLayout tx = new LinearLayout(this);
                tx.setOrientation(LinearLayout.VERTICAL);
                tx.addView(tv(PORT_PRESET_NAMES[i], 11.5f, act ? th.accent : th.textMain, true, false));
                tx.addView(tv(PORT_PRESET_DESCS[i], 9f, th.textMuted, false, false));
                row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (act) {
                    TextView b = tv("ACTIVE", 8.5f, 0xFF0E1116, true, false);
                    b.setPadding(dp(7), dp(3), dp(7), dp(3));
                    b.setBackground(roundCard(99, th.accent, 0x00000000));
                    row.addView(b);
                }
                row.setOnClickListener(v -> { portPreset = pi; savePrefs(); renderScreen(SCR_WORKBENCH); });
                box.addView(row);
                box.addView(gapH(5));
            }

            box.addView(gapH(8));
            box.addView(tv("LANDSCAPE COLUMNS", 9.5f, th.textMuted, true, false));
            box.addView(gapH(5));
            LinearLayout cRow = new LinearLayout(this);
            for (int col : new int[]{2, 3, 4, 5}) {
                boolean act = gridColsPref == col;
                TextView b = tv(col + " Cols", 10.5f, act ? 0xFF0E1116 : th.textMain, true, false);
                b.setGravity(Gravity.CENTER); b.setPadding(dp(4), dp(8), dp(4), dp(8));
                b.setBackground(roundCard(12, act ? th.accent : 0x20FFFFFF, act ? th.accent : borderColor()));
                final int cv = col;
                b.setOnClickListener(v -> { gridColsPref = cv; savePrefs(); renderScreen(SCR_WORKBENCH); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.rightMargin = col < 5 ? dp(6) : 0;
                cRow.addView(b, lp);
            }
            box.addView(cRow);

            box.addView(gapH(8));
            box.addView(tv("PORTRAIT COLUMNS", 9.5f, th.textMuted, true, false));
            box.addView(gapH(5));
            LinearLayout pColRow = new LinearLayout(this);
            for (int col : new int[]{2, 3, 4}) {
                boolean act = portColsPref == col;
                TextView b = tv(col + " Cols", 10.5f, act ? 0xFF0E1116 : th.textMain, true, false);
                b.setGravity(Gravity.CENTER); b.setPadding(dp(4), dp(8), dp(4), dp(8));
                b.setBackground(roundCard(12, act ? th.accent : 0x20FFFFFF, act ? th.accent : borderColor()));
                final int cv = col;
                b.setOnClickListener(v -> { portColsPref = cv; savePrefs(); renderScreen(SCR_WORKBENCH); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.rightMargin = col < 4 ? dp(6) : 0;
                pColRow.addView(b, lp);
            }
            box.addView(pColRow);

            box.addView(gapH(10));
            LinearLayout tRow = new LinearLayout(this);
            tRow.addView(actionRowBtn("Tile BG: " + (showTileBg ? "ON" : "OFF"), v -> {
                showTileBg = !showTileBg; savePrefs(); renderScreen(SCR_WORKBENCH);
            }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tRow.addView(gapW(8));
            tRow.addView(actionRowBtn("Labels: " + (showLabelsW ? "ON" : "OFF"), v -> {
                showLabelsW = !showLabelsW; savePrefs(); renderScreen(SCR_WORKBENCH);
            }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            box.addView(tRow);
        } else if (wbTab == WB_WIDGETS) {
            box.addView(tv("MODULES & VISUALS  (TAP TO TOGGLE)", 9.5f, th.textMuted, true, false));
            box.addView(gapH(10));
            int[] kinds = {
                    CyberJazzWidgets.WidgetPreviewView.KIND_CLOCK,
                    CyberJazzWidgets.WidgetPreviewView.KIND_CONTROLS,
                    CyberJazzWidgets.WidgetPreviewView.KIND_PLAYER,
                    CyberJazzWidgets.WidgetPreviewView.KIND_GRID,
                    CyberJazzWidgets.WidgetPreviewView.KIND_AGENDA,
                    CyberJazzWidgets.WidgetPreviewView.KIND_STATUS
            };
            String[] names = {"Header Clock", "Cooking Timer", "Spotify Player", "Apps Grid", "Today Note", "Wi-Fi & Bat"};
            String[] dims = {"12-Hour", "Start / −5 / +5", "Syncs w/ Preset", "Hero Tiles", "Editable", "Status Pill"};
            boolean[] states = {showClockW, showTimerW, showPlayerW, showGridW, showNoteW, showStatusW};

            int cols = land ? 3 : 2;
            int rows = (names.length + cols - 1) / cols;
            int idx = 0;
            for (int r = 0; r < rows; r++) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                for (int c = 0; c < cols; c++) {
                    if (idx < names.length) {
                        final int wi = idx;
                        final boolean on = states[wi];
                        LinearLayout card = new LinearLayout(this);
                        card.setOrientation(LinearLayout.VERTICAL);
                        card.setPadding(dp(8), dp(8), dp(8), dp(10));
                        card.setBackground(roundCard(14, on ? th.accentSoft : 0x18FFFFFF, on ? accentBorderColor() : borderColor()));

                        CyberJazzWidgets.WidgetPreviewView pv = new CyberJazzWidgets.WidgetPreviewView(this, kinds[wi]);
                        pv.setStyle(th.accent, th.textMain, on);
                        card.addView(pv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(land ? 72 : 76)));

                        LinearLayout lr = new LinearLayout(this);
                        lr.setOrientation(LinearLayout.HORIZONTAL);
                        lr.setGravity(Gravity.CENTER_VERTICAL);
                        lr.setPadding(dp(2), dp(6), dp(2), 0);
                        LinearLayout tx = new LinearLayout(this);
                        tx.setOrientation(LinearLayout.VERTICAL);
                        tx.addView(tv(names[wi], 10.5f, on ? th.textMain : th.textMuted, true, false));
                        tx.addView(tv(dims[wi], 8.5f, th.textMuted, false, false));
                        lr.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        TextView badge = tv(on ? "ON" : "OFF", 8.5f, on ? 0xFF0E1116 : th.textMuted, true, false);
                        badge.setPadding(dp(6), dp(2), dp(6), dp(2));
                        badge.setBackground(roundCard(99, on ? th.accent : 0x22FFFFFF, 0x00000000));
                        lr.addView(badge);
                        card.addView(lr);

                        card.setOnClickListener(v -> toggleWidget(wi));
                        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        clp.setMargins(dp(4), dp(4), dp(4), dp(4));
                        row.addView(card, clp);
                    }
                    idx++;
                }
                box.addView(row);
            }
        } else if (wbTab == WB_THEMES) {
            box.addView(tv("DYNAMIC COLOR & AMBIENCE", 9.5f, th.textMuted, true, false));
            box.addView(gapH(10));
            box.addView(actionRowBtn("Album-Tinted Backdrop: " + (dynamicSongBg ? "ON" : "OFF"), v -> {
                dynamicSongBg = !dynamicSongBg; savePrefs(); renderScreen(SCR_WORKBENCH);
            }));
            box.addView(gapH(8));
            box.addView(actionRowBtn("Tile Rim Glow: " + (showTileGlow ? "ON" : "OFF"), v -> {
                showTileGlow = !showTileGlow; savePrefs(); renderScreen(SCR_WORKBENCH);
            }));
            box.addView(gapH(12));
            box.addView(actionRowBtn("Preview Full-Screen Player ♫", v -> renderScreen(SCR_NOW_PLAYING)));
        } else if (wbTab == WB_DOCK) {
            box.addView(tv("IDENTITY & PINNED APPS", 9.5f, th.textMuted, true, false));
            box.addView(gapH(10));
            box.addView(actionRowBtn("Lamp Control Widget: " + (showLampW ? "ON" : "OFF"), v -> {
                showLampW = !showLampW; savePrefs(); renderScreen(SCR_WORKBENCH);
            }));
            box.addView(gapH(8));
            box.addView(actionRowBtn("Display Name: " + userName, v -> editNameDialog()));
            box.addView(gapH(8));
            box.addView(actionRowBtn("Edit Today Note", v -> editNoteDialog()));
            box.addView(gapH(8));
            box.addView(actionRowBtn("Pin All My Apps (Spotify, Cook, DreamList, Streakr, MoodRings)", v -> {
                for (String k : new String[]{"com.spotify.music", "com.krish.cook_tonight", "com.krishmehta21.dreamlist", "com.example.habit_aod", "com.moodrings.app", "com.android.settings"}) {
                    if (findApp(k) != null) pinnedPkgs.add(k);
                }
                savePrefs();
                Toast.makeText(this, "Pinned your apps!", Toast.LENGTH_SHORT).show();
            }));
            box.addView(gapH(8));
            LinearLayout qRow = new LinearLayout(this);
            qRow.addView(actionRowBtn("Reset Default Pins", v -> {
                pinnedPkgs = defaultPinned(); dockPkgs = defaultDock(); savePrefs();
                Toast.makeText(this, "Pins reset", Toast.LENGTH_SHORT).show();
            }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            qRow.addView(gapW(8));
            qRow.addView(actionRowBtn("System Settings", v -> openIntent(new Intent(Settings.ACTION_SETTINGS))),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            box.addView(qRow);
        } else {
            box.addView(tv("GESTURES & SHORTCUTS", 9.5f, th.textMuted, true, false));
            box.addView(gapH(10));
            String[] gRows = {
                    "Edge Swipe Left / Right  →  System Back",
                    "Tap Clock or Album Art  →  Full-Screen Now Playing",
                    "Tap Today Note Card  →  Edit Note",
                    "Long-Press Any App  →  Pin / Unpin / Add to Dock",
                    "Long-Press Greeting  →  Open Workbench"
            };
            for (String s : gRows) {
                TextView row = tv(s, 11, th.textMain, false, false);
                row.setPadding(dp(12), dp(9), dp(12), dp(9));
                row.setBackground(roundCard(12, 0x1AFFFFFF, borderColor()));
                box.addView(row);
                box.addView(gapH(6));
            }
        }
        return box;
    }

    private void showStandbySettingsOverlay() {
        if (root == null) return;
        if (standbySettingsOverlay != null) {
            root.removeView(standbySettingsOverlay);
            standbySettingsOverlay = null;
        }
        ThemeSpec th = theme();
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0xB8040508);
        scrim.setClickable(true);
        scrim.setOnClickListener(v -> dismissStandbySettingsOverlay());

        int maxW = Math.min(dp(isLand() ? 480 : 380),
                Math.round(getResources().getDisplayMetrics().widthPixels * 0.90f));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(16));
        card.setBackground(roundCard(20, 0xF50C0D12, accentBorderColor()));
        card.setClickable(true);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv("STANDBY SETTINGS", 11f, th.textMain, true, false);
        title.setLetterSpacing(0.10f);
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView doneBtn = tv("DONE", 9.5f, 0xFF0E1116, true, false);
        doneBtn.setPadding(dp(12), dp(5), dp(12), dp(5));
        doneBtn.setBackground(roundCard(99, th.accent, 0x00000000));
        doneBtn.setOnClickListener(v -> dismissStandbySettingsOverlay());
        hdr.addView(doneBtn);
        hdr.addView(gapW(6));

        TextView closeBtn = tv("✕", 11f, th.textMuted, true, false);
        closeBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        closeBtn.setBackground(roundCard(99, 0x22FFFFFF, borderColor()));
        closeBtn.setOnClickListener(v -> dismissStandbySettingsOverlay());
        hdr.addView(closeBtn);

        card.addView(hdr);
        card.addView(gapH(10));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        final LinearLayout dynamicHost = new LinearLayout(this);
        dynamicHost.setOrientation(LinearLayout.VERTICAL);
        populateStandbyControls(dynamicHost);
        content.addView(dynamicHost);

        content.addView(gapH(10));
        content.addView(tv("WI-FI FILE DROP", 9.5f, th.textMuted, true, false));
        content.addView(gapH(6));
        LinearLayout fdCard = new LinearLayout(this);
        fdCard.setOrientation(LinearLayout.VERTICAL);
        fdCard.setPadding(dp(8), dp(8), dp(8), dp(8));
        fdCard.setBackground(roundCard(14, 0x16000000, borderColor()));
        fdCard.addView(WorkbenchFileDropHelper.buildSettingsRow(this, fileDropServer),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(fdCard);

        scroll.addView(content);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                maxW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        clp.setMargins(dp(16), dp(20), dp(16), dp(20));
        scrim.addView(card, clp);

        standbySettingsOverlay = scrim;
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void dismissStandbySettingsOverlay() {
        if (root != null && standbySettingsOverlay != null) {
            root.removeView(standbySettingsOverlay);
        }
        standbySettingsOverlay = null;
        if (currentScreen == SCR_STANDBY) {
            renderScreen(SCR_STANDBY);
        }
    }

    private void populateStandbyControls(final LinearLayout box) {
        box.removeAllViews();
        ThemeSpec th = theme();
        box.addView(tv("CLOCK FACE", 9.5f, th.textMuted, true, false));
        box.addView(gapH(6));
        LinearLayout faceRow = new LinearLayout(this);
        faceRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] faceNames = {"Editorial", "Flip", "Mono", "Analog", "Solar"};
        int[] faceIds = {
                StandbyHub.FACE_EDITORIAL,
                StandbyHub.FACE_FLIP,
                StandbyHub.FACE_MONO,
                StandbyHub.FACE_ANALOG,
                StandbyHub.FACE_SOLAR
        };
        for (int i = 0; i < faceIds.length; i++) {
            final int fi = faceIds[i];
            boolean act = sbClockFace == fi;
            TextView chip = tv(faceNames[i], 9.5f, act ? 0xFF0E1116 : th.textMain, true, false);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(dp(4), dp(9), dp(4), dp(9));
            chip.setBackground(roundCard(12, act ? th.accent : 0x20FFFFFF, act ? th.accent : borderColor()));
            chip.setOnClickListener(v -> {
                sbClockFace = fi;
                saveStandbyPrefs();
                if (currentScreen == SCR_STANDBY) renderScreen(SCR_STANDBY);
                populateStandbyControls(box);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < faceIds.length - 1) lp.rightMargin = dp(4);
            faceRow.addView(chip, lp);
        }
        box.addView(faceRow);

        box.addView(gapH(12));
        box.addView(tv("DISPLAY & TRIGGERS", 9.5f, th.textMuted, true, false));
        box.addView(gapH(6));
        box.addView(makeStandbyToggleRow("Night Red Tint", "Warm red dim across Standby & Home dock", sbNightRed, v -> {
            sbNightRed = !sbNightRed;
            saveStandbyPrefs();
            updateNightRedOverlay();
            if (currentScreen == SCR_STANDBY) renderScreen(SCR_STANDBY);
            populateStandbyControls(box);
        }));
        box.addView(gapH(6));
        box.addView(makeStandbyToggleRow("Duo Widgets Page", "Clock, battery, RAM & focus timer", sbDuo, v -> {
            sbDuo = !sbDuo;
            saveStandbyPrefs();
            if (currentScreen == SCR_STANDBY) renderScreen(SCR_STANDBY);
            populateStandbyControls(box);
        }));
        box.addView(gapH(6));
        box.addView(makeStandbyToggleRow("Photo Frame Page", "Cycles photos from HearthFrame folder", sbPhoto, v -> {
            sbPhoto = !sbPhoto;
            saveStandbyPrefs();
            if (currentScreen == SCR_STANDBY) renderScreen(SCR_STANDBY);
            populateStandbyControls(box);
        }));
        box.addView(gapH(6));
        box.addView(makeStandbyToggleRow("PC Stats Page", "Live CPU, RAM & GPU telemetry over Wi-Fi", sbPc, v -> {
            sbPc = !sbPc;
            saveStandbyPrefs();
            if (currentScreen == SCR_STANDBY) renderScreen(SCR_STANDBY);
            populateStandbyControls(box);
        }));
        box.addView(gapH(6));
        box.addView(makeStandbyToggleRow("Auto-Open on Charge", "Gently opens Standby when plugged in", sbAutoCharge, v -> {
            sbAutoCharge = !sbAutoCharge;
            saveStandbyPrefs();
            populateStandbyControls(box);
        }));
        box.addView(gapH(6));
        box.addView(makeStandbyToggleRow("Auto-Open in Landscape", "Gently opens Standby when rotated wide", sbAutoLand, v -> {
            sbAutoLand = !sbAutoLand;
            saveStandbyPrefs();
            populateStandbyControls(box);
        }));
    }

    private LinearLayout makeStandbyToggleRow(String title, String sub, boolean on, View.OnClickListener click) {
        ThemeSpec th = theme();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(9), dp(12), dp(9));
        row.setBackground(roundCard(12, on ? th.accentSoft : 0x1AFFFFFF, on ? th.accent : borderColor()));

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(tv(title, 11f, on ? th.textMain : th.textMuted, true, false));
        tx.addView(tv(sub, 8.5f, th.textMuted, false, false));
        row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = tv(on ? "ON" : "OFF", 8.5f, on ? 0xFF0E1116 : th.textMuted, true, false);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        badge.setBackground(roundCard(99, on ? th.accent : 0x22FFFFFF, 0x00000000));
        row.addView(badge);

        row.setOnClickListener(click);
        return row;
    }

    private void toggleWidget(int wi) {
        if (wi == 0) showClockW = !showClockW;
        else if (wi == 1) showTimerW = !showTimerW;
        else if (wi == 2) showPlayerW = !showPlayerW;
        else if (wi == 3) showGridW = !showGridW;
        else if (wi == 4) showNoteW = !showNoteW;
        else if (wi == 5) showStatusW = !showStatusW;
        savePrefs();
        renderScreen(SCR_WORKBENCH);
    }

    private View buildWbThemePanel() {
        ThemeSpec th = theme();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(14), dp(14), dp(14));
        panel.setBackground(roundCard(18, cardBgColor(), borderColor()));

        panel.addView(tv("THEME SELECTOR", 9.5f, th.textMuted, true, false));
        panel.addView(gapH(8));

        for (int i = 0; i < THEMES.length; i++) {
            final int idx = i;
            ThemeSpec ts = THEMES[i];
            boolean sel = i == themeIdx;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(9), dp(10), dp(9));
            row.setBackground(roundCard(12, sel ? ts.accentSoft : 0x1AFFFFFF, sel ? ts.accent : borderColor()));
            View sw = new View(this);
            sw.setBackground(roundCard(6, ts.accent, 0x00000000));
            row.addView(sw, new LinearLayout.LayoutParams(dp(20), dp(20)));
            row.addView(gapW(10));
            LinearLayout tx = new LinearLayout(this);
            tx.setOrientation(LinearLayout.VERTICAL);
            tx.addView(tv(ts.name, 11.5f, sel ? ts.accent : th.textMain, true, false));
            TextView sub = tv(ts.sub, 9, th.textMuted, false, false);
            sub.setSingleLine(true); sub.setEllipsize(TextUtils.TruncateAt.END);
            tx.addView(sub);
            row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> { themeIdx = idx; savePrefs(); buildRoot(); renderScreen(SCR_WORKBENCH); });
            panel.addView(row);
            panel.addView(gapH(6));
        }

        panel.addView(gapH(6));
        addTuningSlider(panel, "Tile Opacity", cardOpacity, 25, 96, v -> { cardOpacity = v; savePrefs(); renderScreen(SCR_WORKBENCH); });
        addTuningSlider(panel, "Warmth / Haze", warmthPct, 0, 100, v -> { warmthPct = v; savePrefs(); buildRoot(); renderScreen(SCR_WORKBENCH); });
        addTuningSlider(panel, "Accent Glow", glowPct, 0, 100, v -> { glowPct = v; savePrefs(); buildRoot(); renderScreen(SCR_WORKBENCH); });

        panel.addView(gapH(6));
        panel.addView(tv("FONT", 9.5f, th.textMuted, true, false));
        panel.addView(gapH(5));
        LinearLayout fRow = new LinearLayout(this);
        String[] fNames = {"Editorial Serif", "Modern Sans", "Mono"};
        for (int i = 0; i < 3; i++) {
            final int fi = i;
            boolean act = fontMode == i;
            TextView fb = tv(fNames[i], 9.5f, act ? 0xFF101318 : th.textMain, true, false);
            fb.setGravity(Gravity.CENTER); fb.setSingleLine(true);
            fb.setPadding(dp(4), dp(8), dp(4), dp(8));
            fb.setBackground(roundCard(10, act ? th.accent : 0x20FFFFFF, act ? th.accent : borderColor()));
            fb.setOnClickListener(v -> { fontMode = fi; savePrefs(); renderScreen(SCR_WORKBENCH); });
            fRow.addView(fb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (i < 2) fRow.addView(gapW(5));
        }
        panel.addView(fRow);
        return panel;
    }

    private interface IntConsumer { void accept(int v); }

    private void addTuningSlider(LinearLayout parent, String label, int val, int min, int max, IntConsumer onDone) {
        TextView lbl = tv(label + ": " + val + "%", 10, theme().textMain, true, false);
        parent.addView(lbl);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, val - min)));
        styleSleekSeekBar(sb, theme().accent, 0x33FFFFFF, 11);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { lbl.setText(label + ": " + (min + p) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { onDone.accept(min + s.getProgress()); }
        });
        parent.addView(sb);
        parent.addView(gapH(4));
    }

    // -------------------------------------------------------------
    // TICK & 30-SECOND THROTTLED SYSTEM TELEMETRY
    // -------------------------------------------------------------
    private void updateTick(boolean forceSys) {
        if (musicSyncPaused) {
            if (musicStateTv != null) {
                musicStateTv.setText("SNOOZED");
                musicStateTv.setTextColor(theme().accent);
            }
            if (musicTitleTv != null) musicTitleTv.setText("Widget Paused");
            if (musicSubTv != null) musicSubTv.setText("Speaker keeps playing · Tap ▶ to resume");
            if (coverView != null) {
                coverView.setArt(null, theme().accent);
                coverView.setPlaying(false);
            }
            if (playerWave != null) playerWave.setAccent(theme().accent, false);
            return;
        }
        MediaBridgeService.TrackInfo tr = MediaBridgeService.query(this);
        boolean playing = tr.hasSession ? tr.isPlaying : (audioManager != null && audioManager.isMusicActive());

        applyBackdropForTrack(tr);
        applyMusicCardGradient(tr, playing);

        int waveAccent = (dynamicSongBg && tr.domAccent != 0 && playing) ? tr.domAccent : theme().accent;
        if (coverView != null) {
            coverView.setArt(tr.art, tr.domAccent != 0 ? tr.domAccent : theme().accent);
            coverView.setPlaying(playing);
        }
        if (playerWave != null) {
            playerWave.setAccent(waveAccent, playing);
            if (playing) playerWave.stepPulse();
        }

        boolean isSpotify = "com.spotify.music".equals(tr.pkg);
        if (musicStateTv != null) {
            if (tr.hasSession && playing) {
                musicStateTv.setText(isSpotify ? "●  SPOTIFY" : "●  PLAYING");
                musicStateTv.setTextColor(0xFF1ED760);
            } else if (tr.hasSession && !tr.title.isEmpty()) {
                musicStateTv.setText("❚❚  PAUSED");
                musicStateTv.setTextColor(0xB3FFFFFF);
            } else {
                musicStateTv.setText(isSpotify ? "SPOTIFY · STANDBY" : "STANDBY");
                musicStateTv.setTextColor(theme().accent);
            }
        }
        String cleanTitle = tr.title != null ? tr.title.trim() : "";
        String cleanArtist = tr.artist != null ? tr.artist.trim() : "";
        String cleanAlbum = tr.album != null ? tr.album.trim() : "";
        if (musicTitleTv != null) musicTitleTv.setText(!cleanTitle.isEmpty() ? cleanTitle : "Nothing Playing");
        if (musicSubTv != null) {
            if (currentScreen == SCR_NOW_PLAYING) {
                musicSubTv.setText(!cleanArtist.isEmpty() ? cleanArtist : "Play any track on Spotify");
            } else {
                if (!cleanArtist.isEmpty()) musicSubTv.setText(cleanAlbum.isEmpty() ? cleanArtist : cleanArtist + " · " + cleanAlbum);
                else musicSubTv.setText("Tap cover for full-screen player");
            }
        }
        if (musicAlbumTv != null) {
            musicAlbumTv.setText(cleanAlbum);
            musicAlbumTv.setVisibility(cleanAlbum.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (playPauseBtn != null) playPauseBtn.setText(playing ? "❚❚" : "▶");

        lastDurationMs = tr.durationMs;
        if (!isScrubbing && trackSeek != null) {
            if (tr.durationMs > 0) {
                trackSeek.setEnabled(true);
                trackSeek.setProgress((int) Math.min(1000L, (tr.positionMs * 1000L) / tr.durationMs));
                if (trackPosTv != null) trackPosTv.setText(formatShortTime(tr.positionMs / 1000L));
                if (trackDurTv != null) trackDurTv.setText(formatShortTime(tr.durationMs / 1000L));
            } else {
                trackSeek.setEnabled(false);
                trackSeek.setProgress(0);
                if (trackPosTv != null) trackPosTv.setText("0:00");
                if (trackDurTv != null) trackDurTv.setText("--:--");
            }
        }

        if (lyricsLineTv != null) {
            if (!cleanTitle.isEmpty()) {
                LyricsBridge.ensureLoaded(cleanTitle, cleanArtist, k -> handler.post(() -> {
                    if (isVisible && lyricsLineTv != null) updateTick(false);
                }));
                LyricsBridge.Result lr = LyricsBridge.getCached(cleanTitle, cleanArtist);
                String line = LyricsBridge.lineAt(lr, tr.positionMs);
                if (!line.isEmpty()) {
                    lyricsLineTv.setText("“" + line + "”");
                    lyricsLineTv.setTextColor(playing ? (0xFF000000 | (blend(tr.domAccent != 0 ? tr.domAccent : theme().accent, 0xFFFFFFFF, 0.55f) & 0x00FFFFFF)) : 0xB3FFFFFF);
                    lyricsLineTv.setVisibility(View.VISIBLE);
                } else {
                    lyricsLineTv.setVisibility(View.GONE);
                }
            } else {
                lyricsLineTv.setVisibility(View.GONE);
            }
        }

        Date now = new Date();
        if (headerClockTv != null) headerClockTv.setText(fmtHNum.format(now));
        if (headerAmPmTv != null) headerAmPmTv.setText(fmtAmPm.format(now));
        if (classicDateTv != null) classicDateTv.setText(fmtFullDate.format(now).toUpperCase(Locale.US));
        if (classicStatusWave != null) classicStatusWave.setAccent(theme().accent, true);
        if (npClockTv != null) npClockTv.setText(fmtHM.format(now) + "  ·  " + (cChg ? "⚡ " : "") + cBatPct + "%");
        refreshTimerUi();

        long nowMs = SystemClock.elapsedRealtime();
        if (forceSys || lastSysPollMs == 0L || (nowMs - lastSysPollMs) >= 30_000L) {
            lastSysPollMs = nowMs;
            pollSystemStats();
        }
    }

    /** Paints the entire Home music card with a frosted blurred album cover + 3-stop gradient + glowing rim. */
    private void applyMusicCardGradient(MediaBridgeService.TrackInfo tr, boolean playing) {
        if (activeMusicCard == null) return;
        boolean hasSong = dynamicSongBg && tr != null && (tr.domColor != 0 || tr.domAccent != 0);
        boolean hasArt = hasSong && tr.art != null && !tr.art.isRecycled();
        int dom = hasSong ? (tr.domColor != 0 ? tr.domColor : theme().accent) : 0;
        int acc = hasSong ? (tr.domAccent != 0 ? tr.domAccent : theme().accent) : theme().accent;
        String artKey = hasArt ? tr.trackKey : "noart";
        String key = themeIdx + "|" + cardOpacity + "|" + glowPct + "|" + activeMusicRadiusDp + "|" + hasSong + "|" + dom + "|" + acc + "|" + playing + "|" + artKey;
        if (key.equals(lastMusicCardKey)) return;
        lastMusicCardKey = key;

        ThemeSpec th = theme();
        int rimA = Math.min(245, Math.round(92 + glowPct * 1.35f));
        int stroke = hasSong ? ((rimA << 24) | (acc & 0x00FFFFFF)) : accentBorderColor();

        if (hasArt) {
            try {
                // Multi-step downsample -> buttery frosted cover backdrop (zero runtime blur shader!)
                int bw = 64, bh = 48;
                android.graphics.Bitmap s1 = android.graphics.Bitmap.createScaledBitmap(tr.art, 20, 16, true);
                android.graphics.Bitmap s2 = android.graphics.Bitmap.createScaledBitmap(s1, 8, 6, true);
                android.graphics.Bitmap s3 = android.graphics.Bitmap.createScaledBitmap(s2, bw, bh, true);
                s1.recycle();
                s2.recycle();
                if (cachedFrostedCardBmp == null || cachedFrostedCardBmp.isRecycled() || cachedFrostedCardBmp.getWidth() != bw) {
                    cachedFrostedCardBmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888);
                }
                android.graphics.Canvas c = new android.graphics.Canvas(cachedFrostedCardBmp);
                android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
                c.drawBitmap(s3, null, new android.graphics.Rect(0, 0, bw, bh), p);
                s3.recycle();
                // Moody frosted scrim + top-left color-matched radial bloom for legibility
                p.setShader(new android.graphics.RadialGradient(bw * 0.25f, bh * 0.20f, bw * 0.85f,
                        (acc & 0x00FFFFFF) | (playing ? 0x62000000 : 0x38000000), 0x00000000, android.graphics.Shader.TileMode.CLAMP));
                c.drawRect(0, 0, bw, bh, p);
                p.setShader(new android.graphics.LinearGradient(0, 0, bw, bh,
                        new int[]{playing ? 0x5506080C : 0x8806080C, 0x9906080C, 0xCC04060A},
                        new float[]{0f, 0.55f, 1f}, android.graphics.Shader.TileMode.CLAMP));
                c.drawRect(0, 0, bw, bh, p);
                p.setShader(null);

                android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(getResources(), cachedFrostedCardBmp);
                bd.setGravity(Gravity.FILL);
                GradientDrawable rim = new GradientDrawable();
                rim.setShape(GradientDrawable.RECTANGLE);
                rim.setCornerRadius(dp(activeMusicRadiusDp));
                rim.setColor(0x00000000);
                rim.setStroke(dp(1), stroke);

                final float rad = dp(activeMusicRadiusDp);
                activeMusicCard.setClipToOutline(true);
                activeMusicCard.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override public void getOutline(View v, android.graphics.Outline o) {
                        o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad);
                    }
                });
                android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(new Drawable[]{bd, rim});
                activeMusicCard.setBackground(layers);
            } catch (Exception ignored) {}
        } else {
            int topCol, midCol, botCol;
            if (hasSong) {
                int aTop = Math.max(0x48, Math.min(0xE8, Math.round((playing ? 0.78f : 0.60f) * 255f)));
                int aMid = Math.max(0x70, Math.min(0xEE, Math.round(cardOpacity * 2.4f)));
                int aBot = Math.max(0xAA, Math.min(0xF6, Math.round((cardOpacity + 16) * 2.55f)));
                topCol = (aTop << 24) | (blend(dom, acc, playing ? 0.55f : 0.30f) & 0x00FFFFFF);
                midCol = (aMid << 24) | (blend(th.cardRgb, dom, playing ? 0.52f : 0.34f) & 0x00FFFFFF);
                botCol = (aBot << 24) | (blend(th.bg, dom, 0.24f) & 0x00FFFFFF);
            } else {
                topCol = (Math.round(Math.min(92, cardOpacity + 10) * 2.55f) << 24) | (th.accentSoft & 0x00FFFFFF);
                midCol = cardBgColor();
                botCol = (Math.round(Math.min(96, cardOpacity + 14) * 2.55f) << 24) | (th.bg & 0x00FFFFFF);
            }
            GradientDrawable g = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{topCol, midCol, botCol});
            g.setCornerRadius(dp(activeMusicRadiusDp));
            g.setStroke(dp(1), stroke);
            activeMusicCard.setClipToOutline(false);
            activeMusicCard.setBackground(g);
        }

        if (playPauseBtn != null && currentScreen == SCR_HOME) {
            int btnCol = hasSong && playing ? blend(acc, 0xFFF7F4EF, 0.22f) : th.accent;
            playPauseBtn.setBackground(roundCard(999, btnCol, 0x55FFFFFF));
        }
        if (trackSeek != null && currentScreen == SCR_HOME) {
            styleSleekSeekBar(trackSeek, hasSong && playing ? blend(acc, 0xFFFFFFFF, 0.35f) : th.accent, 0x33FFFFFF, 9);
        }
    }

    private void pollSystemStats() {
        try {
            Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int lvl = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                cChg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
                cBatPct = Math.round(100f * lvl / Math.max(1, sc));
            }
        } catch (Exception ignored) {}

        if (!cChg && lastAutoChg) {
            standbyDismissedSession = false;
        }
        if (sbAutoCharge && cChg && !lastAutoChg && !standbyDismissedSession && currentScreen == SCR_HOME && isVisible) {
            lastAutoChg = cChg;
            renderScreen(SCR_STANDBY);
            return;
        }
        lastAutoChg = cChg;

        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            cWifi = false;
            if (cm != null && Build.VERSION.SDK_INT >= 23) {
                Network n = cm.getActiveNetwork();
                NetworkCapabilities nc = n != null ? cm.getNetworkCapabilities(n) : null;
                cWifi = nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            }
        } catch (Exception ignored) {}

        if (topStatusTv != null) {
            topStatusTv.setText((cWifi ? "Wi-Fi" : "Off") + " · " + (cChg ? "⚡" : "") + cBatPct + "%");
        }
        if (classicStatusMainTv != null) classicStatusMainTv.setText(cBatPct + "%");
        if (classicStatusSubTv != null) classicStatusSubTv.setText((cWifi ? "Wi-Fi Ready" : "Offline") + "\n" + (cChg ? "Charging" : "Battery"));
        if (greetingTv != null) greetingTv.setText(greetingText());
        if (subGreetingTv != null) subGreetingTv.setText(sessionSubtitle());
        if (audioManager != null) {
            int maxV = Math.max(1, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            int curV = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (volKnob != null) volKnob.setState(curV / (float) maxV, Math.round(100f * curV / maxV) + "%");
            if (volSeek != null && !volSeek.isPressed()) volSeek.setProgress(curV);
        }
        if (ramKnob != null || batKnob != null) {
            try {
                android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
                android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                long tot = Math.max(1, mi.totalMem / (1024L * 1024L));
                long avail = mi.availMem / (1024L * 1024L);
                cRamUsed = Math.max(0, tot - avail) / (float) tot;
            } catch (Exception ignored) {}
            if (ramKnob != null) ramKnob.setState(cRamUsed, Math.round(cRamUsed * 100) + "%");
            if (batKnob != null) batKnob.setState(cBatPct / 100f, cBatPct + "%");
        }
    }

    // -------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------
    private TextView tv(String text, float sp, int color, boolean bold, boolean heading) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(heading ? headingType(bold) : bodyType(bold));
        return t;
    }

    private View gapW(int d) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(dp(d), 1)); return v; }
    private View gapH(int d) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(d))); return v; }

    private TextView actionRowBtn(String l, View.OnClickListener c) {
        TextView t = tv(l, 10.5f, theme().textMain, true, false);
        t.setGravity(Gravity.CENTER); t.setPadding(dp(10), dp(10), dp(10), dp(10));
        t.setBackground(roundTileBg(12)); t.setOnClickListener(c);
        return t;
    }

    private void sendMediaKey(int keyCode) {
        try {
            long t = SystemClock.uptimeMillis();
            audioManager.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0));
            audioManager.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0));
        } catch (Exception ignored) {}
    }

    private void attachCoverSwipe(final View cover, final Runnable onTap) {
        final float swipePx = dp(45);
        final float tapSlopPx = dp(18);
        final float flickVel = 250f;
        final float maxDragPx = dp(110);
        final float fadeRangePx = dp(140);
        final float edgeSnapPx = dp(90);
        cover.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private boolean dragging;
            private VelocityTracker vt;

            private void springReset() {
                cover.animate().cancel();
                cover.animate()
                        .translationX(0f)
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(180)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f))
                        .start();
            }

            private void animateTrackSkip(final boolean next) {
                cover.animate().cancel();
                float exitX = next ? -maxDragPx : maxDragPx;
                float enterX = next ? edgeSnapPx : -edgeSnapPx;
                cover.animate()
                        .translationX(exitX)
                        .alpha(0f)
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(140)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .withEndAction(() -> {
                            if (next) MediaBridgeService.skipNext(MainActivity.this);
                            else MediaBridgeService.skipPrev(MainActivity.this);
                            cover.setTranslationX(enterX);
                            cover.setAlpha(0f);
                            cover.setScaleX(0.97f);
                            cover.setScaleY(0.97f);
                            cover.animate()
                                    .translationX(0f)
                                    .alpha(1f)
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(220)
                                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                                    .start();
                            Toast.makeText(MainActivity.this, next ? "Next track" : "Previous track", Toast.LENGTH_SHORT).show();
                            handler.postDelayed(() -> updateTick(false), 260L);
                        })
                        .start();
            }

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        cover.animate().cancel();
                        downX = e.getRawX();
                        downY = e.getRawY();
                        dragging = false;
                        if (vt != null) vt.recycle();
                        vt = VelocityTracker.obtain();
                        vt.addMovement(e);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (vt != null) vt.addMovement(e);
                        float mdx = e.getRawX() - downX;
                        float mdy = e.getRawY() - downY;
                        if (!dragging && Math.abs(mdx) > tapSlopPx * 0.6f && Math.abs(mdx) > Math.abs(mdy) * 1.1f) {
                            dragging = true;
                            if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        if (dragging && !musicSyncPaused) {
                            float tx = Math.max(-maxDragPx, Math.min(maxDragPx, mdx * 0.55f));
                            float progress = Math.min(1f, Math.abs(mdx) / fadeRangePx);
                            float sc = 1f - 0.03f * progress;
                            cover.setTranslationX(tx);
                            cover.setAlpha(1f - 0.55f * progress);
                            cover.setScaleX(sc);
                            cover.setScaleY(sc);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        float vx = 0f;
                        if (vt != null) {
                            vt.addMovement(e);
                            vt.computeCurrentVelocity(1000);
                            vx = vt.getXVelocity();
                            vt.recycle();
                            vt = null;
                        }
                        boolean horiz = Math.abs(dx) > Math.abs(dy) * 1.1f || Math.abs(vx) > flickVel;
                        if (horiz && (dx < -swipePx || vx < -flickVel)) {
                            if (!musicSyncPaused) animateTrackSkip(true);
                            else springReset();
                        } else if (horiz && (dx > swipePx || vx > flickVel)) {
                            if (!musicSyncPaused) animateTrackSkip(false);
                            else springReset();
                        } else {
                            springReset();
                            if (!dragging && Math.abs(dx) < tapSlopPx && Math.abs(dy) < tapSlopPx) {
                                if (onTap != null) onTap.run();
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        if (vt != null) {
                            vt.recycle();
                            vt = null;
                        }
                        springReset();
                        return true;
                }
                return false;
            }
        });
    }

    private void openSpotify() {
        AppEntry sp = findApp("com.spotify.music");
        if (sp != null) launchApp(sp);
        else Toast.makeText(this, "Spotify not installed", Toast.LENGTH_SHORT).show();
    }

    private String greetingText() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return (h < 12 ? "Good morning, " : h < 17 ? "Good afternoon, " : "Good evening, ") + userName + ".";
    }

    private String sessionSubtitle() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String s = h < 5 ? "Late-Night Session" : h < 12 ? "Morning Flow" : h < 17 ? "Focus Session" : "Evening Session";
        return fmtShortDate.format(new Date()) + " · " + s;
    }

    private String formatTimer(long sec) {
        return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L);
    }

    private String formatShortTime(long sec) {
        if (sec < 0) sec = 0;
        return String.format(Locale.US, "%d:%02d", sec / 60L, sec % 60L);
    }

    private void showAppMenu(AppEntry app) {
        boolean isPin = pinnedPkgs.contains(app.pkg);
        boolean isDock = dockPkgs.contains(app.pkg);
        String[] opts = {isPin ? "Remove from Home Grid" : "Pin to Home Grid", isDock ? "Remove from Bottom Dock" : "Add to Bottom Dock", "App Info", "Open App"};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(opts, (d, w) -> {
                    if (w == 0) { if (isPin) pinnedPkgs.remove(app.pkg); else pinnedPkgs.add(app.pkg); savePrefs(); renderScreen(currentScreen); }
                    else if (w == 1) { if (isDock) dockPkgs.remove(app.pkg); else { if (dockPkgs.size() >= 6) dockPkgs.remove(dockPkgs.size() - 1); dockPkgs.add(app.pkg); } savePrefs(); renderScreen(currentScreen); }
                    else if (w == 2) openIntent(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.pkg)));
                    else launchApp(app);
                }).show();
    }

    private void editNameDialog() {
        EditText et = new EditText(this); et.setText(userName); et.setTextColor(theme().textMain);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Your Name").setView(et)
                .setPositiveButton("SAVE", (d, w) -> { String v = et.getText().toString().trim(); if (!v.isEmpty()) userName = v; savePrefs(); renderScreen(currentScreen); })
                .setNegativeButton("CANCEL", null).show();
    }

    private void editNoteDialog() {
        EditText et = new EditText(this); et.setText(focusNote); et.setTextColor(theme().textMain);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Today Note").setView(et)
                .setPositiveButton("SAVE", (d, w) -> { String v = et.getText().toString().trim(); focusNote = v.isEmpty() ? "Tap to add a note" : v; savePrefs(); renderScreen(currentScreen); })
                .setNegativeButton("CANCEL", null).show();
    }

    private void launchApp(AppEntry app) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setComponent(app.cn);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(i);
            overridePendingTransition(0, 0);
        } catch (Exception e) {
            Toast.makeText(this, "Could not open " + app.label, Toast.LENGTH_SHORT).show();
        }
    }

    private void openIntent(Intent i) {
        try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION); startActivity(i); overridePendingTransition(0, 0); }
        catch (Exception ignored) {}
    }
}
