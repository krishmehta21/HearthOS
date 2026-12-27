package com.cyberos.dock;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;

import java.util.List;

/**
 * Lightweight NotificationListenerService for live Spotify MediaSession access.
 * Caches scaled album art + extracted dominant colors by track key so zero Bitmaps
 * are allocated between song changes.
 */
public class MediaBridgeService extends NotificationListenerService {

    public static class TrackInfo {
        public String pkg = "";
        public String title = "";
        public String artist = "";
        public String album = "";
        public Bitmap art = null;
        public int domColor = 0;      // 0 = none (use theme default)
        public int domAccent = 0;
        public boolean isPlaying = false;
        public long positionMs = 0L;
        public long durationMs = 0L;
        public boolean hasSession = false;
        public String trackKey = "";
    }

    private static volatile MediaBridgeService instance;

    // Single-slot cache: only re-scales bitmap & computes palette on song change!
    private static String cachedKey = "";
    private static Bitmap cachedArt = null;
    private static int cachedDom = 0;
    private static int cachedAccent = 0;
    private static int cachedRawGen = 0;

    @Override public void onListenerConnected() { super.onListenerConnected(); instance = this; }
    @Override public void onListenerDisconnected() { super.onListenerDisconnected(); if (instance == this) instance = null; }
    public static boolean isConnected() { return instance != null; }

    private static MediaController pickController(Context ctx) {
        if (ctx == null) return null;
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return null;
            ComponentName cn = new ComponentName(ctx, MediaBridgeService.class);
            List<MediaController> list = msm.getActiveSessions(cn);
            if (list == null || list.isEmpty()) return null;

            MediaController spotify = null, playing = null;
            for (MediaController mc : list) {
                PlaybackState ps = mc.getPlaybackState();
                boolean isPlay = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
                if ("com.spotify.music".equals(mc.getPackageName())) {
                    if (isPlay) return mc;
                    spotify = mc;
                }
                if (isPlay && playing == null) playing = mc;
            }
            if (spotify != null) return spotify;
            if (playing != null) return playing;
            return list.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    public static TrackInfo query(Context ctx) {
        TrackInfo info = new TrackInfo();
        MediaController mc = pickController(ctx);
        if (mc == null) {
            return info;
        }

        info.hasSession = true;
        info.pkg = mc.getPackageName() != null ? mc.getPackageName() : "";

        MediaMetadata mm = mc.getMetadata();
        if (mm != null) {
            CharSequence t = mm.getText(MediaMetadata.METADATA_KEY_TITLE);
            CharSequence a = mm.getText(MediaMetadata.METADATA_KEY_ARTIST);
            CharSequence al = mm.getText(MediaMetadata.METADATA_KEY_ALBUM);
            info.title = t != null ? t.toString() : "";
            info.artist = a != null ? a.toString() : "";
            info.album = al != null ? al.toString() : "";
            info.durationMs = Math.max(0L, mm.getLong(MediaMetadata.METADATA_KEY_DURATION));

            String key = info.pkg + "|" + info.title + "|" + info.artist + "|" + info.durationMs;
            info.trackKey = key;

            if (!key.equals(cachedKey) || (cachedArt == null && !info.title.isEmpty())) {
                Bitmap bmp = mm.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (bmp == null) bmp = mm.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (bmp != null) {
                    cachedKey = key;
                    cachedArt = scaleArt(bmp, 360);
                    int[] pal = extractPalette(cachedArt);
                    cachedDom = pal[0];
                    cachedAccent = pal[1];
                } else if (!key.equals(cachedKey)) {
                    cachedKey = key;
                    cachedArt = null;
                    cachedDom = 0;
                    cachedAccent = 0;
                }
            }
            info.art = cachedArt;
            info.domColor = cachedDom;
            info.domAccent = cachedAccent;
        }

        PlaybackState ps = mc.getPlaybackState();
        if (ps != null) {
            info.isPlaying = (ps.getState() == PlaybackState.STATE_PLAYING);
            long pos = ps.getPosition();
            if (info.isPlaying && ps.getLastPositionUpdateTime() > 0) {
                long delta = SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime();
                pos += Math.round(delta * Math.max(0.5f, ps.getPlaybackSpeed()));
            }
            if (info.durationMs > 0) pos = Math.min(pos, info.durationMs);
            info.positionMs = Math.max(0L, pos);
        }
        return info;
    }

    private static Bitmap scaleArt(Bitmap src, int maxPx) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= maxPx && h <= maxPx) return src.copy(Bitmap.Config.ARGB_8888, false);
        float sc = maxPx / (float) Math.max(w, h);
        return Bitmap.createScaledBitmap(src, Math.max(1, Math.round(w * sc)), Math.max(1, Math.round(h * sc)), true);
    }

    /** Samples a tiny 10x10 thumbnail once per song to derive rich ambient gradient colors. */
    private static int[] extractPalette(Bitmap src) {
        try {
            Bitmap tiny = Bitmap.createScaledBitmap(src, 10, 10, true);
            long rSum = 0, gSum = 0, bSum = 0;
            int count = 0;
            int bestColor = 0;
            float bestSat = -1f;
            float[] hsv = new float[3];
            for (int y = 0; y < 10; y++) {
                for (int x = 0; x < 10; x++) {
                    int c = tiny.getPixel(x, y);
                    int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                    rSum += r; gSum += g; bSum += b; count++;
                    Color.RGBToHSV(r, g, b, hsv);
                    float score = hsv[1] * (0.4f + 0.6f * hsv[2]);
                    if (hsv[2] > 0.22f && score > bestSat) {
                        bestSat = score;
                        bestColor = c;
                    }
                }
            }
            tiny.recycle();
            int avg = Color.rgb((int) (rSum / count), (int) (gSum / count), (int) (bSum / count));
            // Darken avg gently for deep cinematic ambient backdrop
            Color.colorToHSV(bestSat > 0.18f ? bestColor : avg, hsv);
            float h = hsv[0];
            float s = Math.min(0.65f, Math.max(0.28f, hsv[1]));
            int domBg = Color.HSVToColor(new float[]{h, s, 0.28f});
            int domAcc = Color.HSVToColor(new float[]{h, Math.min(0.75f, Math.max(0.35f, hsv[1])), 0.88f});
            return new int[]{domBg, domAcc};
        } catch (Exception e) {
            return new int[]{0, 0};
        }
    }

    public static boolean togglePlayPause(Context ctx) {
        MediaController mc = pickController(ctx);
        if (mc == null) return false;
        PlaybackState ps = mc.getPlaybackState();
        if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) mc.getTransportControls().pause();
        else mc.getTransportControls().play();
        return true;
    }

    public static boolean skipNext(Context ctx) {
        MediaController mc = pickController(ctx);
        if (mc == null) return false;
        mc.getTransportControls().skipToNext();
        return true;
    }

    public static boolean skipPrev(Context ctx) {
        MediaController mc = pickController(ctx);
        if (mc == null) return false;
        mc.getTransportControls().skipToPrevious();
        return true;
    }

    public static boolean seekTo(Context ctx, long ms) {
        MediaController mc = pickController(ctx);
        if (mc == null) return false;
        mc.getTransportControls().seekTo(Math.max(0L, ms));
        return true;
    }
}
