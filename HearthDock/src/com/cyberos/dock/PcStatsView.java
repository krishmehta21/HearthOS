package com.cyberos.dock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import org.json.JSONObject;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.util.Locale;

/**
 * Custom Canvas PC Telemetry view for Hearth Dock StandBy Hub.
 * Listens on UDP port 47800 only while visible, attached, and host-resumed.
 * Zero object allocations inside onDraw(Canvas).
 */
public final class PcStatsView extends View {

    private static final String TAG = "HearthPcStats";
    private static final int UDP_PORT = 47800;
    private static final int MAX_PACKET_BYTES = 1024;
    private static final long OFFLINE_TIMEOUT_MS = 6000L;
    private static final long LOG_THROTTLE_MS = 30000L;

    private static final String LABEL_HEADER = "PC TELEMETRY";
    private static final String LABEL_CPU = "CPU";
    private static final String LABEL_RAM = "RAM";
    private static final String LABEL_GPU = "GPU";
    private static final String LABEL_MEM = "MEMORY";
    private static final String STR_DASH = "--";
    private static final String STR_WAITING = "WAITING FOR PC";
    private static final String STR_LIVE = "LIVE \u00B7 UDP 47800";
    private static final String STR_OFFLINE = "PC offline";

    private final Context appCtx;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final byte[] recvBuf = new byte[MAX_PACKET_BYTES];

    // Pre-allocated Paints & geometry (zero allocations in onDraw)
    private final Paint bgPaint = new Paint();
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint statusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF[] cardRects = { new RectF(), new RectF(), new RectF() };
    private final RectF[] arcRects = { new RectF(), new RectF(), new RectF() };
    private float cardCornerPx;
    private float headerX;
    private float headerY;
    private float statusX;
    private float statusY;
    private boolean landscapeLayout;

    // Display state (updated only on main thread outside onDraw)
    private String statusStr = STR_WAITING;
    private String cpuValStr = STR_DASH;
    private String cpuTempStr = STR_DASH;
    private String ramValStr = STR_DASH;
    private String gpuValStr = STR_DASH;
    private String gpuTempStr = STR_DASH;
    private float cpuFrac = 0f;
    private float ramFrac = 0f;
    private float gpuFrac = 0f;

    // Lifecycle flags (main thread)
    private boolean attached = false;
    private boolean pageSelected = false;
    private boolean hostActive = true;

    // UDP listener state
    private final Object lock = new Object();
    private volatile boolean running = false;
    private Thread listenerThread;
    private DatagramSocket activeSocket;
    private long lastPacketLogMs = 0L;

    private final Runnable offlineTimeoutRunnable = new Runnable() {
        @Override
        public void run() {
            statusStr = STR_OFFLINE;
            cpuValStr = STR_DASH;
            cpuTempStr = STR_DASH;
            ramValStr = STR_DASH;
            gpuValStr = STR_DASH;
            gpuTempStr = STR_DASH;
            cpuFrac = 0f;
            ramFrac = 0f;
            gpuFrac = 0f;
            invalidate();
        }
    };

