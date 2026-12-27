package com.cyberos.ideas;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class IdeaStore {
    public static class Item {
        public String id;
        public String title;
        public String tag;
        public boolean done;
        public long ts;
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), "ideas.json");
    }

    public static synchronized List<Item> load(Context c) {
        List<Item> out = new ArrayList<>();
        File f = file(c);
        if (!f.exists()) {
            // Seed a couple starter ideas so the app isn't blank
            Item a = new Item();
            a.id = UUID.randomUUID().toString();
            a.title = "Local Cast v2 Google Home sync for Hearth Dock";
            a.tag = "Tablet";
            a.done = false;
            a.ts = System.currentTimeMillis();
            out.add(a);

            Item b = new Item();
            b.id = UUID.randomUUID().toString();
            b.title = "Lightweight dark/sepia reader for DRM-free EPUBs";
            b.tag = "App";
            b.done = false;
            b.ts = System.currentTimeMillis() - 1000L;
            out.add(b);
            save(c, out);
            return out;
        }
        try (FileInputStream fis = new FileInputStream(f)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            JSONArray arr = new JSONArray(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Item it = new Item();
                it.id = o.optString("id", UUID.randomUUID().toString());
                it.title = o.optString("title", "");
                it.tag = o.optString("tag", "Random");
                it.done = o.optBoolean("done", false);
                it.ts = o.optLong("ts", 0L);
                if (!it.title.trim().isEmpty()) out.add(it);
            }
        } catch (Exception ignored) {}
        return out;
    }

    public static synchronized void save(Context c, List<Item> items) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : items) {
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("title", it.title);
                o.put("tag", it.tag);
                o.put("done", it.done);
                o.put("ts", it.ts);
                arr.put(o);
            }
            try (FileOutputStream fos = new FileOutputStream(file(c))) {
                fos.write(arr.toString(2).getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}
    }

    public static synchronized void add(Context c, String title, String tag) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) return;
        List<Item> list = load(c);
        Item it = new Item();
        it.id = UUID.randomUUID().toString();
        it.title = t;
        it.tag = (tag == null || tag.trim().isEmpty()) ? "App" : tag.trim();
        it.done = false;
        it.ts = System.currentTimeMillis();
        list.add(0, it);
        save(c, list);
    }
}
