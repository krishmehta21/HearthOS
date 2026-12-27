package com.cyberos.dock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.Calendar;

/**
 * CYBER JAZZ v7.0 — Lean, GPU-friendly Canvas widgets (zero continuous animation loops!).
 * - AmbientBgView: tiny pre-baked 96x144 Bitmap (~0% GPU) with optional warmth & dynamic song tint.
 * - WaveformBadgeView: crisp static audio waveform motif (zero redraw churn).
 * - WidgetPreviewView: miniature vector previews for the Workbench Widget Library cards.
 * - OrbitalClockView: precision 60-tick dial (updates 1x/minute, 12-hour format).
 * - CoverArtView: crisp rounded album cover + subtle tinted drop-glow.
 * - RotaryKnobView: synth-style arc rotary dial (interactive drag for Volume!).
 */
public class CyberJazzWidgets {

    /** Tiny pre-baked ambient backdrop Bitmap (re-baked ONLY on theme, song, or warmth change). */
    public static class AmbientBgView extends View {
        private int baseColor = 0xFF070A0F;
        private int glowA = 0x42D9923B;
        private int glowB = 0x26206478;
        private int glowC = 0x284D2468;
        private int warmthPct = 20;
        private int glowPct = 55;
        private Bitmap baked = null;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Rect dst = new Rect();
        private String lastBakeKey = "";

        public AmbientBgView(Context ctx) { super(ctx); }

        public void setTuning(int warmth, int glow) {
            warmthPct = Math.max(0, Math.min(100, warmth));
            glowPct = Math.max(0, Math.min(100, glow));
        }

