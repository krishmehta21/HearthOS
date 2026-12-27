package com.cyberos.dock;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Featherweight, zero-dependency LRCLIB synced lyrics client.
 * - Fetches ONCE per song change on a single background thread.
 * - Keeps a tiny 12-track in-memory LRU cache (zero disk/DB churn).
 * - Parses standard LRC [mm:ss.xx] timestamps; hides cleanly if unavailable.
 */
public class LyricsBridge {

    public static class Line {
        public final long timeMs;
        public final String text;
        public Line(long timeMs, String text) {
            this.timeMs = timeMs;
            this.text = text;
        }
    }

    public static class Result {
        public final List<Line> synced = new ArrayList<>();
        public final boolean found;
        public Result(boolean found) { this.found = found; }
    }

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Pattern LRC_LINE = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?\\](.*)");
    private static final Map<String, Result> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Result> e) { return size() > 12; }
    };
    private static String inflightKey = "";

    public interface Callback { void onReady(String key); }

    public static Result getCached(String title, String artist) {
        String key = keyOf(title, artist);
        synchronized (CACHE) { return CACHE.get(key); }
    }

    public static void ensureLoaded(String title, String artist, Callback cb) {
        String t = clean(title);
        String a = clean(artist);
        if (t.isEmpty()) return;
        String key = keyOf(t, a);
        synchronized (CACHE) {
            if (CACHE.containsKey(key) || key.equals(inflightKey)) return;
            inflightKey = key;
        }
        EXEC.execute(() -> {
            Result res = fetch(t, a);
            synchronized (CACHE) {
                CACHE.put(key, res);
                if (key.equals(inflightKey)) inflightKey = "";
            }
            if (cb != null) cb.onReady(key);
        });
    }

    public static String lineAt(Result r, long posMs) {
        if (r == null || !r.found || r.synced.isEmpty()) return "";
        String best = "";
        for (int i = 0; i < r.synced.size(); i++) {
            Line l = r.synced.get(i);
            if (l.timeMs <= posMs + 300L) best = l.text;
            else break;
        }
        return best;
    }

    private static Result fetch(String title, String artist) {
        HttpURLConnection conn = null;
        try {
            String qs = "track_name=" + URLEncoder.encode(title, "UTF-8");
            if (!artist.isEmpty()) qs += "&artist_name=" + URLEncoder.encode(artist, "UTF-8");
            URL url = new URL("https://lrclib.net/api/get?" + qs);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "HearthDock/13.0");
            if (conn.getResponseCode() != 200) return new Result(false);

            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            br.close();

            JSONObject obj = new JSONObject(sb.toString());
            String synced = obj.optString("syncedLyrics", "");
            if (synced == null || synced.trim().isEmpty() || "null".equals(synced)) {
                return new Result(false);
            }
            Result r = new Result(true);
            for (String row : synced.split("\\r?\\n")) {
                Matcher m = LRC_LINE.matcher(row.trim());
                if (m.matches()) {
                    long min = Long.parseLong(m.group(1));
                    long sec = Long.parseLong(m.group(2));
                    String msStr = m.group(3);
                    long ms = 0;
                    if (msStr != null) {
                        if (msStr.length() == 1) ms = Long.parseLong(msStr) * 100L;
                        else if (msStr.length() == 2) ms = Long.parseLong(msStr) * 10L;
                        else ms = Long.parseLong(msStr.substring(0, 3));
                    }
                    String txt = m.group(4) != null ? m.group(4).trim() : "";
                    if (!txt.isEmpty()) r.synced.add(new Line((min * 60L + sec) * 1000L + ms, txt));
                }
            }
            return r.synced.isEmpty() ? new Result(false) : r;
        } catch (Exception ignored) {
            return new Result(false);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String clean(String s) {
        if (s == null) return "";
        String out = s.trim();
        // Strip common trailing Spotify clutter like "(feat. ...)" or " - Remastered"
        int feat = out.toLowerCase().indexOf(" (feat.");
        if (feat > 0) out = out.substring(0, feat);
        int comma = out.indexOf(',');
        if (comma > 0) out = out.substring(0, comma);
        return out.trim();
    }

    private static String keyOf(String title, String artist) {
        return (clean(title) + "|" + clean(artist)).toLowerCase();
    }
}
