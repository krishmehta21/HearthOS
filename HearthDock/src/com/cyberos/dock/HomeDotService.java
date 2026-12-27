package com.cyberos.dock;

import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Compact global floating bottom dock bar overlay (Home + quick app switcher).
 * Dynamically shows only installed quick apps and wraps in a HorizontalScrollView
 * so it never overflows narrow phone screens.
 * Automatically hides itself whenever Hearth Dock is in the foreground.
 */
public class HomeDotService extends Service {

    private static HomeDotService instance;
    private static boolean dockVisible = true;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final String[][] QUICK_APPS = {
            {"Maps", "com.google.android.apps.maps"},
            {"Spotify", "com.spotify.music"},
            {"Kindle", "com.amazon.kindle"},
            {"Lamp", "com.local.bedsidelamp"},
            {"Ideas", "com.cyberos.ideas"}
    };

    private WindowManager wm;
    private View bar;

    public static void setDockVisible(boolean visible) {
        dockVisible = visible;
        MAIN.post(() -> {
            if (instance != null && instance.bar != null) {
                instance.bar.setVisibility(visible ? View.GONE : View.VISIBLE);
            }
        });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;

        DisplayMetrics dm = getResources().getDisplayMetrics();
        float d = dm.density;
        boolean compact = getResources().getConfiguration().smallestScreenWidthDp < 500;

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        int hPad = Math.round((compact ? 6 : 8) * d);
        int vPad = Math.round((compact ? 4 : 5) * d);
        pill.setPadding(hPad, vPad, hPad, vPad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xDD11141C);
        bg.setCornerRadius(99 * d);
        bg.setStroke(Math.round(1 * d), 0x44FFFFFF);
        pill.setBackground(bg);

        // Home / Back to Hearth Dock (highlighted amber)
        pill.addView(makeChip("\u2302  Dock", 0xFF0E1116, 0xFFE8AD57, d, compact, () -> {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.setPackage(getPackageName());
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(home);
        }));

        addSep(pill, d);

        for (String[] app : QUICK_APPS) {
            final String label = app[0];
            final String pkg = app[1];
            if (isInstalled(pkg)) {
                pill.addView(makeChip(label, 0xFFF5F0E7, 0x00000000, d, compact, () -> launchPkg(pkg)));
            }
        }

        pill.addView(makeChip("\u2699", 0xFFB8C0CE, 0x00000000, d, compact, () -> {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception ignored) {}
        }));

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hsv.addView(pill, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        int maxW = Math.max(Math.round(220 * d), dm.widthPixels - Math.round(24 * d));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.x = 0;
        lp.y = Math.round((compact ? 14 : 10) * d);

        hsv.setVisibility(dockVisible ? View.GONE : View.VISIBLE);
        bar = hsv;
        wm.addView(hsv, lp);
    }

    private boolean isInstalled(String pkg) {
        try {
            return getPackageManager().getLaunchIntentForPackage(pkg) != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    private TextView makeChip(String label, int textColor, int fillColor, float d, boolean compact, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, compact ? 11f : 11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        int hp = Math.round((compact ? 9 : 11) * d);
        int vp = Math.round((compact ? 6 : 7) * d);
        tv.setPadding(hp, vp, hp, vp);
        if (fillColor != 0) {
            GradientDrawable cbg = new GradientDrawable();
            cbg.setColor(fillColor);
            cbg.setCornerRadius(99 * d);
            tv.setBackground(cbg);
        }
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private void addSep(LinearLayout parent, float d) {
        View v = new View(this);
        v.setBackgroundColor(0x28FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(1 * d), Math.round(16 * d));
        lp.leftMargin = Math.round(5 * d);
        lp.rightMargin = Math.round(3 * d);
        parent.addView(v, lp);
    }

    private void launchPkg(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception ignored) {}
        }
    }

    @Override
    public void onDestroy() {
        if (wm != null && bar != null) {
            try { wm.removeView(bar); } catch (Exception ignored) {}
            bar = null;
        }
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