        private static int scaleAlpha(int argb, float factor) {
            int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1.6f, factor)));
            if (a > 255) a = 255;
            return (a << 24) | (argb & 0x00FFFFFF);
        }

        public void setPalette(int base, int a, int b, int c) {
            String k = "p|" + base + "|" + a + "|" + b + "|" + c + "|" + warmthPct + "|" + glowPct;
            if (k.equals(lastBakeKey) && baked != null) return;
            lastBakeKey = k;
            baseColor = base; glowA = a; glowB = b; glowC = c;
            bakePalette();
            invalidate();
        }

        /** Apple-Music-style diffused album cover backdrop baked once at 48x72 (~14 KB RAM, 0% runtime blur). */
        public void setAlbumBackdrop(String key, Bitmap art, int domColor, int domAccent) {
            String k = "a|" + key + "|" + domColor + "|" + domAccent + "|" + warmthPct + "|" + glowPct;
            if (k.equals(lastBakeKey) && baked != null) return;
            lastBakeKey = k;
            if (art == null || art.isRecycled()) {
                bakePalette();
                invalidate();
                return;
            }
            int bw = 48, bh = 72;
            Bitmap step1 = Bitmap.createScaledBitmap(art, 20, 30, true);
            Bitmap step2 = Bitmap.createScaledBitmap(step1, 8, 12, true);
            Bitmap step3 = Bitmap.createScaledBitmap(step2, bw, bh, true);
            step1.recycle();
            step2.recycle();

            if (baked == null || baked.isRecycled() || baked.getWidth() != bw || baked.getHeight() != bh) {
                baked = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            }
            Canvas c = new Canvas(baked);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            c.drawBitmap(step3, null, new Rect(0, 0, bw, bh), p);
            step3.recycle();

            float gf = 0.35f + (glowPct / 100f) * 0.9f;
            p.setShader(new RadialGradient(bw * 0.5f, bh * 0.30f, bh * 0.56f,
                    scaleAlpha((domAccent & 0x00FFFFFF) | 0x42000000, gf), 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, bw, bh, p);

            p.setShader(new LinearGradient(0, 0, 0, bh,
                    new int[]{0x8806080C, 0x5506080C, 0xB805070B, 0xEE04060A},
                    new float[]{0f, 0.36f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, bw, bh, p);
            p.setShader(null);

            if (warmthPct > 0) {
                c.drawColor(scaleAlpha(0x38281A0C, warmthPct / 100f));
            }
            invalidate();
        }

        private void bakePalette() {
            int bw = 96, bh = 144;
            if (baked == null || baked.isRecycled() || baked.getWidth() != bw) {
                baked = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            }
            Canvas c = new Canvas(baked);
            c.drawColor(baseColor);
            float gf = 0.30f + (glowPct / 100f) * 1.05f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float m = Math.max(bw, bh);
            p.setShader(new RadialGradient(bw * 0.20f, bh * 0.22f, m * 0.65f, scaleAlpha(glowA, gf), 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, bw, bh, p);
            p.setShader(new RadialGradient(bw * 0.85f, bh * 0.28f, m * 0.54f, scaleAlpha(glowB, gf), 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, bw, bh, p);
            p.setShader(new RadialGradient(bw * 0.68f, bh * 0.86f, m * 0.60f, scaleAlpha(glowC, gf), 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, bw, bh, p);
            p.setShader(null);

            if (warmthPct > 0) {
                // Subtle warm vinyl haze instead of expensive runtime grain noise
                c.drawColor(scaleAlpha(0x28321F0E, warmthPct / 100f));
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            if (baked == null || baked.isRecycled()) bakePalette();
            dst.set(0, 0, getWidth(), getHeight());
            canvas.drawBitmap(baked, null, dst, paint);
        }
    }

    /** Lightweight audio waveform bar motif — subtly breathes ONLY when music is actively playing! */
    public static class WaveformBadgeView extends View {
        private int accent = 0xFFE8AD57;
        private boolean circleFrame = true;
        private boolean active = true;
        private int phase = 0;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private static final float[] BARS = {
                0.16f, 0.28f, 0.44f, 0.26f, 0.68f, 0.92f, 0.52f, 0.78f,
                0.42f, 0.96f, 0.64f, 0.34f, 0.80f, 0.54f, 0.30f, 0.46f, 0.22f, 0.14f
        };

        public WaveformBadgeView(Context ctx, boolean circleFrame) {
            super(ctx);
            this.circleFrame = circleFrame;
        }

        public void setAccent(int c, boolean isActive) {
            if (accent == c && active == isActive) return;
            accent = c;
            active = isActive;
            invalidate();
        }

        public void stepPulse() {
            if (!active) return;
            phase = (phase + 1) % 3600;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f, cy = h * 0.5f;
            float r = Math.min(w, h) * 0.45f;

            if (circleFrame) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f);
                paint.setColor((accent & 0x00FFFFFF) | 0x30000000);
                canvas.drawCircle(cx, cy, r, paint);
                canvas.drawCircle(cx, cy, r * 0.64f, paint);
                canvas.drawLine(cx - r, cy, cx + r, cy, paint);
                canvas.drawLine(cx, cy - r, cx, cy + r, paint);
            }

            float usableW = circleFrame ? r * 1.62f : w * 0.94f;
            float maxBarH = (circleFrame ? r * 0.85f : h * 0.80f);
            float step = usableW / BARS.length;
            float barW = Math.max(2f, step * 0.48f);
            float startX = cx - usableW * 0.5f + step * 0.5f;

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(barW);

            for (int i = 0; i < BARS.length; i++) {
                float x = startX + i * step;
                float mod = active ? (0.72f + 0.28f * (float) Math.sin(phase * 0.65 + i * 0.9)) : 0.45f;
                float bh = maxBarH * Math.max(0.14f, Math.min(1f, BARS[i] * mod));
                int alpha = Math.round((active ? 150 : 85) + BARS[i] * (active ? 105 : 65));
                paint.setColor((alpha << 24) | (accent & 0x00FFFFFF));
                canvas.drawLine(x, cy - bh * 0.5f, x, cy + bh * 0.5f, paint);
            }
        }
    }

    /** Miniature vector preview cards for Workbench Widget Library (Screen 04 style). */
    public static class WidgetPreviewView extends View {
        public static final int KIND_CLOCK = 0;
        public static final int KIND_STATUS = 1;
        public static final int KIND_PLAYER = 2;
        public static final int KIND_CONTROLS = 3;
        public static final int KIND_AGENDA = 4;
        public static final int KIND_GRID = 5;

        private final int kind;
        private int accent = 0xFFE8AD57;
        private int textColor = 0xFFF4EFE6;
        private boolean enabled = true;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        public WidgetPreviewView(Context ctx, int kind) {
            super(ctx);
            this.kind = kind;
        }

        public void setStyle(int accent, int textColor, boolean enabled) {
            this.accent = accent;
            this.textColor = textColor;
            this.enabled = enabled;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f, cy = h * 0.5f;
            int acc = enabled ? accent : 0xFF6B7280;
            int soft = (acc & 0x00FFFFFF) | 0x44000000;
            int dim = 0x44FFFFFF;

            rf.set(w * 0.14f, h * 0.14f, w * 0.86f, h * 0.86f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f);
            paint.setColor(0x28FFFFFF);
            canvas.drawRoundRect(rf, 10f, 10f, paint);

            if (kind == KIND_CLOCK) {
                paint.setStyle(Paint.Style.FILL);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
                paint.setTextSize(h * 0.34f);
                paint.setColor(enabled ? textColor : 0x88FFFFFF);
                canvas.drawText("10:45", cx, cy + h * 0.08f, paint);
                paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
                paint.setTextSize(h * 0.11f);
                paint.setColor(acc);
                canvas.drawText("PM · DEC 22", cx, cy + h * 0.27f, paint);
            } else if (kind == KIND_STATUS) {
                float r = Math.min(w, h) * 0.28f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f);
                paint.setColor(soft);
                canvas.drawCircle(cx, cy, r, paint);
                paint.setStrokeWidth(2.6f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(acc);
                float[] bars = {0.3f, 0.65f, 0.9f, 0.55f, 0.85f, 0.45f, 0.72f, 0.35f};
                float sw = r * 1.4f / bars.length;
                for (int i = 0; i < bars.length; i++) {
                    float x = cx - r * 0.7f + (i + 0.5f) * sw;
                    float bh = r * 1.1f * bars[i];
                    canvas.drawLine(x, cy - bh * 0.5f, x, cy + bh * 0.5f, paint);
                }
            } else if (kind == KIND_PLAYER) {
                float pad = w * 0.22f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(soft);
                canvas.drawRoundRect(pad, h * 0.27f, pad + h * 0.28f, h * 0.55f, 5f, 5f, paint);
                paint.setStrokeWidth(2.4f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(acc);
                float[] bars = {0.25f, 0.55f, 0.85f, 0.45f, 0.95f, 0.6f, 0.35f, 0.7f, 0.3f};
                float x0 = pad + h * 0.36f;
                float span = w * 0.78f - x0;
                for (int i = 0; i < bars.length; i++) {
                    float x = x0 + i * (span / (bars.length - 1));
                    float bh = h * 0.22f * bars[i];
                    canvas.drawLine(x, h * 0.41f - bh * 0.5f, x, h * 0.41f + bh * 0.5f, paint);
                }
                paint.setColor(dim);
                paint.setStrokeWidth(2.2f);
                canvas.drawLine(pad, h * 0.70f, w * 0.78f, h * 0.70f, paint);
                paint.setColor(acc);
                canvas.drawLine(pad, h * 0.70f, w * 0.54f, h * 0.70f, paint);
                canvas.drawCircle(w * 0.54f, h * 0.70f, 4.5f, paint);
            } else if (kind == KIND_CONTROLS) {
                paint.setStyle(Paint.Style.FILL);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
                paint.setTextSize(h * 0.30f);
                paint.setColor(enabled ? textColor : 0x88FFFFFF);
                canvas.drawText("25:00", cx, cy + h * 0.03f, paint);
                paint.setColor(acc);
                canvas.drawRoundRect(cx - w * 0.16f, cy + h * 0.14f, cx + w * 0.16f, cy + h * 0.30f, 8f, 8f, paint);
                paint.setTextSize(h * 0.09f);
                paint.setColor(0xFF0E1116);
                canvas.drawText("START", cx, cy + h * 0.255f, paint);
            } else if (kind == KIND_AGENDA) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(3.5f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(acc);
                canvas.drawLine(w * 0.25f, h * 0.30f, w * 0.25f, h * 0.48f, paint);
                paint.setColor(0xFF9E8CA0);
                canvas.drawLine(w * 0.25f, h * 0.56f, w * 0.25f, h * 0.72f, paint);
                paint.setStrokeWidth(2.6f);
                paint.setColor(enabled ? textColor : 0x66FFFFFF);
                canvas.drawLine(w * 0.32f, h * 0.35f, w * 0.68f, h * 0.35f, paint);
                canvas.drawLine(w * 0.32f, h * 0.62f, w * 0.60f, h * 0.62f, paint);
                paint.setColor(dim);
                canvas.drawLine(w * 0.32f, h * 0.44f, w * 0.56f, h * 0.44f, paint);
                canvas.drawLine(w * 0.32f, h * 0.70f, w * 0.50f, h * 0.70f, paint);
            } else {
                paint.setStyle(Paint.Style.FILL);
                float cw = w * 0.13f, ch = h * 0.20f, gapX = w * 0.04f, gapY = h * 0.08f;
                float startX = cx - (cw * 3 + gapX * 2) * 0.5f;
                float startY = cy - (ch * 2 + gapY) * 0.5f;
                for (int r = 0; r < 2; r++) {
                    for (int c = 0; c < 3; c++) {
                        float x = startX + c * (cw + gapX);
                        float y = startY + r * (ch + gapY);
                        paint.setColor((r == 0 && c == 0) ? acc : soft);
                        canvas.drawRoundRect(x, y, x + cw, y + ch, 5f, 5f, paint);
                    }
                }
            }
        }
    }

    /** Orbital precision clock dial — updates once per minute (zero continuous redraw!). */
    public static class OrbitalClockView extends View {
        private int accent = 0xFFE8AD57;
        private int haloTint = 0x552E7FB0;
        private int textMain = 0xFFF4EFE6;
        private int textMuted = 0xFF939DAB;
        private String subLabel = "BAT 50%";
        private int lastMinKey = -1;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path tri = new Path();
        private final RectF rim = new RectF();

        public OrbitalClockView(Context ctx) { super(ctx); }

        public void setTheme(int accent, int haloTint, int textMain, int textMuted) {
            this.accent = accent; this.haloTint = haloTint;
            this.textMain = textMain; this.textMuted = textMuted;
            lastMinKey = -1;
            invalidate();
        }

        public void setSubLabel(String s) {
            if (s != null && !s.equals(subLabel)) { subLabel = s; invalidate(); }
        }

        public void refreshIfMinuteChanged() {
            Calendar cal = Calendar.getInstance();
            int key = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
            if (key != lastMinKey) { lastMinKey = key; invalidate(); }
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f, cy = h * 0.5f;
            float r = Math.min(w, h) * 0.44f;

            Calendar cal = Calendar.getInstance();
            int hh24 = cal.get(Calendar.HOUR_OF_DAY);
            int hh12 = cal.get(Calendar.HOUR);
            if (hh12 == 0) hh12 = 12;
            int mm = cal.get(Calendar.MINUTE);
            String ampm = hh24 < 12 ? "AM" : "PM";
            lastMinKey = hh24 * 60 + mm;

            paint.setShader(new RadialGradient(cx - r * 0.16f, cy + r * 0.08f, r * 0.92f,
                    haloTint, 0x00000000, Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, r * 0.9f, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, r * 0.015f));
            paint.setColor(0x33FFFFFF);
            canvas.drawCircle(cx, cy, r * 0.72f, paint);

            paint.setStrokeWidth(Math.max(2f, r * 0.022f));
            paint.setColor((accent & 0x00FFFFFF) | 0x66000000);
            rim.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f);
            canvas.drawArc(rim, 125f, 120f, false, paint);

            for (int i = 0; i < 60; i++) {
                double ang = Math.toRadians(i * 6.0 - 90.0);
                boolean major = (i % 15 == 0);
                boolean mid = (i % 5 == 0);
                if (!major) {
                    float r0 = r * (mid ? 0.91f : 0.94f);
                    float r1 = r * 0.98f;
                    paint.setStrokeWidth(mid ? 2f : 1.2f);
                    paint.setColor(mid ? ((textMuted & 0x00FFFFFF) | 0xAA000000) : 0x44FFFFFF);
                    canvas.drawLine(cx + (float) Math.cos(ang) * r0, cy + (float) Math.sin(ang) * r0,
                            cx + (float) Math.cos(ang) * r1, cy + (float) Math.sin(ang) * r1, paint);
                } else {
                    float tip = r * 0.88f, base = r * 0.98f, spread = 0.055f;
                    tri.reset();
                    tri.moveTo(cx + (float) Math.cos(ang) * tip, cy + (float) Math.sin(ang) * tip);
                    tri.lineTo(cx + (float) Math.cos(ang - spread) * base, cy + (float) Math.sin(ang - spread) * base);
                    tri.lineTo(cx + (float) Math.cos(ang + spread) * base, cy + (float) Math.sin(ang + spread) * base);
                    tri.close();
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(textMain);
                    canvas.drawPath(tri, paint);
                    paint.setStyle(Paint.Style.STROKE);
                }
            }

            double mAng = Math.toRadians(mm * 6.0 - 90.0);
            float mx = cx + (float) Math.cos(mAng) * (r * 0.72f);
            float my = cy + (float) Math.sin(mAng) * (r * 0.72f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((accent & 0x00FFFFFF) | 0x44000000);
            canvas.drawCircle(mx, my, Math.max(8f, r * 0.075f), paint);
            paint.setColor(accent);
            canvas.drawCircle(mx, my, Math.max(3.5f, r * 0.032f), paint);

            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(textMain);
            paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            float ts = r * 0.56f;
            paint.setTextSize(ts);
            canvas.drawText(String.valueOf(hh12), cx, cy - ts * 0.08f, paint);
            paint.setColor(accent);
            canvas.drawText(String.format("%02d", mm), cx, cy + ts * 0.74f, paint);

            paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            paint.setTextSize(Math.max(10f, r * 0.11f));
            paint.setColor(textMuted);
            canvas.drawText(ampm + " · " + subLabel, cx, cy + r * 0.64f, paint);
        }
    }

    /** Gallery-clean rounded album art cover with subtle tinted glow + vinyl disc peek when playing! */
    public static class CoverArtView extends View {
        private Bitmap art = null;
        private int accent = 0xFFE8AD57;
        private float cornerRatio = 0.08f;
        private boolean playing = false;
        private boolean vinylEnabled = true;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF rect = new RectF();
        private final Path clip = new Path();

        public CoverArtView(Context ctx) { super(ctx); }
        public void setCornerRatio(float r) { cornerRatio = r; invalidate(); }
        public void setVinylEnabled(boolean en) { if (vinylEnabled != en) { vinylEnabled = en; invalidate(); } }
        public void setPlaying(boolean p) { if (playing != p) { playing = p; invalidate(); } }

        public void setArt(Bitmap b, int acc) {
            if (art == b && accent == acc) return;
            art = b;
            accent = acc;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            boolean showVinyl = vinylEnabled && playing && art != null && !art.isRecycled() && Math.min(w, h) >= 120;
            float sz = Math.min(w, h) * (showVinyl ? 0.80f : 0.92f);
            float left = showVinyl ? (w - sz) * 0.24f : (w - sz) * 0.5f;
            float top = (h - sz) * 0.5f;
            float rad = sz * cornerRatio;
            rect.set(left, top, left + sz, top + sz);

            // Richer color-matched radial glow halo behind cover art
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(w * 0.5f, h * 0.54f, Math.min(w, h) * 0.72f,
                    (accent & 0x00FFFFFF) | (playing ? 0x6E000000 : 0x48000000), 0x00000000, Shader.TileMode.CLAMP));
            canvas.drawCircle(w * 0.5f, h * 0.54f, Math.min(w, h) * 0.72f, paint);
            paint.setShader(new RadialGradient(left + sz * 0.5f, top + sz * 0.98f, sz * 0.52f,
                    0xAA000000, 0x00000000, Shader.TileMode.CLAMP));
            canvas.drawOval(left - sz * 0.05f, top + sz * 0.80f, left + sz * 1.05f, top + sz * 1.15f, paint);
            paint.setShader(null);

            // Peekaboo vinyl record sliding out from behind the right edge of the sleeve!
            if (showVinyl) {
                float vr = sz * 0.46f;
                float vcx = left + sz * 0.84f;
                float vcy = top + sz * 0.5f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF0A0B0E);
                canvas.drawCircle(vcx, vcy, vr, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f);
                paint.setColor(0x28FFFFFF);
                canvas.drawCircle(vcx, vcy, vr * 0.96f, paint);
                canvas.drawCircle(vcx, vcy, vr * 0.82f, paint);
                canvas.drawCircle(vcx, vcy, vr * 0.68f, paint);
                canvas.drawCircle(vcx, vcy, vr * 0.54f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(accent);
                canvas.drawCircle(vcx, vcy, vr * 0.30f, paint);
                paint.setColor(0xFF0A0B0E);
                canvas.drawCircle(vcx, vcy, vr * 0.07f, paint);
            }

            if (art != null && !art.isRecycled()) {
                canvas.save();
                clip.reset();
                clip.addRoundRect(rect, rad, rad, Path.Direction.CW);
                canvas.clipPath(clip);
                canvas.drawBitmap(art, null, rect, paint);
                canvas.restore();
            } else {
                paint.setShader(new LinearGradient(left, top, left + sz, top + sz,
                        0xFF1A1F28, 0xFF0E1218, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, rad, rad, paint);
                paint.setShader(null);
                float cx = w * 0.5f, cy = h * 0.5f, vr = sz * 0.34f;
                paint.setColor(0xFF080A0E);
                canvas.drawCircle(cx, cy, vr, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f);
                paint.setColor(0x28FFFFFF);
                canvas.drawCircle(cx, cy, vr * 0.80f, paint);
                canvas.drawCircle(cx, cy, vr * 0.60f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(accent);
                canvas.drawCircle(cx, cy, vr * 0.32f, paint);
                paint.setColor(0xFF080A0E);
                canvas.drawCircle(cx, cy, vr * 0.08f, paint);
            }

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f);
            paint.setColor(0x38FFFFFF);
            canvas.drawRoundRect(rect, rad, rad, paint);
        }
    }

    /** Hardware rotary knob dial (interactive drag for Volume!). */
    public static class RotaryKnobView extends View {
        public interface OnKnobChange { void onChange(float value); }

        private float value = 0.5f;
        private String label = "VOL";
        private String readout = "50%";
        private int accent = 0xFFE8AD57;
        private OnKnobChange listener;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();

        public RotaryKnobView(Context ctx, String label) { super(ctx); this.label = label; }
        public void setOnKnobChange(OnKnobChange l) { this.listener = l; }
        public void setAccent(int c) { if (accent != c) { accent = c; invalidate(); } }
        public void setState(float v, String r) {
            float nv = Math.max(0f, Math.min(1f, v));
            if (Math.abs(nv - value) < 0.005f && r.equals(readout)) return;
            value = nv; readout = r; invalidate();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (listener == null) return super.onTouchEvent(e);
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                float cx = getWidth() * 0.5f, cy = getHeight() * 0.42f;
                double ang = Math.toDegrees(Math.atan2(e.getY() - cy, e.getX() - cx));
                if (ang < 0) ang += 360.0;
                if (ang < 90) ang += 360.0;
                float nv = Math.max(0f, Math.min(1f, (float) ((ang - 135.0) / 270.0)));
                value = nv;
                listener.onChange(nv);
                invalidate();
                return true;
            }
            return true;
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f, cy = h * 0.40f;
            float rad = Math.min(w * 0.34f, h * 0.31f);
            float sw = Math.max(3.5f, rad * 0.2f);
            arc.set(cx - rad, cy - rad, cx + rad, cy + rad);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0x28FFFFFF);
            canvas.drawArc(arc, 135f, 270f, false, paint);
            paint.setColor(accent);
            canvas.drawArc(arc, 135f, 270f * value, false, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF141922);
            canvas.drawCircle(cx, cy, rad * 0.72f, paint);

            double na = Math.toRadians(135.0 + value * 270.0);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, rad * 0.1f));
            paint.setColor(0xFFF4EFE6);
            canvas.drawLine(cx + (float) Math.cos(na) * rad * 0.22f, cy + (float) Math.sin(na) * rad * 0.22f,
                    cx + (float) Math.cos(na) * rad * 0.66f, cy + (float) Math.sin(na) * rad * 0.66f, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            paint.setTextSize(Math.max(10f, h * 0.15f));
            paint.setColor(0xFFF4EFE6);
            canvas.drawText(readout, cx, h * 0.79f, paint);
            paint.setTextSize(Math.max(8f, h * 0.11f));
            paint.setColor(0xFF8C96A5);
            canvas.drawText(label, cx, h * 0.94f, paint);
        }
    }
}
