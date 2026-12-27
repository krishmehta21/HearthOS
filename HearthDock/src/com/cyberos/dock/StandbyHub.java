package com.cyberos.dock;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight StandBy Hub v2 for Hearth Dock.
 * Zero external dependencies, Java 11 / minSdk 26 / targetSdk 33 compatible.
 */
public final class StandbyHub {

    public static final int FACE_EDITORIAL = 0;
    public static final int FACE_FLIP = 1;
    public static final int FACE_MONO = 2;
    public static final int FACE_ANALOG = 3;
    public static final int FACE_SOLAR = 4;

    private static final int FACE_COUNT = 5;
    private static final String[] FACE_NAMES = {
            "Editorial", "Flip", "Mono", "Analog", "Solar"
    };

    private static final String PHOTO_DIR_PATH = "/sdcard/Pictures/HearthFrame";
    private static final long IDLE_REFRESH_MS = 5000L;
    private static final long TIMER_REFRESH_MS = 1000L;
    private static final long FOCUS_LONG_MS = 25L * 60L * 1000L;
    private static final long FOCUS_SHORT_MS = 5L * 60L * 1000L;
    private static final long FOCUS_STEP_MS = 5L * 60L * 1000L;

    private static boolean sHostActive = true;
    private static WeakReference<PcStatsView> sActivePcView = new WeakReference<>(null);

    private StandbyHub() {
    }

    public static void setHostActive(final boolean active) {
        sHostActive = active;
        PcStatsView pc = sActivePcView.get();
        if (pc != null) {
            pc.setHostActive(active);
        }
    }

    public static View buildStandbyView(
            final Context ctx,
            final int clockFace,
            final boolean duoEnabled,
            final boolean photoEnabled,
            final boolean nightRed,
            final Runnable onExit) {
        return buildStandbyView(ctx, clockFace, duoEnabled, photoEnabled, true, nightRed, onExit, null);
    }

    public static View buildStandbyView(
            final Context ctx,
            final int clockFace,
            final boolean duoEnabled,
            final boolean photoEnabled,
            final boolean nightRed,
            final Runnable onExit,
            final Runnable onOpenSettings) {
        return buildStandbyView(ctx, clockFace, duoEnabled, photoEnabled, true, nightRed, onExit, onOpenSettings);
    }