    public PcStatsView(final Context ctx, final boolean nightRed) {
        super(ctx);
        this.appCtx = ctx.getApplicationContext();

        final int bg = nightRed ? 0xFF000000 : 0xFF07080C;
        final int card = nightRed ? 0xFF0C0303 : 0xFF14171F;
        final int stroke = nightRed ? 0xFF4D1717 : 0xFF292E3A;
        final int accent = nightRed ? 0xFFFF4D4D : 0xFFE8AD57;
        final int textPrimary = nightRed ? 0xFFFF4D4D : 0xFFF5F0E7;
        final int textMuted = nightRed ? 0xFFB33030 : 0xFF8E96A4;
        final int track = nightRed ? 0xFF280A0A : 0xFF232833;

        bgPaint.setColor(bg);

        cardPaint.setStyle(Paint.Style.FILL);
        cardPaint.setColor(card);

        cardStrokePaint.setStyle(Paint.Style.STROKE);
        cardStrokePaint.setColor(stroke);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(track);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setColor(accent);

        Typeface mono = Typeface.MONOSPACE;
        headerPaint.setColor(accent);
        headerPaint.setTypeface(mono);
        headerPaint.setTextAlign(Paint.Align.LEFT);

        statusPaint.setColor(textMuted);
        statusPaint.setTypeface(mono);
        statusPaint.setTextAlign(Paint.Align.CENTER);

        cardLabelPaint.setColor(textMuted);
        cardLabelPaint.setTypeface(mono);
        cardLabelPaint.setTextAlign(Paint.Align.CENTER);

        valPaint.setColor(textPrimary);
        valPaint.setTypeface(mono);
        valPaint.setTextAlign(Paint.Align.CENTER);

        subPaint.setColor(accent);
        subPaint.setTypeface(mono);
        subPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setPageSelected(final boolean selected) {
        if (this.pageSelected != selected) {
            this.pageSelected = selected;
            updateListeningState();
        }
    }

    public void setHostActive(final boolean active) {
        if (this.hostActive != active) {
            this.hostActive = active;
            updateListeningState();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        updateListeningState();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        updateListeningState();
        mainHandler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    private void updateListeningState() {
        boolean shouldListen = attached && pageSelected && hostActive;
        if (shouldListen) {
            startListener();
        } else {
            stopListener();
        }
    }

    private void startListener() {
        synchronized (lock) {
            if (running || listenerThread != null) {
                return;
            }
            running = true;
            lastPacketLogMs = 0L;
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    runUdpLoop();
                }
            }, "HearthPcStatsUdp");
            listenerThread = t;
            t.start();
        }
        mainHandler.removeCallbacks(offlineTimeoutRunnable);
        mainHandler.postDelayed(offlineTimeoutRunnable, OFFLINE_TIMEOUT_MS);
    }