    public static View buildStandbyView(
            final Context ctx,
            final int clockFace,
            final boolean duoEnabled,
            final boolean photoEnabled,
            final boolean pcEnabled,
            final boolean nightRed,
            final Runnable onExit,
            final Runnable onOpenSettings) {

        final Palette p = new Palette(nightRed);
        final DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        final int initW = Math.max(dm.widthPixels, 320);
        final int initH = Math.max(dm.heightPixels, 320);

        final int safeFace = (clockFace >= 0 && clockFace < FACE_COUNT) ? clockFace : FACE_EDITORIAL;
        final State state = new State(ctx, p, initW, initH, safeFace, nightRed);

        final FrameLayout root = new FrameLayout(ctx);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.setBackgroundColor(p.bg);
        root.setKeepScreenOn(true);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int top = insets.getSystemWindowInsetTop();
                int bot = insets.getSystemWindowInsetBottom();
                int left = insets.getSystemWindowInsetLeft();
                int right = insets.getSystemWindowInsetRight();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout dc = insets.getDisplayCutout();
                    if (dc != null) {
                        top = Math.max(top, dc.getSafeInsetTop());
                        bot = Math.max(bot, dc.getSafeInsetBottom());
                        left = Math.max(left, dc.getSafeInsetLeft());
                        right = Math.max(right, dc.getSafeInsetRight());
                    }
                }
                v.setPadding(left, top, right, bot);
                return insets;
            }
        });

        final List<View> pages = new ArrayList<>();
        final List<View> dots = new ArrayList<>();

        // Ultra-responsive horizontal pager with low-threshold drag (12%) & flick (>220 px/s)
        final SwipePager pager = new SwipePager(ctx, initW, state, dots, p);
        pager.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        pager.setHorizontalScrollBarEnabled(false);
        pager.setOverScrollMode(View.OVER_SCROLL_NEVER);
        pager.setFillViewport(false);

        final LinearLayout track = new LinearLayout(ctx);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setLayoutParams(new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Page 1: Fullscreen Clock (always included, supports live face cycling)
        View clockPage = buildClockPage(ctx, p, state, initW, initH);
        pages.add(clockPage);

        // Page 2: Duo Side-by-Side Widgets
        if (duoEnabled) {
            state.duoPageIndex = pages.size();
            View duoPage = buildDuoPage(ctx, p, state, initW, initH);
            pages.add(duoPage);
        }

        // Page 3: Local Photo Frame
        if (photoEnabled) {
            state.photoPageIndex = pages.size();
            View photoPage = buildPhotoPage(ctx, p, state, initW, initH);
            pages.add(photoPage);
        }

        // Page 4: Live PC Telemetry (UDP 47800, active only when visible + attached + host resumed)
        if (pcEnabled) {
            state.pcPageIndex = pages.size();
            PcStatsView pcPage = new PcStatsView(ctx, nightRed);
            pcPage.setHostActive(sHostActive);
            pcPage.setPageSelected(false);
            state.pcStatsView = pcPage;
            sActivePcView = new WeakReference<>(pcPage);
            pages.add(pcPage);
        } else {
            sActivePcView = new WeakReference<>(null);
        }

        pager.setPageCount(pages.size());

        for (View page : pages) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    initW, ViewGroup.LayoutParams.MATCH_PARENT);
            track.addView(page, lp);
        }
        pager.addView(track);
        root.addView(pager);

        // Night red dim overlay (non-clickable)
        if (nightRed) {
            View dimOverlay = new View(ctx);
            dimOverlay.setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            dimOverlay.setBackgroundColor(0x33280000);
            dimOverlay.setClickable(false);
            dimOverlay.setFocusable(false);
            dimOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            root.addView(dimOverlay);
        }

        // Bottom page indicator dots
        final int pageCount = pages.size();
        if (pageCount > 1) {
            LinearLayout dotsRow = new LinearLayout(ctx);
            dotsRow.setOrientation(LinearLayout.HORIZONTAL);
            dotsRow.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams dotsLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            dotsLp.bottomMargin = dp(ctx, 20);
            dotsRow.setLayoutParams(dotsLp);

            for (int i = 0; i < pageCount; i++) {
                final int idx = i;
                View dot = new View(ctx);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        dp(ctx, 8), dp(ctx, 8));
                dlp.leftMargin = dp(ctx, 5);
                dlp.rightMargin = dp(ctx, 5);
                dot.setLayoutParams(dlp);
                dot.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pager.animateToPage(idx);
                    }
                });
                dots.add(dot);
                dotsRow.addView(dot);
            }
            updateDots(ctx, dots, 0, p);
            root.addView(dotsRow);
        }

        // Keep page widths synced if layout width differs (e.g. insets / orientation)
        pager.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            int lastW = initW;

            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                int w = right - left;
                if (w > 0 && w != lastW) {
                    lastW = w;
                    pager.setPageWidth(w);
                    for (int i = 0; i < track.getChildCount(); i++) {
                        View child = track.getChildAt(i);
                        ViewGroup.LayoutParams clp = child.getLayoutParams();
                        clp.width = w;
                        child.setLayoutParams(clp);
                    }
                    final int scrollTarget = state.currentPage * w;
                    pager.post(new Runnable() {
                        @Override
                        public void run() {
                            pager.scrollTo(scrollTarget, 0);
                        }
                    });
                }
            }
        });

        // Pinned tiny top-right exit pill
        TextView exitBtn = new TextView(ctx);
        exitBtn.setText("\u2715");
        exitBtn.setTextColor(p.textPrimary);
        exitBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        exitBtn.setGravity(Gravity.CENTER);
        exitBtn.setBackground(roundRect(p.pillBg, p.cardStroke, dp(ctx, 1), dp(ctx, 20)));
        exitBtn.setContentDescription("Exit Standby");
        FrameLayout.LayoutParams exitLp = new FrameLayout.LayoutParams(
                dp(ctx, 38), dp(ctx, 38), Gravity.TOP | Gravity.END);
        exitLp.topMargin = dp(ctx, 18);
        exitLp.rightMargin = dp(ctx, 18);
        exitBtn.setLayoutParams(exitLp);
        exitBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (onExit != null) {
                    onExit.run();
                }
            }
        });
        root.addView(exitBtn);

        if (onOpenSettings != null) {
            TextView settingsBtn = new TextView(ctx);
            settingsBtn.setText("\u2699");
            settingsBtn.setTextColor(p.textPrimary);
            settingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            settingsBtn.setGravity(Gravity.CENTER);
            settingsBtn.setBackground(roundRect(p.pillBg, p.cardStroke, dp(ctx, 1), dp(ctx, 20)));
            settingsBtn.setContentDescription("StandBy Settings");
            FrameLayout.LayoutParams setLp = new FrameLayout.LayoutParams(
                    dp(ctx, 38), dp(ctx, 38), Gravity.TOP | Gravity.END);
            setLp.topMargin = dp(ctx, 18);
            setLp.rightMargin = dp(ctx, 64);
            settingsBtn.setLayoutParams(setLp);
            settingsBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onOpenSettings.run();
                }
            });
            root.addView(settingsBtn);
        }

        // Transient flash pill for vertical swipe feedback (face name / 12H-24H)
        TextView flashPill = new TextView(ctx);
        flashPill.setTextColor(p.accent);
        flashPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        flashPill.setLetterSpacing(0.14f);
        flashPill.setTypeface(Typeface.MONOSPACE);
        flashPill.setGravity(Gravity.CENTER);
        flashPill.setPadding(dp(ctx, 16), dp(ctx, 7), dp(ctx, 16), dp(ctx, 7));
        flashPill.setBackground(roundRect(p.pillBg, p.flipBorder, dp(ctx, 1), dp(ctx, 18)));
        flashPill.setVisibility(View.GONE);
        flashPill.setClickable(false);
        flashPill.setFocusable(false);
        FrameLayout.LayoutParams flLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        flLp.bottomMargin = dp(ctx, 44);
        flashPill.setLayoutParams(flLp);
        root.addView(flashPill);
        state.flashPill = flashPill;

        // Initial render + attach-aware refresh handler
        state.refreshAll();

        final Runnable ticker = new Runnable() {
            @Override
            public void run() {
                if (!state.attached) {
                    return;
                }
                state.refreshAll();
                long delay = state.focusRunning ? TIMER_REFRESH_MS : IDLE_REFRESH_MS;
                state.handler.postDelayed(this, delay);
            }
        };
        state.ticker = ticker;

        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                state.attached = true;
                state.updatePcPageVisibility();
                state.handler.removeCallbacks(ticker);
                state.refreshAll();
                long delay = state.focusRunning ? TIMER_REFRESH_MS : IDLE_REFRESH_MS;
                state.handler.postDelayed(ticker, delay);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                state.attached = false;
                if (state.pcStatsView != null) {
                    state.pcStatsView.setPageSelected(false);
                }
                state.handler.removeCallbacksAndMessages(null);
                pager.cancelAnimation();
                state.recyclePhoto();
            }
        });

        return root;
    }

    /**
     * Custom HorizontalScrollView with responsive horizontal paging (12% drag / 220 px/s flick)
     * and clean vertical swipe up/down arbitration (|dy| > |dx| * 1.2 and >10% height or >220 px/s).
     */
    private static final class SwipePager extends HorizontalScrollView {
        private static final int DIR_NONE = 0;
        private static final int DIR_HORIZONTAL = 1;
        private static final int DIR_VERTICAL = 2;

        private final State state;
        private final List<View> dots;
        private final Palette palette;
        private final int touchSlop;
        private int pageWidth;
        private int pageCount = 1;

        private VelocityTracker velocityTracker;
        private ValueAnimator scrollAnim;
        private float downX;
        private float downY;
        private int startPage;
        private int dragDir = DIR_NONE;

        SwipePager(Context ctx, int initW, State state, List<View> dots, Palette palette) {
            super(ctx);
            this.pageWidth = initW;
            this.state = state;
            this.dots = dots;
            this.palette = palette;
            this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        }

        void setPageWidth(int w) {
            if (w > 0) {
                this.pageWidth = w;
            }
        }

        void setPageCount(int count) {
            this.pageCount = Math.max(1, count);
        }

        void cancelAnimation() {
            if (scrollAnim != null) {
                scrollAnim.cancel();
                scrollAnim = null;
            }
        }

        @Override
        public void fling(int velocityX) {
            // Suppress default ScrollView fling so our snap animator controls transitions cleanly.
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                beginTracking(ev);
                if (pageCount > 1) {
                    super.onInterceptTouchEvent(ev);
                }
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                float adx = Math.abs(dx);
                float ady = Math.abs(dy);
                if (dragDir == DIR_NONE && (adx > touchSlop || ady > touchSlop)) {
                    if (ady > adx * 1.2f) {
                        dragDir = DIR_VERTICAL;
                        return true;
                    } else if (pageCount > 1) {
                        dragDir = DIR_HORIZONTAL;
                        return super.onInterceptTouchEvent(ev);
                    }
                }
                if (dragDir == DIR_VERTICAL) {
                    return true;
                }
                if (dragDir == DIR_HORIZONTAL && pageCount > 1) {
                    return super.onInterceptTouchEvent(ev);
                }
                return false;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (dragDir == DIR_NONE) {
                    recycleVelocityTracker();
                }
            }
            return pageCount > 1 && super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                beginTracking(ev);
                if (pageCount > 1) {
                    super.onTouchEvent(ev);
                }
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (dragDir == DIR_NONE) {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    float adx = Math.abs(dx);
                    float ady = Math.abs(dy);
                    if (adx > touchSlop || ady > touchSlop) {
                        dragDir = (ady > adx * 1.2f) ? DIR_VERTICAL : DIR_HORIZONTAL;
                    }
                }
                if (velocityTracker != null) {
                    velocityTracker.addMovement(ev);
                }
                if (dragDir == DIR_VERTICAL) {
                    return true;
                }
                if (pageCount > 1) {
                    return super.onTouchEvent(ev);
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                float vx = 0f;
                float vy = 0f;
                if (velocityTracker != null) {
                    velocityTracker.addMovement(ev);
                    velocityTracker.computeCurrentVelocity(1000);
                    vx = velocityTracker.getXVelocity();
                    vy = velocityTracker.getYVelocity();
                    recycleVelocityTracker();
                }
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                float adx = Math.abs(dx);
                float ady = Math.abs(dy);
                int vh = Math.max(getHeight(), state.initH);

                if (dragDir == DIR_VERTICAL || (ady > adx * 1.2f && (ady > vh * 0.10f || Math.abs(vy) > 220f))) {
                    dragDir = DIR_NONE;
                    if (action == MotionEvent.ACTION_UP && ady > adx * 1.2f
                            && (ady > vh * 0.10f || Math.abs(vy) > 220f)) {
                        boolean swipeUp = (dy < 0f) || (ady <= vh * 0.10f && vy < -220f);
                        int pw = Math.max(getWidth(), pageWidth);
                        boolean verticalDuo = isPhone(getContext()) && pw < vh;
                        boolean firstCard = verticalDuo ? (downY < (vh * 0.5f)) : (downX < (pw * 0.5f));
                        state.onVerticalSwipe(swipeUp, firstCard);
                    }
                    return true;
                }

                dragDir = DIR_NONE;
                if (pageCount <= 1) {
                    return true;
                }
                int pw = Math.max(getWidth(), pageWidth);
                int target = startPage;
                float dragThresh = pw * 0.12f;
                if (dx < -dragThresh || vx < -220f) {
                    target = Math.min(pageCount - 1, startPage + 1);
                } else if (dx > dragThresh || vx > 220f) {
                    target = Math.max(0, startPage - 1);
                } else if (pw > 0) {
                    target = Math.max(0, Math.min(pageCount - 1, Math.round((float) getScrollX() / (float) pw)));
                }
                animateToPage(target);
                return true;
            }
            return pageCount > 1 && super.onTouchEvent(ev);
        }

        private void beginTracking(MotionEvent ev) {
            cancelAnimation();
            downX = ev.getX();
            downY = ev.getY();
            startPage = state.currentPage;
            dragDir = DIR_NONE;
            if (velocityTracker == null) {
                velocityTracker = VelocityTracker.obtain();
            } else {
                velocityTracker.clear();
            }
            velocityTracker.addMovement(ev);
        }

        private void recycleVelocityTracker() {
            if (velocityTracker != null) {
                velocityTracker.recycle();
                velocityTracker = null;
            }
        }

        void animateToPage(int target) {
            int clamped = Math.max(0, Math.min(pageCount - 1, target));
            state.currentPage = clamped;
            state.updatePcPageVisibility();
            updateDots(getContext(), dots, clamped, palette);
            int pw = Math.max(getWidth(), pageWidth);
            int destX = clamped * pw;
            int curX = getScrollX();
            cancelAnimation();
            if (curX == destX) {
                return;
            }
            scrollAnim = ValueAnimator.ofInt(curX, destX);
            scrollAnim.setDuration(220L);
            scrollAnim.setInterpolator(new DecelerateInterpolator());
            scrollAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    scrollTo((Integer) animation.getAnimatedValue(), 0);
                }
            });
            scrollAnim.start();
        }
    }

    private static View buildClockPage(final Context ctx, final Palette p, final State state, final int w, final int h) {
        final FrameLayout page = new FrameLayout(ctx);

        // Center container that holds the active clock face
        final FrameLayout faceHost = new FrameLayout(ctx);
        faceHost.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        page.addView(faceHost);
        state.clockFaceHost = faceHost;

        // Top-left tap-to-cycle face pill
        final TextView facePill = new TextView(ctx);
        facePill.setTextColor(p.textPrimary);
        facePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        facePill.setLetterSpacing(0.08f);
        facePill.setGravity(Gravity.CENTER);
        facePill.setPadding(dp(ctx, 12), dp(ctx, 7), dp(ctx, 12), dp(ctx, 7));
        facePill.setBackground(roundRect(p.pillBg, p.cardStroke, dp(ctx, 1), dp(ctx, 18)));
        FrameLayout.LayoutParams fpLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        fpLp.topMargin = dp(ctx, 18);
        fpLp.leftMargin = dp(ctx, 18);
        facePill.setLayoutParams(fpLp);
        state.clockFacePill = facePill;
        facePill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state.clockFace = (state.clockFace + 1) % FACE_COUNT;
                populateClockFace(ctx, faceHost, state.clockFace, p, state, w, h);
                state.refreshAll();
            }
        });
        page.addView(facePill);

        // Clean battery/charging badge next to face pill (top-center-left)
        final TextView clockBatBadge = new TextView(ctx);
        clockBatBadge.setTextColor(p.accent);
        clockBatBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        clockBatBadge.setTypeface(Typeface.MONOSPACE);
        clockBatBadge.setGravity(Gravity.CENTER);
        clockBatBadge.setPadding(dp(ctx, 11), dp(ctx, 7), dp(ctx, 11), dp(ctx, 7));
        clockBatBadge.setBackground(roundRect(p.pillBg, p.cardStroke, dp(ctx, 1), dp(ctx, 18)));
        FrameLayout.LayoutParams cbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cbLp.topMargin = dp(ctx, 18);
        clockBatBadge.setLayoutParams(cbLp);
        state.clockBatteryBadge = clockBatBadge;
        page.addView(clockBatBadge);

        populateClockFace(ctx, faceHost, state.clockFace, p, state, w, h);
        return page;
    }

    private static void populateClockFace(
            Context ctx, FrameLayout host, int clockFace, Palette p, State state, int w, int h) {
        host.removeAllViews();
        state.clearClockFaceRefs();

        if (state.clockFacePill != null) {
            state.clockFacePill.setText(FACE_NAMES[clockFace] + " \u00B7 tap");
        }

        boolean land = w >= h;
        boolean phone = isPhone(ctx);

        if (clockFace == FACE_SOLAR) {
            SolarGlowView glow = new SolarGlowView(ctx, state.nightRed);
            glow.setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            host.addView(glow);
            state.solarGlowView = glow;
        }

        LinearLayout center = new LinearLayout(ctx);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        center.setPadding(dp(ctx, phone ? 20 : 32), dp(ctx, phone ? 54 : 64),
                dp(ctx, phone ? 20 : 32), dp(ctx, phone ? 44 : 56));
        host.addView(center, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        if (clockFace == FACE_FLIP) {
            // Twin dark-aluminum split-flap HH/MM cards with realistic center hinge crease & bevel
            LinearLayout cards = new LinearLayout(ctx);
            cards.setOrientation(LinearLayout.HORIZONTAL);
            cards.setGravity(Gravity.CENTER);

            int cardW = Math.min(dp(ctx, phone ? (land ? 142 : 128) : (land ? 190 : 155)), (int) (w * 0.36f));
            int cardH = Math.min(dp(ctx, phone ? (land ? 154 : 148) : (land ? 210 : 175)), (int) (h * (phone && land ? 0.42f : 0.31f)));
            float digitSp = phone ? (land ? 64f : 56f) : (land ? 86f : 68f);

            TextView hhView = new TextView(ctx);
            FrameLayout hhCard = buildFlipCard(ctx, hhView, p, cardW, cardH, digitSp);
            state.flipHourView = hhView;

            TextView sep = new TextView(ctx);
            sep.setText(":");
            sep.setTextColor(p.accent);
            sep.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? (land ? 42f : 36f) : (land ? 56f : 44f));
            sep.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            sep.setPadding(dp(ctx, phone ? 6 : 10), 0, dp(ctx, phone ? 6 : 10), dp(ctx, 6));

            TextView mmView = new TextView(ctx);
            FrameLayout mmCard = buildFlipCard(ctx, mmView, p, cardW, cardH, digitSp);
            state.flipMinView = mmView;

            cards.addView(hhCard);
            cards.addView(sep);
            cards.addView(mmCard);
            center.addView(cards);

            LinearLayout metaRow = new LinearLayout(ctx);
            metaRow.setOrientation(LinearLayout.HORIZONTAL);
            metaRow.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mrLp.topMargin = dp(ctx, phone ? 14 : 22);
            center.addView(metaRow, mrLp);

            TextView ampmBadge = new TextView(ctx);
            ampmBadge.setTextColor(p.accent);
            ampmBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            ampmBadge.setTypeface(Typeface.MONOSPACE);
            ampmBadge.setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4));
            ampmBadge.setBackground(roundRect(p.pillBg, p.flipBorder, dp(ctx, 1), dp(ctx, 8)));
            metaRow.addView(ampmBadge);
            state.mainAmPmView = ampmBadge;

            TextView dateView = new TextView(ctx);
            dateView.setTextColor(p.textMuted);
            dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? 12 : 13);
            dateView.setLetterSpacing(0.14f);
            LinearLayout.LayoutParams dvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dvLp.leftMargin = dp(ctx, 12);
            metaRow.addView(dateView, dvLp);
            state.mainDateView = dateView;

        } else if (clockFace == FACE_MONO) {
            // Ultra-crisp architectural monospace time + subtle seconds dot/arc bar
            TextView timeView = new TextView(ctx);
            timeView.setTextColor(p.textPrimary);
            timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? (land ? 82f : 64f) : (land ? 114f : 82f));
            timeView.setTypeface(Typeface.MONOSPACE);
            timeView.setGravity(Gravity.CENTER);
            timeView.setLetterSpacing(-0.02f);
            center.addView(timeView);
            state.mainClockView = timeView;

            MonoSecondsBarView secBar = new MonoSecondsBarView(ctx, p);
            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                    dp(ctx, phone ? (land ? 200 : 160) : (land ? 260 : 190)), dp(ctx, 12));
            sbLp.topMargin = dp(ctx, 12);
            sbLp.bottomMargin = dp(ctx, 12);
            center.addView(secBar, sbLp);
            state.monoSecBar = secBar;

            TextView dateView = new TextView(ctx);
            dateView.setTextColor(p.textMuted);
            dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? 12 : 13);
            dateView.setTypeface(Typeface.MONOSPACE);
            dateView.setLetterSpacing(0.12f);
            dateView.setGravity(Gravity.CENTER);
            center.addView(dateView);
            state.mainDateView = dateView;

        } else if (clockFace == FACE_ANALOG) {
            // Custom Canvas Braun/watchmaker minimalist analog dial
            int dialSize = Math.min(dp(ctx, phone ? (land ? 200 : 230) : (land ? 300 : 280)),
                    (int) (Math.min(w, h) * (phone ? 0.56f : 0.62f)));
            AnalogDialView dial = new AnalogDialView(ctx, p);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dialSize, dialSize);
            center.addView(dial, dLp);
            state.analogDialView = dial;

            TextView dateView = new TextView(ctx);
            dateView.setTextColor(p.textMuted);
            dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? 12 : 13);
            dateView.setTypeface(Typeface.MONOSPACE);
            dateView.setLetterSpacing(0.14f);
            dateView.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dvLp.topMargin = dp(ctx, phone ? 12 : 18);
            center.addView(dateView, dvLp);
            state.mainDateView = dateView;

        } else if (clockFace == FACE_SOLAR) {
            // Bold translucent numerals over time-of-day radial glow
            TextView phaseLabel = new TextView(ctx);
            phaseLabel.setTextColor(p.accent);
            phaseLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            phaseLabel.setLetterSpacing(0.28f);
            phaseLabel.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams plLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plLp.bottomMargin = dp(ctx, 8);
            center.addView(phaseLabel, plLp);
            state.solarPhaseView = phaseLabel;

            TextView timeView = new TextView(ctx);
            timeView.setTextColor(state.nightRed ? 0xE6FF4D4D : 0xEBFFFBF4);
            timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? (land ? 88f : 72f) : (land ? 124f : 92f));
            timeView.setTypeface(Typeface.create("sans-serif-light", Typeface.BOLD));
            timeView.setGravity(Gravity.CENTER);
            timeView.setIncludeFontPadding(false);
            center.addView(timeView);
            state.mainClockView = timeView;

            TextView dateView = new TextView(ctx);
            dateView.setTextColor(p.textPrimary);
            dateView.setAlpha(0.78f);
            dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? 13 : 14);
            dateView.setLetterSpacing(0.14f);
            dateView.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dvLp.topMargin = dp(ctx, 12);
            center.addView(dateView, dvLp);
            state.mainDateView = dateView;

        } else {
            // FACE_EDITORIAL: oversized refined serif, subtle amber hairline rule, clean date/day chip
            TextView timeView = new TextView(ctx);
            timeView.setTextColor(p.textPrimary);
            timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? (land ? 92f : 74f) : (land ? 132f : 98f));
            timeView.setTypeface(Typeface.create("serif", Typeface.NORMAL));
            timeView.setGravity(Gravity.CENTER);
            timeView.setIncludeFontPadding(false);
            center.addView(timeView);
            state.mainClockView = timeView;

            View rule = new View(ctx);
            rule.setBackgroundColor(p.accent);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    dp(ctx, land ? 140 : 100), dp(ctx, 1));
            rLp.topMargin = dp(ctx, 14);
            rLp.bottomMargin = dp(ctx, 14);
            center.addView(rule, rLp);

            TextView dateChip = new TextView(ctx);
            dateChip.setTextColor(p.accent);
            dateChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, phone ? 13 : 14);
            dateChip.setTypeface(Typeface.create("serif", Typeface.ITALIC));
            dateChip.setGravity(Gravity.CENTER);
            dateChip.setPadding(dp(ctx, 16), dp(ctx, 6), dp(ctx, 16), dp(ctx, 6));
            dateChip.setBackground(roundRect(p.cardBg, p.cardStroke, dp(ctx, 1), dp(ctx, 16)));
            center.addView(dateChip);
            state.mainDateView = dateChip;
        }
    }

    private static FrameLayout buildFlipCard(
            Context ctx, TextView digitView, Palette p, int cardW, int cardH, float digitSp) {
        FrameLayout card = new FrameLayout(ctx);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, cardH);
        card.setLayoutParams(lp);

        // Dark-aluminum subtle vertical gradient bevel
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{p.flipTop, p.cardBg, p.flipBottom});
        grad.setCornerRadius(dp(ctx, 18));
        grad.setStroke(dp(ctx, 2), p.flipBorder);
        card.setBackground(grad);

        digitView.setTextColor(p.textPrimary);
        digitView.setTextSize(TypedValue.COMPLEX_UNIT_SP, digitSp);
        digitView.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        digitView.setGravity(Gravity.CENTER);
        digitView.setIncludeFontPadding(false);
        card.addView(digitView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Realistic center hinge crease + subtle highlight
        View crease = new View(ctx);
        crease.setBackgroundColor(p.bg);
        card.addView(crease, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 3), Gravity.CENTER_VERTICAL));

        View hingeLeft = new View(ctx);
        hingeLeft.setBackgroundColor(p.flipBorder);
        FrameLayout.LayoutParams hlLp = new FrameLayout.LayoutParams(
                dp(ctx, 6), dp(ctx, 14), Gravity.CENTER_VERTICAL | Gravity.START);
        card.addView(hingeLeft, hlLp);

        View hingeRight = new View(ctx);
        hingeRight.setBackgroundColor(p.flipBorder);
        FrameLayout.LayoutParams hrLp = new FrameLayout.LayoutParams(
                dp(ctx, 6), dp(ctx, 14), Gravity.CENTER_VERTICAL | Gravity.END);
        card.addView(hingeRight, hrLp);

        return card;
    }

    private static View buildDuoPage(final Context ctx, final Palette p, final State state, int w, int h) {
        boolean land = w >= h;
        boolean phone = isPhone(ctx);
        boolean verticalStack = phone && !land;
        LinearLayout outer = new LinearLayout(ctx);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(dp(ctx, phone ? 16 : (land ? 36 : 20)),
                dp(ctx, phone ? 50 : 56),
                dp(ctx, phone ? 16 : (land ? 36 : 20)),
                dp(ctx, phone ? 44 : 56));

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(verticalStack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                verticalStack
                        ? Math.min(dp(ctx, 480), (int) (h * 0.74f))
                        : Math.min(dp(ctx, phone ? 250 : (land ? 310 : 340)), (int) (h * (phone ? 0.74f : 0.66f))));
        outer.addView(row, rowLp);

        // =========================================================================
        // LEFT/TOP CARD STACK (4 independent slots + outer-left vertical dot column)
        // =========================================================================
        FrameLayout leftCard = new FrameLayout(ctx);
        leftCard.setBackground(roundRect(p.cardBg, p.cardStroke, dp(ctx, 1), dp(ctx, 22)));
        LinearLayout.LayoutParams leftLp = verticalStack
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (verticalStack) {
            leftLp.bottomMargin = dp(ctx, 8);
        } else {
            leftLp.rightMargin = dp(ctx, 8);
        }
        row.addView(leftCard, leftLp);

        // Slot L0: Mini Clock 12H
        LinearLayout slotL0 = makeDuoSlotContainer(ctx, true);
        TextView l0Tag = makeDuoTag(ctx, "MINI CLOCK \u00B7 12H", p);
        slotL0.addView(l0Tag);
        TextView l0Clock = new TextView(ctx);
        l0Clock.setTextColor(p.textPrimary);
        l0Clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, land ? 56f : 44f);
        l0Clock.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        l0Clock.setIncludeFontPadding(false);
        LinearLayout.LayoutParams l0cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l0cLp.topMargin = dp(ctx, 10);
        slotL0.addView(l0Clock, l0cLp);
        state.duoClock12View = l0Clock;

        TextView l0Sub = new TextView(ctx);
        l0Sub.setTextColor(p.accent);
        l0Sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        l0Sub.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams l0sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l0sLp.topMargin = dp(ctx, 6);
        slotL0.addView(l0Sub, l0sLp);
        state.duoClock12SubView = l0Sub;

        TextView l0Bat = new TextView(ctx);
        l0Bat.setTextColor(p.textMuted);
        l0Bat.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        l0Bat.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams l0bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l0bLp.topMargin = dp(ctx, 16);
        slotL0.addView(l0Bat, l0bLp);
        state.duoMiniBat1View = l0Bat;

        // Slot L1: Mini Clock 24H
        LinearLayout slotL1 = makeDuoSlotContainer(ctx, true);
        TextView l1Tag = makeDuoTag(ctx, "MINI CLOCK \u00B7 24H", p);
        slotL1.addView(l1Tag);
        TextView l1Clock = new TextView(ctx);
        l1Clock.setTextColor(p.textPrimary);
        l1Clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, land ? 56f : 44f);
        l1Clock.setTypeface(Typeface.MONOSPACE);
        l1Clock.setIncludeFontPadding(false);
        LinearLayout.LayoutParams l1cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l1cLp.topMargin = dp(ctx, 10);
        slotL1.addView(l1Clock, l1cLp);
        state.duoClock24View = l1Clock;

        TextView l1Sub = new TextView(ctx);
        l1Sub.setTextColor(p.accent);
        l1Sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        l1Sub.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams l1sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l1sLp.topMargin = dp(ctx, 6);
        slotL1.addView(l1Sub, l1sLp);
        state.duoClock24SubView = l1Sub;

        TextView l1Bat = new TextView(ctx);
        l1Bat.setTextColor(p.textMuted);
        l1Bat.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        l1Bat.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams l1bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l1bLp.topMargin = dp(ctx, 16);
        slotL1.addView(l1Bat, l1bLp);
        state.duoMiniBat2View = l1Bat;

        // Slot L2: Battery & Temp
        LinearLayout slotL2 = makeDuoSlotContainer(ctx, true);
        slotL2.addView(makeDuoTag(ctx, "BATTERY & TEMP", p));
        TextView batText = new TextView(ctx);
        batText.setTextColor(p.textPrimary);
        batText.setTextSize(TypedValue.COMPLEX_UNIT_SP, land ? 48f : 38f);
        batText.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btLp.topMargin = dp(ctx, 8);
        slotL2.addView(batText, btLp);
        state.batteryTextView = batText;

        TextView batSub = new TextView(ctx);
        batSub.setTextColor(p.accent);
        batSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        batSub.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams bsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bsLp.topMargin = dp(ctx, 4);
        slotL2.addView(batSub, bsLp);
        state.batterySubView = batSub;

        FrameLayout batBarBg = new FrameLayout(ctx);
        batBarBg.setBackground(roundRect(p.barTrack, 0, 0, dp(ctx, 4)));
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 7));
        bbLp.topMargin = dp(ctx, 12);
        slotL2.addView(batBarBg, bbLp);

        View batBarFill = new View(ctx);
        batBarFill.setBackground(roundRect(p.accent, 0, 0, dp(ctx, 4)));
        batBarBg.addView(batBarFill, new FrameLayout.LayoutParams(
                0, FrameLayout.LayoutParams.MATCH_PARENT));
        state.batteryBarBg = batBarBg;
        state.batteryBarFill = batBarFill;

        TextView batTemp = new TextView(ctx);
        batTemp.setTextColor(p.textMuted);
        batTemp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        batTemp.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams btpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btpLp.topMargin = dp(ctx, 12);
        slotL2.addView(batTemp, btpLp);
        state.batteryTempView = batTemp;

        // Slot L3: Date & Day
        LinearLayout slotL3 = makeDuoSlotContainer(ctx, true);
        slotL3.addView(makeDuoTag(ctx, "DATE & DAY", p));
        TextView dayBig = new TextView(ctx);
        dayBig.setTextColor(p.textPrimary);
        dayBig.setTextSize(TypedValue.COMPLEX_UNIT_SP, land ? 34f : 28f);
        dayBig.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dbLp.topMargin = dp(ctx, 10);
        slotL3.addView(dayBig, dbLp);
        state.duoDayBigView = dayBig;

        TextView dateBig = new TextView(ctx);
        dateBig.setTextColor(p.accent);
        dateBig.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        dateBig.setTypeface(Typeface.create("serif", Typeface.ITALIC));
        LinearLayout.LayoutParams dtbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dtbLp.topMargin = dp(ctx, 4);
        slotL3.addView(dateBig, dtbLp);
        state.duoDateBigView = dateBig;

        TextView weekMeta = new TextView(ctx);
        weekMeta.setTextColor(p.textMuted);
        weekMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        weekMeta.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams wmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wmLp.topMargin = dp(ctx, 14);
        slotL3.addView(weekMeta, wmLp);
        state.duoWeekMetaView = weekMeta;

        state.duoLeftSlots.clear();
        state.duoLeftSlots.add(slotL0);
        state.duoLeftSlots.add(slotL1);
        state.duoLeftSlots.add(slotL2);
        state.duoLeftSlots.add(slotL3);
        for (int i = 0; i < state.duoLeftSlots.size(); i++) {
            View slot = state.duoLeftSlots.get(i);
            slot.setVisibility(i == state.duoLeftIndex ? View.VISIBLE : View.GONE);
            leftCard.addView(slot, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }

        // Subtle vertical stack indicator dots on outer left edge
        buildVerticalStackDots(ctx, leftCard, state.duoLeftDots, 4, state.duoLeftIndex, true, p);

        // =========================================================================
        // RIGHT/BOTTOM CARD STACK (3 independent slots + outer-right vertical dot column)
        // =========================================================================
        FrameLayout rightCard = new FrameLayout(ctx);
        rightCard.setBackground(roundRect(p.cardBg, p.cardStroke, dp(ctx, 1), dp(ctx, 22)));
        LinearLayout.LayoutParams rightLp = verticalStack
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (verticalStack) {
            rightLp.topMargin = dp(ctx, 4);
        } else {
            rightLp.leftMargin = dp(ctx, 8);
        }
        row.addView(rightCard, rightLp);

        // Slot R0: Live RAM Meter
        LinearLayout slotR0 = makeDuoSlotContainer(ctx, false);
        slotR0.addView(makeDuoTag(ctx, "LIVE MEMORY", p));

        TextView ramPct = new TextView(ctx);
        ramPct.setTextColor(p.textPrimary);
        ramPct.setTextSize(TypedValue.COMPLEX_UNIT_SP, land ? 48f : 38f);
        ramPct.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams rpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rpLp.topMargin = dp(ctx, 8);
        slotR0.addView(ramPct, rpLp);
        state.ramPctView = ramPct;

        TextView ramText = new TextView(ctx);
        ramText.setTextColor(p.accent);
        ramText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        ramText.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams rtLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rtLp.topMargin = dp(ctx, 4);
        slotR0.addView(ramText, rtLp);
        state.ramTextView = ramText;

        FrameLayout ramBarBg = new FrameLayout(ctx);
        ramBarBg.setBackground(roundRect(p.barTrack, 0, 0, dp(ctx, 4)));
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 7));
        rbLp.topMargin = dp(ctx, 12);
        slotR0.addView(ramBarBg, rbLp);

        View ramBarFill = new View(ctx);
        ramBarFill.setBackground(roundRect(p.accent, 0, 0, dp(ctx, 4)));
        ramBarBg.addView(ramBarFill, new FrameLayout.LayoutParams(
                0, FrameLayout.LayoutParams.MATCH_PARENT));
        state.ramBarBg = ramBarBg;
        state.ramBarFill = ramBarFill;

        TextView ramAvail = new TextView(ctx);
        ramAvail.setTextColor(p.textMuted);
        ramAvail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        ramAvail.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams raLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        raLp.topMargin = dp(ctx, 12);
        slotR0.addView(ramAvail, raLp);
        state.ramAvailView = ramAvail;

        // Slot R1: Focus Timer (25m/5m, +5m, Reset, Start/Pause)
        LinearLayout slotR1 = makeDuoSlotContainer(ctx, false);
        LinearLayout focusHeader = new LinearLayout(ctx);
        focusHeader.setOrientation(LinearLayout.HORIZONTAL);
        focusHeader.setGravity(Gravity.CENTER_VERTICAL);
        slotR1.addView(focusHeader);

        TextView focusTag = makeDuoTag(ctx, "FOCUS TIMER", p);
        focusHeader.addView(focusTag, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView plus5Btn = makeMiniChip(ctx, "+5m", p);
        plus5Btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state.addFiveMinutes();
            }
        });
        focusHeader.addView(plus5Btn);

        final TextView resetBtn = makeMiniChip(ctx, "RESET", p);
        LinearLayout.LayoutParams rstLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rstLp.leftMargin = dp(ctx, 6);
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state.resetFocusTimer();
            }
        });
        focusHeader.addView(resetBtn, rstLp);

        TextView focusClock = new TextView(ctx);
        focusClock.setTextColor(p.textPrimary);
        focusClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, land ? 50f : 40f);
        focusClock.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams fcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fcLp.topMargin = dp(ctx, 12);
        slotR1.addView(focusClock, fcLp);
        state.focusClockView = focusClock;

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(ctx, 18);
        slotR1.addView(btnRow, brLp);

        final TextView presetBtn = makePillButton(ctx, "25m FOCUS", p, false);
        final TextView startBtn = makePillButton(ctx, "START", p, true);
        state.focusPresetBtn = presetBtn;
        state.focusStartBtn = startBtn;

        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
        pbLp.rightMargin = dp(ctx, 6);
        btnRow.addView(presetBtn, pbLp);

        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
        sbLp.leftMargin = dp(ctx, 6);
        btnRow.addView(startBtn, sbLp);

        presetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state.toggleFocusPreset();
            }
        });
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state.toggleFocusRunning();
            }
        });

        // Slot R2: System Uptime / Device Status
        LinearLayout slotR2 = makeDuoSlotContainer(ctx, false);
        slotR2.addView(makeDuoTag(ctx, "SYSTEM STATUS", p));

        TextView uptimeBig = new TextView(ctx);
        uptimeBig.setTextColor(p.textPrimary);
        uptimeBig.setTextSize(TypedValue.COMPLEX_UNIT_SP, land ? 38f : 30f);
        uptimeBig.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams ubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ubLp.topMargin = dp(ctx, 10);
        slotR2.addView(uptimeBig, ubLp);
        state.duoUptimeView = uptimeBig;

        TextView devModel = new TextView(ctx);
        devModel.setText(Build.MODEL + " \u00B7 HearthOS");
        devModel.setTextColor(p.accent);
        devModel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        devModel.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams dmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dmLp.topMargin = dp(ctx, 8);
        slotR2.addView(devModel, dmLp);

        TextView osMeta = new TextView(ctx);
        osMeta.setText("Android " + Build.VERSION.RELEASE + " \u00B7 API " + Build.VERSION.SDK_INT + "\nStandBy Hub Active");
        osMeta.setTextColor(p.textMuted);
        osMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        osMeta.setTypeface(Typeface.MONOSPACE);
        osMeta.setLineSpacing(dp(ctx, 3), 1f);
        LinearLayout.LayoutParams omLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        omLp.topMargin = dp(ctx, 12);
        slotR2.addView(osMeta, omLp);

        state.duoRightSlots.clear();
        state.duoRightSlots.add(slotR0);
        state.duoRightSlots.add(slotR1);
        state.duoRightSlots.add(slotR2);
        for (int i = 0; i < state.duoRightSlots.size(); i++) {
            View slot = state.duoRightSlots.get(i);
            slot.setVisibility(i == state.duoRightIndex ? View.VISIBLE : View.GONE);
            rightCard.addView(slot, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }

        // Subtle vertical stack indicator dots on outer right edge
        buildVerticalStackDots(ctx, rightCard, state.duoRightDots, 3, state.duoRightIndex, false, p);

        return outer;
    }

    private static LinearLayout makeDuoSlotContainer(Context ctx, boolean leftCard) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setGravity(Gravity.CENTER_VERTICAL);
        int padStart = dp(ctx, leftCard ? 26 : 22);
        int padEnd = dp(ctx, leftCard ? 22 : 26);
        ll.setPadding(padStart, dp(ctx, 20), padEnd, dp(ctx, 20));
        return ll;
    }

    private static TextView makeDuoTag(Context ctx, String text, Palette p) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(p.accentSoft);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setLetterSpacing(0.20f);
        return tv;
    }

    private static void buildVerticalStackDots(
            Context ctx, FrameLayout card, List<View> outDots, int count, int activeIdx, boolean leftEdge, Palette p) {
        outDots.clear();
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL | (leftEdge ? Gravity.START : Gravity.END));
        if (leftEdge) {
            lp.leftMargin = dp(ctx, 8);
        } else {
            lp.rightMargin = dp(ctx, 8);
        }
        col.setLayoutParams(lp);
        for (int i = 0; i < count; i++) {
            View dot = new View(ctx);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(ctx, 5), dp(ctx, 5));
            dlp.topMargin = dp(ctx, 3);
            dlp.bottomMargin = dp(ctx, 3);
            dot.setLayoutParams(dlp);
            outDots.add(dot);
            col.addView(dot);
        }
        updateVerticalDots(ctx, outDots, activeIdx, p);
        card.addView(col);
    }

    private static void updateVerticalDots(Context ctx, List<View> dots, int activeIdx, Palette p) {
        for (int i = 0; i < dots.size(); i++) {
            View d = dots.get(i);
            boolean active = (i == activeIdx);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) d.getLayoutParams();
            lp.width = dp(ctx, 5);
            lp.height = dp(ctx, active ? 14 : 5);
            d.setLayoutParams(lp);
            d.setBackground(roundRect(active ? p.accent : p.dotInactive, 0, 0, dp(ctx, 3)));
        }
    }

    private static TextView makeMiniChip(Context ctx, String label, Palette p) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(p.textMuted);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setPadding(dp(ctx, 7), dp(ctx, 3), dp(ctx, 7), dp(ctx, 3));
        tv.setBackground(roundRect(p.pillBg, p.cardStroke, dp(ctx, 1), dp(ctx, 10)));
        return tv;
    }

    private static View buildPhotoPage(final Context ctx, final Palette p, final State state, int w, int h) {
        FrameLayout page = new FrameLayout(ctx);

        ImageView img = new ImageView(ctx);
        img.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        page.addView(img);
        state.photoView = img;

        // Cinematic vignette + soft bottom fade overlay (non-clickable)
        PhotoVignetteView vignette = new PhotoVignetteView(ctx, state.nightRed);
        vignette.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        vignette.setClickable(false);
        vignette.setFocusable(false);
        vignette.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        page.addView(vignette);
        state.photoVignette = vignette;

        // Subtle corner clock chip (visible when a photo is loaded)
        LinearLayout chip = new LinearLayout(ctx);
        chip.setOrientation(LinearLayout.VERTICAL);
        chip.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8));
        chip.setBackground(roundRect(p.photoChipBg, p.cardStroke, dp(ctx, 1), dp(ctx, 14)));
        FrameLayout.LayoutParams chipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        chipLp.leftMargin = dp(ctx, 20);
        chipLp.bottomMargin = dp(ctx, 42);
        chip.setLayoutParams(chipLp);

        TextView chipTime = new TextView(ctx);
        chipTime.setTextColor(p.textPrimary);
        chipTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        chipTime.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        chip.addView(chipTime);
        state.photoClockView = chipTime;

        TextView chipMeta = new TextView(ctx);
        chipMeta.setTextColor(p.textMuted);
        chipMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        chipMeta.setTypeface(Typeface.MONOSPACE);
        chip.addView(chipMeta);
        state.photoMetaView = chipMeta;

        page.addView(chip);
        state.photoChipContainer = chip;

        // Aesthetic dark empty-state card
        LinearLayout emptyCard = new LinearLayout(ctx);
        emptyCard.setOrientation(LinearLayout.VERTICAL);
        emptyCard.setGravity(Gravity.CENTER);
        emptyCard.setPadding(dp(ctx, 28), dp(ctx, 28), dp(ctx, 28), dp(ctx, 28));
        emptyCard.setBackground(roundRect(p.cardBg, p.cardStroke, dp(ctx, 1), dp(ctx, 24)));
        FrameLayout.LayoutParams emptyLp = new FrameLayout.LayoutParams(
                Math.min(dp(ctx, 420), (int) (w * 0.84f)),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        emptyCard.setLayoutParams(emptyLp);

        TextView glyph = new TextView(ctx);
        glyph.setText("\u25A3");
        glyph.setTextColor(p.accent);
        glyph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        glyph.setGravity(Gravity.CENTER);
        emptyCard.addView(glyph);

        TextView emptyTitle = new TextView(ctx);
        emptyTitle.setText("Hearth Frame");
        emptyTitle.setTextColor(p.textPrimary);
        emptyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        emptyTitle.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        emptyTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etLp.topMargin = dp(ctx, 10);
        emptyCard.addView(emptyTitle, etLp);

        TextView emptyBody = new TextView(ctx);
        emptyBody.setText("Drop JPG or PNG photos into\n" + PHOTO_DIR_PATH);
        emptyBody.setTextColor(p.textMuted);
        emptyBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        emptyBody.setGravity(Gravity.CENTER);
        emptyBody.setLineSpacing(dp(ctx, 3), 1f);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ebLp.topMargin = dp(ctx, 8);
        emptyCard.addView(emptyBody, ebLp);

        TextView emptyHint = new TextView(ctx);
        emptyHint.setText("TAP TO RESCAN");
        emptyHint.setTextColor(p.accentSoft);
        emptyHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        emptyHint.setLetterSpacing(0.20f);
        LinearLayout.LayoutParams ehLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ehLp.topMargin = dp(ctx, 16);
        emptyCard.addView(emptyHint, ehLp);

        page.addView(emptyCard);
        state.photoEmptyCard = emptyCard;

        page.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state.nextPhotoOrRescan();
            }
        });

        state.loadPhotoListAndShow(false);
        return page;
    }

    /**
     * Lightweight non-clickable cinematic radial vignette + soft bottom fade for Photo Frame.
     */
    private static final class PhotoVignetteView extends View {
        private final boolean nightRed;
        private final Paint radialPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bottomPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastW = -1;
        private int lastH = -1;

        PhotoVignetteView(Context ctx, boolean nightRed) {
            super(ctx);
            this.nightRed = nightRed;
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (w != lastW || h != lastH) {
                lastW = w;
                lastH = h;
                int edge = nightRed ? 0x991C0000 : 0x9905060A;
                int mid = nightRed ? 0x2A120000 : 0x2605060A;
                float rad = (float) Math.hypot(w * 0.5f, h * 0.5f);
                radialPaint.setShader(new RadialGradient(
                        w * 0.5f, h * 0.48f, Math.max(rad, 1f),
                        new int[]{0x00000000, mid, edge},
                        new float[]{0.38f, 0.74f, 1f},
                        Shader.TileMode.CLAMP));

                int bottomEdge = nightRed ? 0x88160000 : 0x8805060A;
                bottomPaint.setShader(new LinearGradient(
                        0f, h * 0.62f, 0f, h,
                        0x00000000, bottomEdge,
                        Shader.TileMode.CLAMP));
            }
            c.drawRect(0f, 0f, w, h, radialPaint);
            c.drawRect(0f, h * 0.62f, w, h, bottomPaint);
        }
    }

    /**
     * Braun / watchmaker minimalist analog dial drawn cleanly on Canvas on tick.
     */
    private static final class AnalogDialView extends View {
        private final Palette p;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int hour = 0;
        private int minute = 0;
        private int second = 0;

        AnalogDialView(Context ctx, Palette p) {
            super(ctx);
            this.p = p;
        }

        void setTime(int hour, int minute, int second) {
            this.hour = hour;
            this.minute = minute;
            this.second = second;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = Math.min(cx, cy) * 0.92f;
            if (r <= 4f) return;

            // Dial face + outer bezel
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.cardBg);
            c.drawCircle(cx, cy, r, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, r * 0.015f));
            paint.setColor(p.cardStroke);
            c.drawCircle(cx, cy, r, paint);

            // 60 fine ticks, bolder 5-min markers
            for (int i = 0; i < 60; i++) {
                double ang = Math.toRadians(i * 6.0 - 90.0);
                boolean major = (i % 5 == 0);
                boolean cardinal = (i % 15 == 0);
                float inner = r * (major ? (cardinal ? 0.80f : 0.83f) : 0.89f);
                float outer = r * 0.94f;
                paint.setColor(cardinal ? p.accent : (major ? p.textPrimary : p.textMuted));
                paint.setStrokeWidth(major ? Math.max(2.5f, r * 0.018f) : Math.max(1f, r * 0.008f));
                c.drawLine(
                        cx + (float) (Math.cos(ang) * inner),
                        cy + (float) (Math.sin(ang) * inner),
                        cx + (float) (Math.cos(ang) * outer),
                        cy + (float) (Math.sin(ang) * outer),
                        paint);
            }

            // Hour hand
            double hAng = Math.toRadians(((hour % 12) + minute / 60.0) * 30.0 - 90.0);
            paint.setColor(p.textPrimary);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Math.max(4f, r * 0.042f));
            c.drawLine(cx, cy,
                    cx + (float) (Math.cos(hAng) * r * 0.50f),
                    cy + (float) (Math.sin(hAng) * r * 0.50f),
                    paint);

            // Minute hand
            double mAng = Math.toRadians((minute + second / 60.0) * 6.0 - 90.0);
            paint.setColor(p.textPrimary);
            paint.setStrokeWidth(Math.max(3f, r * 0.028f));
            c.drawLine(cx, cy,
                    cx + (float) (Math.cos(mAng) * r * 0.72f),
                    cy + (float) (Math.sin(mAng) * r * 0.72f),
                    paint);

            // Sweeping accent second hand + counterweight
            double sAng = Math.toRadians(second * 6.0 - 90.0);
            paint.setColor(p.accent);
            paint.setStrokeWidth(Math.max(1.8f, r * 0.012f));
            c.drawLine(
                    cx - (float) (Math.cos(sAng) * r * 0.16f),
                    cy - (float) (Math.sin(sAng) * r * 0.16f),
                    cx + (float) (Math.cos(sAng) * r * 0.80f),
                    cy + (float) (Math.sin(sAng) * r * 0.80f),
                    paint);

            // Crisp center cap
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.accent);
            c.drawCircle(cx, cy, Math.max(4f, r * 0.036f), paint);
            paint.setColor(p.bg);
            c.drawCircle(cx, cy, Math.max(2f, r * 0.014f), paint);
        }
    }

    /**
     * Subtle architectural seconds progress bar + dot for FACE_MONO.
     */
    private static final class MonoSecondsBarView extends View {
        private final Palette p;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int second = 0;

        MonoSecondsBarView(Context ctx, Palette p) {
            super(ctx);
            this.p = p;
        }

        void setSecond(int sec) {
            this.second = Math.max(0, Math.min(59, sec));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float cy = h * 0.5f;
            float trackH = Math.max(2f, h * 0.18f);
            rect.set(0f, cy - trackH * 0.5f, w, cy + trackH * 0.5f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.hairline);
            c.drawRoundRect(rect, trackH, trackH, paint);

            float frac = second / 59f;
            float fillW = Math.max(trackH, w * frac);
            rect.set(0f, cy - trackH * 0.5f, fillW, cy + trackH * 0.5f);
            paint.setColor(p.accent);
            c.drawRoundRect(rect, trackH, trackH, paint);

            float dotR = Math.max(3f, h * 0.34f);
            float dotX = Math.max(dotR, Math.min(w - dotR, fillW));
            c.drawCircle(dotX, cy, dotR, paint);
        }
    }

    /**
     * Warm time-of-day radial glow behind FACE_SOLAR numerals.
     */
    private static final class SolarGlowView extends View {
        private final boolean nightRed;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastHour = -1;
        private int lastW = -1;
        private int lastH = -1;
        private int hour = 12;

        SolarGlowView(Context ctx, boolean nightRed) {
            super(ctx);
            this.nightRed = nightRed;
        }

        void setHour(int hour) {
            if (this.hour != hour) {
                this.hour = hour;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (w != lastW || h != lastH || hour != lastHour) {
                lastW = w;
                lastH = h;
                lastHour = hour;
                int innerColor;
                int midColor;
                if (nightRed) {
                    innerColor = 0x665E1010;
                    midColor = 0x26290505;
                } else if (hour >= 5 && hour < 10) {
                    // Dawn amber
                    innerColor = 0x7A9C561B;
                    midColor = 0x3347230A;
                } else if (hour >= 10 && hour < 17) {
                    // Midday slate-gold
                    innerColor = 0x667D6E42;
                    midColor = 0x2E24303D;
                } else if (hour >= 17 && hour < 21) {
                    // Sunset copper
                    innerColor = 0x7A993A1D;
                    midColor = 0x334A170D;
                } else {
                    // Midnight obsidian-crimson
                    innerColor = 0x705E1722;
                    midColor = 0x2E1F0910;
                }
                float rad = Math.max(w, h) * 0.48f;
                paint.setShader(new RadialGradient(
                        w * 0.5f, h * 0.48f, rad,
                        new int[]{innerColor, midColor, 0x00000000},
                        new float[]{0f, 0.48f, 1f},
                        Shader.TileMode.CLAMP));
            }
            c.drawRect(0f, 0f, w, h, paint);
        }
    }

    private static TextView makePillButton(Context ctx, String label, Palette p, boolean accentFill) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setLetterSpacing(0.10f);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        if (accentFill) {
            tv.setTextColor(p.bg);
            tv.setBackground(roundRect(p.accent, p.accent, 0, dp(ctx, 17)));
        } else {
            tv.setTextColor(p.textPrimary);
            tv.setBackground(roundRect(p.pillBg, p.cardStroke, dp(ctx, 1), dp(ctx, 17)));
        }
        return tv;
    }

    private static void updateDots(Context ctx, List<View> dots, int activeIdx, Palette p) {
        for (int i = 0; i < dots.size(); i++) {
            View d = dots.get(i);
            boolean active = (i == activeIdx);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) d.getLayoutParams();
            lp.width = dp(ctx, active ? 20 : 7);
            lp.height = dp(ctx, 7);
            d.setLayoutParams(lp);
            d.setBackground(roundRect(active ? p.accent : p.dotInactive, 0, 0, dp(ctx, 4)));
        }
    }

    private static GradientDrawable roundRect(int fill, int strokeColor, int strokePx, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fill);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        return gd;
    }

    private static boolean isPhone(Context ctx) {
        return ctx.getResources().getConfiguration().smallestScreenWidthDp < 500;
    }

    private static int dp(Context ctx, int value) {
        float density = ctx.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }

    private static int computeInSampleSize(BitmapFactory.Options opts, int reqW, int reqH) {
        int h = opts.outHeight;
        int w = opts.outWidth;
        int inSampleSize = 1;
        if (h > reqH || w > reqW) {
            int halfH = h / 2;
            int halfW = w / 2;
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2;
            }
        }
        return Math.max(1, inSampleSize);
    }

    private static final class Palette {
        final int bg;
        final int cardBg;
        final int flipTop;
        final int flipBottom;
        final int cardStroke;
        final int flipBorder;
        final int accent;
        final int accentSoft;
        final int textPrimary;
        final int textMuted;
        final int hairline;
        final int pillBg;
        final int barTrack;
        final int dotInactive;
        final int photoChipBg;

        Palette(boolean nightRed) {
            if (nightRed) {
                bg = 0xFF000000;
                cardBg = 0xFF0C0303;
                flipTop = 0xFF150505;
                flipBottom = 0xFF080202;
                cardStroke = 0xFF4D1717;
                flipBorder = 0xFFB33030;
                accent = 0xFFFF4D4D;
                accentSoft = 0xFFB33030;
                textPrimary = 0xFFFF4D4D;
                textMuted = 0xFFB33030;
                hairline = 0xFF441414;
                pillBg = 0xFF1B0606;
                barTrack = 0xFF280A0A;
                dotInactive = 0xFF4F1818;
                photoChipBg = 0xCC120303;
            } else {
                bg = 0xFF07080C;
                cardBg = 0xFF11131A;
                flipTop = 0xFF191D26;
                flipBottom = 0xFF0D0F15;
                cardStroke = 0xFF292E3A;
                flipBorder = 0xFFE5AE53;
                accent = 0xFFE5AE53;
                accentSoft = 0xFFCC7638;
                textPrimary = 0xFFF5F2EB;
                textMuted = 0xFF9399A8;
                hairline = 0xFF262B36;
                pillBg = 0xFF1B1F28;
                barTrack = 0xFF232833;
                dotInactive = 0xFF3E4554;
                photoChipBg = 0xBB0A0C12;
            }
        }
    }

    private static final class State {
        final Context ctx;
        final Palette p;
        final int initW;
        final int initH;
        final boolean nightRed;
        final Handler handler = new Handler(Looper.getMainLooper());
        boolean attached = false;
        int currentPage = 0;
        int duoPageIndex = -1;
        int photoPageIndex = -1;
        int pcPageIndex = -1;
        PcStatsView pcStatsView;
        int clockFace;
        boolean use24Hour;
        Runnable ticker;
        TextView flashPill;
        Runnable hideFlashRunnable;

        // Clock page views
        FrameLayout clockFaceHost;
        TextView clockFacePill;
        TextView clockBatteryBadge;
        TextView mainClockView;
        TextView flipHourView;
        TextView flipMinView;
        TextView mainDateView;
        TextView mainAmPmView;
        AnalogDialView analogDialView;
        MonoSecondsBarView monoSecBar;
        SolarGlowView solarGlowView;
        TextView solarPhaseView;

        // Duo independent stack views
        final List<View> duoLeftSlots = new ArrayList<>();
        final List<View> duoRightSlots = new ArrayList<>();
        final List<View> duoLeftDots = new ArrayList<>();
        final List<View> duoRightDots = new ArrayList<>();
        int duoLeftIndex = 0;
        int duoRightIndex = 0;

        TextView duoClock12View;
        TextView duoClock12SubView;
        TextView duoMiniBat1View;
        TextView duoClock24View;
        TextView duoClock24SubView;
        TextView duoMiniBat2View;
        TextView duoDayBigView;
        TextView duoDateBigView;
        TextView duoWeekMetaView;

        TextView batteryTextView;
        TextView batterySubView;
        TextView batteryTempView;
        FrameLayout batteryBarBg;
        View batteryBarFill;

        TextView ramPctView;
        TextView ramTextView;
        TextView ramAvailView;
        FrameLayout ramBarBg;
        View ramBarFill;
        TextView duoUptimeView;
        TextView focusClockView;
        TextView focusPresetBtn;
        TextView focusStartBtn;

        // Focus timer state
        boolean focusShortMode = false;
        boolean focusRunning = false;
        long focusRemainingMs = FOCUS_LONG_MS;
        long focusEndElapsedMs = 0L;

        // Photo frame state
        ImageView photoView;
        View photoVignette;
        View photoChipContainer;
        TextView photoClockView;
        TextView photoMetaView;
        View photoEmptyCard;
        final List<File> photoFiles = new ArrayList<>();
        int photoIndex = 0;
        int skippedDuplicates = 0;
        int photoScanSeq = 0;
        Bitmap currentBitmap;

        State(Context ctx, Palette p, int initW, int initH, int clockFace, boolean nightRed) {
            this.ctx = ctx;
            this.p = p;
            this.initW = initW;
            this.initH = initH;
            this.clockFace = clockFace;
            this.nightRed = nightRed;
            this.use24Hour = DateFormat.is24HourFormat(ctx);
        }

        void updatePcPageVisibility() {
            if (pcStatsView != null) {
                pcStatsView.setPageSelected(attached && currentPage == pcPageIndex);
            }
        }

        void clearClockFaceRefs() {
            mainClockView = null;
            flipHourView = null;
            flipMinView = null;
            mainDateView = null;
            mainAmPmView = null;
            analogDialView = null;
            monoSecBar = null;
            solarGlowView = null;
            solarPhaseView = null;
        }

        void refreshAll() {
            Calendar cal = Calendar.getInstance();
            Date now = cal.getTime();
            SimpleDateFormat timeFmt = new SimpleDateFormat(use24Hour ? "HH:mm" : "h:mm", Locale.getDefault());
            SimpleDateFormat hourFmt = new SimpleDateFormat(use24Hour ? "HH" : "hh", Locale.getDefault());
            SimpleDateFormat minFmt = new SimpleDateFormat("mm", Locale.getDefault());
            SimpleDateFormat dateFmt = new SimpleDateFormat("EEE, MMM d", Locale.getDefault());
            SimpleDateFormat ampmFmt = new SimpleDateFormat("a", Locale.getDefault());

            String timeStr = timeFmt.format(now);
            String dateStr = dateFmt.format(now).toUpperCase(Locale.getDefault());
            String ampmStr = use24Hour ? "24H" : ampmFmt.format(now).toUpperCase(Locale.getDefault());

            if (mainClockView != null) mainClockView.setText(timeStr);
            if (flipHourView != null) flipHourView.setText(hourFmt.format(now));
            if (flipMinView != null) flipMinView.setText(minFmt.format(now));
            if (mainDateView != null) mainDateView.setText(dateStr);
            if (mainAmPmView != null) mainAmPmView.setText(ampmStr);

            int h24 = cal.get(Calendar.HOUR_OF_DAY);
            int min = cal.get(Calendar.MINUTE);
            int sec = cal.get(Calendar.SECOND);

            if (analogDialView != null) {
                analogDialView.setTime(h24, min, sec);
            }
            if (monoSecBar != null) {
                monoSecBar.setSecond(sec);
            }
            if (solarGlowView != null) {
                solarGlowView.setHour(h24);
            }
            if (solarPhaseView != null) {
                if (h24 >= 5 && h24 < 10) {
                    solarPhaseView.setText("DAWN");
                } else if (h24 >= 10 && h24 < 17) {
                    solarPhaseView.setText("DAYLIGHT");
                } else if (h24 >= 17 && h24 < 21) {
                    solarPhaseView.setText("GOLDEN HOUR");
                } else {
                    solarPhaseView.setText("MIDNIGHT");
                }
            }

            if (duoClock12View != null) {
                duoClock12View.setText(new SimpleDateFormat("h:mm", Locale.getDefault()).format(now));
            }
            if (duoClock12SubView != null) {
                duoClock12SubView.setText(ampmFmt.format(now).toUpperCase(Locale.getDefault()) + " \u00B7 " + dateStr);
            }
            if (duoClock24View != null) {
                duoClock24View.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now));
            }
            if (duoClock24SubView != null) {
                duoClock24SubView.setText("24H \u00B7 " + dateStr);
            }
            if (duoDayBigView != null) {
                duoDayBigView.setText(new SimpleDateFormat("EEEE", Locale.getDefault())
                        .format(now).toUpperCase(Locale.getDefault()));
            }
            if (duoDateBigView != null) {
                duoDateBigView.setText(new SimpleDateFormat("MMMM d", Locale.getDefault()).format(now));
            }
            if (duoWeekMetaView != null) {
                int wk = cal.get(Calendar.WEEK_OF_YEAR);
                int doy = cal.get(Calendar.DAY_OF_YEAR);
                duoWeekMetaView.setText("WEEK " + wk + " \u00B7 DAY " + doy);
            }
            if (duoUptimeView != null) {
                long upMin = SystemClock.elapsedRealtime() / 60000L;
                long hrs = upMin / 60L;
                long mins = upMin % 60L;
                duoUptimeView.setText("UP " + hrs + "h " + mins + "m");
            }
            if (photoClockView != null) photoClockView.setText(timeStr);

            updateBattery();
            updateRam();
            updateFocusTimer();
        }

        private void updateBattery() {
            if (batteryTextView == null && clockBatteryBadge == null) return;
            try {
                Intent bat = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (bat == null) return;
                int level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int pct = (level >= 0 && scale > 0) ? Math.round((level * 100f) / scale) : -1;
                int status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                int plugged = bat.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL
                        || plugged != 0;

                if (clockBatteryBadge != null) {
                    String prefix = charging ? "\u26A1 " : "";
                    clockBatteryBadge.setText(pct >= 0 ? (prefix + pct + "%") : "--%");
                }

                String batStatusStr = (status == BatteryManager.BATTERY_STATUS_FULL) ? "FULL"
                        : (charging ? "CHARGING" : "ON BATTERY");
                String miniBat = (pct >= 0 ? (pct + "%") : "--%") + " \u00B7 " + batStatusStr;
                if (duoMiniBat1View != null) duoMiniBat1View.setText(miniBat);
                if (duoMiniBat2View != null) duoMiniBat2View.setText(miniBat);

                if (batteryTextView != null) {
                    batteryTextView.setText(pct >= 0 ? (pct + "%") : "--%");
                    batterySubView.setText(batStatusStr);
                    setBarProgress(batteryBarBg, batteryBarFill, pct < 0 ? 0f : (pct / 100f));
                }
                if (batteryTempView != null) {
                    int tempTenths = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                    int voltMv = bat.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
                    String tStr = tempTenths > 0 ? String.format(Locale.US, "%.1f\u00B0C", tempTenths / 10f) : "--\u00B0C";
                    String vStr = voltMv > 0 ? String.format(Locale.US, "%.2fV", voltMv / 1000f) : "";
                    batteryTempView.setText(vStr.isEmpty() ? tStr : (tStr + " \u00B7 " + vStr));
                }
            } catch (Throwable ignored) {
                if (batteryTextView != null) batteryTextView.setText("--%");
                if (clockBatteryBadge != null) clockBatteryBadge.setText("--%");
            }
        }

        private void updateRam() {
            if (ramTextView == null) return;
            try {
                ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
                if (am == null) return;
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                long total = Math.max(mi.totalMem, 1L);
                long used = Math.max(0L, total - mi.availMem);
                float ratio = (float) used / (float) total;
                long usedMb = used / (1024L * 1024L);
                long totalMb = total / (1024L * 1024L);
                long availMb = mi.availMem / (1024L * 1024L);
                int pct = Math.round(ratio * 100f);
                if (ramPctView != null) ramPctView.setText(pct + "%");
                ramTextView.setText(usedMb + " / " + totalMb + " MB");
                if (ramAvailView != null) ramAvailView.setText(availMb + " MB FREE");
                setBarProgress(ramBarBg, ramBarFill, ratio);
            } catch (Throwable ignored) {
                ramTextView.setText("-- MB");
            }
        }

        private void setBarProgress(final FrameLayout track, final View fill, final float ratio) {
            if (track == null || fill == null) return;
            final float clamped = Math.max(0f, Math.min(1f, ratio));
            int w = track.getWidth();
            if (w <= 0) {
                track.post(new Runnable() {
                    @Override
                    public void run() {
                        int tw = track.getWidth();
                        if (tw > 0) {
                            ViewGroup.LayoutParams lp = fill.getLayoutParams();
                            lp.width = Math.round(tw * clamped);
                            fill.setLayoutParams(lp);
                        }
                    }
                });
            } else {
                ViewGroup.LayoutParams lp = fill.getLayoutParams();
                lp.width = Math.round(w * clamped);
                fill.setLayoutParams(lp);
            }
        }

        void toggleFocusPreset() {
            focusRunning = false;
            focusShortMode = !focusShortMode;
            focusRemainingMs = focusShortMode ? FOCUS_SHORT_MS : FOCUS_LONG_MS;
            updateFocusTimer();
            rescheduleTicker();
        }

        void addFiveMinutes() {
            if (focusRunning) {
                focusEndElapsedMs += FOCUS_STEP_MS;
                focusRemainingMs = Math.max(0L, focusEndElapsedMs - SystemClock.elapsedRealtime());
            } else {
                focusRemainingMs += FOCUS_STEP_MS;
            }
            updateFocusTimer();
        }

        void resetFocusTimer() {
            focusRunning = false;
            focusRemainingMs = focusShortMode ? FOCUS_SHORT_MS : FOCUS_LONG_MS;
            updateFocusTimer();
            rescheduleTicker();
        }

        void toggleFocusRunning() {
            if (focusRunning) {
                focusRemainingMs = Math.max(0L, focusEndElapsedMs - SystemClock.elapsedRealtime());
                focusRunning = false;
            } else {
                if (focusRemainingMs <= 0L) {
                    focusRemainingMs = focusShortMode ? FOCUS_SHORT_MS : FOCUS_LONG_MS;
                }
                focusEndElapsedMs = SystemClock.elapsedRealtime() + focusRemainingMs;
                focusRunning = true;
            }
            updateFocusTimer();
            rescheduleTicker();
        }

        private void rescheduleTicker() {
            if (!attached || ticker == null) return;
            handler.removeCallbacks(ticker);
            handler.postDelayed(ticker, focusRunning ? TIMER_REFRESH_MS : IDLE_REFRESH_MS);
        }

        private void updateFocusTimer() {
            if (focusClockView == null) return;
            if (focusRunning) {
                focusRemainingMs = Math.max(0L, focusEndElapsedMs - SystemClock.elapsedRealtime());
                if (focusRemainingMs == 0L) {
                    focusRunning = false;
                }
            }
            long totalSec = (focusRemainingMs + 999L) / 1000L;
            long min = totalSec / 60L;
            long sec = totalSec % 60L;
            focusClockView.setText(String.format(Locale.US, "%02d:%02d", min, sec));
            if (focusPresetBtn != null) {
                focusPresetBtn.setText(focusShortMode ? "5m BREAK" : "25m FOCUS");
            }
            if (focusStartBtn != null) {
                focusStartBtn.setText(focusRunning ? "PAUSE" : (focusRemainingMs == 0L ? "DONE" : "START"));
            }
        }

        void onVerticalSwipe(boolean swipeUp, boolean isLeftHalf) {
            if (currentPage == 0) {
                cycleClockFace(swipeUp ? 1 : -1, swipeUp);
            } else if (currentPage == duoPageIndex) {
                if (isLeftHalf) {
                    cycleDuoStack(duoLeftSlots, duoLeftDots, true, swipeUp);
                } else {
                    cycleDuoStack(duoRightSlots, duoRightDots, false, swipeUp);
                }
            } else if (currentPage == photoPageIndex) {
                if (swipeUp) {
                    nextPhotoOrRescan();
                } else {
                    prevPhotoOrRescan();
                }
            }
        }

        private void cycleDuoStack(List<View> slots, List<View> dots, boolean isLeft, boolean swipeUp) {
            if (slots.isEmpty()) return;
            int delta = swipeUp ? 1 : -1;
            int cur = isLeft ? duoLeftIndex : duoRightIndex;
            int next = (cur + delta + slots.size()) % slots.size();
            if (isLeft) {
                duoLeftIndex = next;
            } else {
                duoRightIndex = next;
            }
            for (int i = 0; i < slots.size(); i++) {
                View s = slots.get(i);
                if (i == next) {
                    s.animate().cancel();
                    s.setVisibility(View.VISIBLE);
                    s.setAlpha(0f);
                    s.setTranslationY(dp(ctx, swipeUp ? 26 : -26));
                    s.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setDuration(160L)
                            .setInterpolator(new DecelerateInterpolator())
                            .start();
                } else {
                    s.animate().cancel();
                    s.setVisibility(View.GONE);
                }
            }
            updateVerticalDots(ctx, dots, next, p);
        }

        private void cycleClockFace(int delta, boolean slideUp) {
            if (clockFaceHost == null) return;
            clockFace = (clockFace + delta + FACE_COUNT) % FACE_COUNT;
            populateClockFace(ctx, clockFaceHost, clockFace, p, this, initW, initH);
            refreshAll();
            clockFaceHost.animate().cancel();
            clockFaceHost.setAlpha(0f);
            clockFaceHost.setTranslationY(dp(ctx, slideUp ? 36 : -36));
            clockFaceHost.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(180L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            showFlash(FACE_NAMES[clockFace].toUpperCase(Locale.US));
        }

        private void showFlash(String text) {
            if (flashPill == null) return;
            if (hideFlashRunnable != null) {
                handler.removeCallbacks(hideFlashRunnable);
            }
            flashPill.animate().cancel();
            flashPill.setText(text);
            flashPill.setAlpha(0f);
            flashPill.setVisibility(View.VISIBLE);
            flashPill.animate()
                    .alpha(1f)
                    .setDuration(120L)
                    .start();
            hideFlashRunnable = new Runnable() {
                @Override
                public void run() {
                    if (flashPill == null) return;
                    flashPill.animate()
                            .alpha(0f)
                            .setDuration(220L)
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    if (flashPill != null) {
                                        flashPill.setVisibility(View.GONE);
                                    }
                                }
                            })
                            .start();
                }
            };
            handler.postDelayed(hideFlashRunnable, 800L);
        }

        void nextPhotoOrRescan() {
            if (photoFiles.isEmpty()) {
                loadPhotoListAndShow(false);
            } else {
                photoIndex = (photoIndex + 1) % photoFiles.size();
                showCurrentPhoto();
            }
        }

        void prevPhotoOrRescan() {
            if (photoFiles.isEmpty()) {
                loadPhotoListAndShow(false);
            } else {
                photoIndex = (photoIndex - 1 + photoFiles.size()) % photoFiles.size();
                showCurrentPhoto();
            }
        }

        void loadPhotoListAndShow(final boolean advance) {
            final int seq = ++photoScanSeq;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final List<File> candidates = new ArrayList<>();
                    try {
                        File dir = new File(PHOTO_DIR_PATH);
                        if (dir.isDirectory()) {
                            File[] files = dir.listFiles();
                            if (files != null) {
                                Arrays.sort(files, new Comparator<File>() {
                                    @Override
                                    public int compare(File a, File b) {
                                        return a.getName().compareToIgnoreCase(b.getName());
                                    }
                                });
                                for (File f : files) {
                                    if (!f.isFile()) continue;
                                    String name = f.getName().toLowerCase(Locale.US);
                                    if (name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
                                            || name.endsWith(".webp") || name.endsWith(".heic")) {
                                        candidates.add(f);
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }

                    // Offline 8x8 dHash duplicate filter (Hamming distance <= 6)
                    final List<File> unique = new ArrayList<>();
                    final List<Long> hashes = new ArrayList<>();
                    int dups = 0;
                    for (File f : candidates) {
                        if (seq != photoScanSeq) {
                            return;
                        }
                        long h = computeDHash(f);
                        boolean isDup = false;
                        if (h != 0L) {
                            for (int i = 0; i < hashes.size(); i++) {
                                if (Long.bitCount(h ^ hashes.get(i)) <= 6) {
                                    isDup = true;
                                    break;
                                }
                            }
                        }
                        if (isDup) {
                            dups++;
                        } else {
                            unique.add(f);
                            if (h != 0L) {
                                hashes.add(h);
                            }
                        }
                    }

                    final int finalDups = dups;
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (seq != photoScanSeq) return;
                            photoFiles.clear();
                            photoFiles.addAll(unique);
                            skippedDuplicates = finalDups;

                            if (photoFiles.isEmpty()) {
                                photoIndex = 0;
                                recyclePhoto();
                                if (photoView != null) photoView.setVisibility(View.GONE);
                                if (photoVignette != null) photoVignette.setVisibility(View.GONE);
                                if (photoChipContainer != null) photoChipContainer.setVisibility(View.GONE);
                                if (photoEmptyCard != null) photoEmptyCard.setVisibility(View.VISIBLE);
                                return;
                            }

                            if (advance) {
                                photoIndex = (photoIndex + 1) % photoFiles.size();
                            } else if (photoIndex >= photoFiles.size()) {
                                photoIndex = 0;
                            }
                            showCurrentPhoto();
                        }
                    });
                }
            }, "StandbyPhotoScan").start();
        }

        private long computeDHash(File file) {
            Bitmap sampled = null;
            Bitmap tiny = null;
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    return 0L;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = computeInSampleSize(bounds, 64, 64);
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                sampled = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
                if (sampled == null) {
                    return 0L;
                }
                tiny = Bitmap.createScaledBitmap(sampled, 9, 8, true);
                long hash = 0L;
                int bit = 0;
                for (int y = 0; y < 8; y++) {
                    for (int x = 0; x < 8; x++) {
                        int p1 = tiny.getPixel(x, y);
                        int p2 = tiny.getPixel(x + 1, y);
                        int l1 = (((p1 >> 16) & 0xFF) * 77 + ((p1 >> 8) & 0xFF) * 150 + (p1 & 0xFF) * 29) >> 8;
                        int l2 = (((p2 >> 16) & 0xFF) * 77 + ((p2 >> 8) & 0xFF) * 150 + (p2 & 0xFF) * 29) >> 8;
                        if (l1 < l2) {
                            hash |= (1L << bit);
                        }
                        bit++;
                    }
                }
                return hash == 0L ? 1L : hash;
            } catch (Throwable ignored) {
                return 0L;
            } finally {
                if (tiny != null && tiny != sampled && !tiny.isRecycled()) {
                    tiny.recycle();
                }
                if (sampled != null && !sampled.isRecycled()) {
                    sampled.recycle();
                }
            }
        }

        private void showCurrentPhoto() {
            if (photoView == null || photoFiles.isEmpty()) return;
            File target = photoFiles.get(photoIndex);
            Bitmap decoded = decodeSampledBitmap(target, Math.min(initW, 1280), Math.min(initH, 1280));
            if (decoded == null) {
                recyclePhoto();
                photoView.setVisibility(View.GONE);
                if (photoVignette != null) photoVignette.setVisibility(View.GONE);
                if (photoChipContainer != null) photoChipContainer.setVisibility(View.GONE);
                if (photoEmptyCard != null) photoEmptyCard.setVisibility(View.VISIBLE);
                return;
            }
            Bitmap prev = currentBitmap;
            currentBitmap = decoded;
            photoView.setImageBitmap(decoded);
            if (prev != null && !prev.isRecycled()) {
                prev.recycle();
            }
            photoView.setVisibility(View.VISIBLE);
            if (photoVignette != null) photoVignette.setVisibility(View.VISIBLE);
            if (photoEmptyCard != null) photoEmptyCard.setVisibility(View.GONE);
            if (photoChipContainer != null) photoChipContainer.setVisibility(View.VISIBLE);
            if (photoMetaView != null) {
                String countStr = (photoIndex + 1) + " / " + photoFiles.size();
                if (skippedDuplicates > 0) {
                    countStr += " \u00B7 " + skippedDuplicates + " dups skipped";
                }
                photoMetaView.setText(countStr);
            }
        }

        private Bitmap decodeSampledBitmap(File file, int reqW, int reqH) {
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    return null;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = computeInSampleSize(bounds, reqW, reqH);
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            } catch (Throwable ignored) {
                return null;
            }
        }

        void recyclePhoto() {
            if (photoView != null) {
                photoView.setImageDrawable(null);
            }
            if (currentBitmap != null && !currentBitmap.isRecycled()) {
                currentBitmap.recycle();
            }
            currentBitmap = null;
        }
    }
}