    private void stopListener() {
        mainHandler.removeCallbacks(offlineTimeoutRunnable);
        Thread toJoin;
        DatagramSocket sockToClose;
        synchronized (lock) {
            running = false;
            sockToClose = activeSocket;
            activeSocket = null;
            toJoin = listenerThread;
            listenerThread = null;
        }
        if (sockToClose != null) {
            try {
                sockToClose.close();
            } catch (Throwable ignored) {
            }
        }
        if (toJoin != null) {
            toJoin.interrupt();
            try {
                toJoin.join(250L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void runUdpLoop() {
        WifiManager.MulticastLock multicastLock = null;
        DatagramSocket socket = null;
        Log.i(TAG, "listener started");
        try {
            WifiManager wm = (WifiManager) appCtx.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                multicastLock = wm.createMulticastLock("HearthDock:PcStats");
                multicastLock.setReferenceCounted(false);
                multicastLock.acquire();
            }

            socket = new DatagramSocket(null);
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(UDP_PORT));
            synchronized (lock) {
                if (!running) {
                    socket.close();
                    return;
                }
                activeSocket = socket;
            }

            DatagramPacket packet = new DatagramPacket(recvBuf, recvBuf.length);
            while (running) {
                packet.setLength(recvBuf.length);
                socket.receive(packet);
                int len = packet.getLength();
                if (len <= 0 || len >= MAX_PACKET_BYTES) {
                    continue;
                }
                String raw = new String(recvBuf, 0, len, "UTF-8").trim();
                if (raw.isEmpty() || raw.charAt(0) != '{' || raw.charAt(raw.length() - 1) != '}') {
                    continue;
                }
                parseAndPost(raw);
            }
        } catch (Throwable t) {
            if (running) {
                Log.w(TAG, "udp listener error: " + t.getClass().getSimpleName());
            }
        } finally {
            synchronized (lock) {
                if (activeSocket == socket) {
                    activeSocket = null;
                }
                running = false;
                if (listenerThread == Thread.currentThread()) {
                    listenerThread = null;
                }
            }
            if (socket != null) {
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
            }
            if (multicastLock != null && multicastLock.isHeld()) {
                try {
                    multicastLock.release();
                } catch (Throwable ignored) {
                }
            }
            Log.i(TAG, "listener stopped");
        }
    }

    private void parseAndPost(final String jsonStr) {
        try {
            JSONObject obj = new JSONObject(jsonStr);
            if (!obj.has("cpu") || obj.isNull("cpu") || !obj.has("ram") || obj.isNull("ram")) {
                return;
            }
            double cpu = obj.getDouble("cpu");
            double ram = obj.getDouble("ram");
            if (!isValidLoad(cpu) || !isValidLoad(ram)) {
                return;
            }

            final Double cpuTemp = readOptionalTemp(obj, "cpu_temp");
            final Double gpu = readOptionalLoad(obj, "gpu");
            final Double gpuTemp = readOptionalTemp(obj, "gpu_temp");

            final float fCpu = (float) (cpu / 100.0);
            final float fRam = (float) (ram / 100.0);
            final float fGpu = gpu != null ? (float) (gpu / 100.0) : 0f;

            final String sCpu = Math.round(cpu) + "%";
            final String sCpuTemp = cpuTemp != null ? (Math.round(cpuTemp) + "\u00B0C") : STR_DASH;
            final String sRam = Math.round(ram) + "%";
            final String sGpu = gpu != null ? (Math.round(gpu) + "%") : STR_DASH;
            final String sGpuTemp = gpuTemp != null ? (Math.round(gpuTemp) + "\u00B0C") : STR_DASH;

            long now = System.currentTimeMillis();
            if (lastPacketLogMs == 0L || (now - lastPacketLogMs) >= LOG_THROTTLE_MS) {
                lastPacketLogMs = now;
                Log.i(TAG, "packet received");
            }

            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (!attached) return;
                    mainHandler.removeCallbacks(offlineTimeoutRunnable);
                    mainHandler.postDelayed(offlineTimeoutRunnable, OFFLINE_TIMEOUT_MS);

                    statusStr = STR_LIVE;
                    cpuFrac = fCpu;
                    ramFrac = fRam;
                    gpuFrac = fGpu;
                    cpuValStr = sCpu;
                    cpuTempStr = sCpuTemp;
                    ramValStr = sRam;
                    gpuValStr = sGpu;
                    gpuTempStr = sGpuTemp;
                    invalidate();
                }
            });
        } catch (Throwable ignored) {
            // Ignore malformed JSON packets silently
        }
    }

    private static boolean isValidLoad(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v) && v >= 0.0 && v <= 100.0;
    }

    private static boolean isValidTemp(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v) && v >= -20.0 && v <= 150.0;
    }

    private static Double readOptionalLoad(JSONObject obj, String key) {
        if (!obj.has(key) || obj.isNull(key)) return null;
        double v = obj.optDouble(key, Double.NaN);
        return isValidLoad(v) ? v : null;
    }

    private static Double readOptionalTemp(JSONObject obj, String key) {
        if (!obj.has(key) || obj.isNull(key)) return null;
        double v = obj.optDouble(key, Double.NaN);
        return isValidTemp(v) ? v : null;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;

        float density = getResources().getDisplayMetrics().density;
        float dp = density;
        landscapeLayout = w >= h;
        boolean compact = getResources().getConfiguration().smallestScreenWidthDp < 500;

        cardCornerPx = (compact ? 18f : 22f) * dp;
        cardStrokePaint.setStrokeWidth(Math.max(1f, 1f * dp));

        float padX = (landscapeLayout ? (compact ? 18f : 32f) : (compact ? 14f : 20f)) * dp;
        headerPaint.setTextSize((compact ? 10f : 11f) * dp);
        headerX = padX;
        headerY = (compact ? 32f : 38f) * dp;

        statusPaint.setTextSize((compact ? 10f : 11f) * dp);
        if (compact && !landscapeLayout) {
            statusPaint.setTextAlign(Paint.Align.LEFT);
            statusX = padX;
            statusY = headerY + 16f * dp;
        } else {
            statusPaint.setTextAlign(Paint.Align.CENTER);
            statusX = w * 0.5f;
            statusY = headerY;
        }

        float topY = (compact ? (landscapeLayout ? 50f : 64f) : 72f) * dp;
        float botY = h - (compact ? 38f : 54f) * dp;
        float availW = w - padX * 2f;
        float availH = Math.max(110f * dp, botY - topY);

        if (landscapeLayout) {
            float gap = (compact ? 10f : 14f) * dp;
            float cardW = (availW - gap * 2f) / 3f;
            float cardH = Math.min((compact ? 220f : 280f) * dp, availH * (compact ? 0.86f : 0.78f));
            float cy = topY + (availH - cardH) * 0.5f;
            for (int i = 0; i < 3; i++) {
                float left = padX + i * (cardW + gap);
                cardRects[i].set(left, cy, left + cardW, cy + cardH);
                float arcRad = Math.min(cardW, cardH) * 0.27f;
                float acx = left + cardW * 0.5f;
                float acy = cy + cardH * 0.50f;
                arcRects[i].set(acx - arcRad, acy - arcRad, acx + arcRad, acy + arcRad);
            }
            float strokeW = Math.max((compact ? 4.5f : 6f) * dp, cardW * 0.042f);
            trackPaint.setStrokeWidth(strokeW);
            arcPaint.setStrokeWidth(strokeW);
            cardLabelPaint.setTextSize((compact ? 10f : 11f) * dp);
            valPaint.setTextSize(Math.min((compact ? 24f : 34f) * dp, cardW * 0.16f));
            subPaint.setTextSize((compact ? 11.5f : 13f) * dp);
        } else {
            float gap = (compact ? 9f : 12f) * dp;
            float cardH = Math.min((compact ? 140f : 170f) * dp, (availH - gap * 2f) / 3f);
            float totalH = cardH * 3f + gap * 2f;
            float startY = topY + (availH - totalH) * 0.5f;
            for (int i = 0; i < 3; i++) {
                float top = startY + i * (cardH + gap);
                cardRects[i].set(padX, top, padX + availW, top + cardH);
                float arcRad = Math.min(availW * (compact ? 0.14f : 0.16f), cardH * 0.34f);
                float acx = padX + availW * 0.26f;
                float acy = top + cardH * 0.5f;
                arcRects[i].set(acx - arcRad, acy - arcRad, acx + arcRad, acy + arcRad);
            }
            float strokeW = Math.max((compact ? 4f : 5f) * dp, cardH * 0.055f);
            trackPaint.setStrokeWidth(strokeW);
            arcPaint.setStrokeWidth(strokeW);
            cardLabelPaint.setTextSize((compact ? 10f : 11f) * dp);
            valPaint.setTextSize(Math.min((compact ? 22f : 30f) * dp, cardH * 0.24f));
            subPaint.setTextSize((compact ? 11.5f : 13f) * dp);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawRect(0f, 0f, getWidth(), getHeight(), bgPaint);
        c.drawText(LABEL_HEADER, headerX, headerY, headerPaint);
        c.drawText(statusStr, statusX, statusY, statusPaint);

        drawGaugeCard(c, 0, LABEL_CPU, cpuFrac, cpuValStr, cpuTempStr);
        drawGaugeCard(c, 1, LABEL_RAM, ramFrac, ramValStr, LABEL_MEM);
        drawGaugeCard(c, 2, LABEL_GPU, gpuFrac, gpuValStr, gpuTempStr);
    }

    private void drawGaugeCard(Canvas c, int idx, String title, float frac, String valStr, String subStr) {
        RectF card = cardRects[idx];
        RectF arc = arcRects[idx];
        if (card.width() <= 0f || card.height() <= 0f) return;

        c.drawRoundRect(card, cardCornerPx, cardCornerPx, cardPaint);
        c.drawRoundRect(card, cardCornerPx, cardCornerPx, cardStrokePaint);

        c.drawArc(arc, 135f, 270f, false, trackPaint);
        if (frac > 0f) {
            float sweep = Math.min(270f, Math.max(2f, 270f * frac));
            c.drawArc(arc, 135f, sweep, false, arcPaint);
        }

        if (landscapeLayout) {
            float cx = card.centerX();
            c.drawText(title, cx, card.top + card.height() * 0.14f, cardLabelPaint);
            float valY = arc.centerY() - (valPaint.descent() + valPaint.ascent()) * 0.5f;
            c.drawText(valStr, cx, valY, valPaint);
            c.drawText(subStr, cx, card.bottom - card.height() * 0.11f, subPaint);
        } else {
            float acx = arc.centerX();
            float valY = arc.centerY() - (valPaint.descent() + valPaint.ascent()) * 0.5f;
            c.drawText(valStr, acx, valY, valPaint);

            float rightCx = card.left + card.width() * 0.68f;
            c.drawText(title, rightCx, card.centerY() - cardLabelPaint.getTextSize() * 0.6f, cardLabelPaint);
            c.drawText(subStr, rightCx, card.centerY() + subPaint.getTextSize() * 1.1f, subPaint);
        }
    }
}
