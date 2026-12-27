package com.cyberos.ideas;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Ultra-light native Idea Tracker matching Hearth Dock's dark obsidian theme.
 * Plain JSON storage (ideas.json) + ADB/agent broadcast receiver (com.cyberos.ideas.ADD).
 */
public class MainActivity extends Activity {

    private static final int BG = 0xFF08090D;
    private static final int CARD = 0xFF14171F;
    private static final int BORDER = 0xFF282E3A;
    private static final int ACCENT = 0xFFE8AD57;
    private static final int ACCENT_SOFT = 0xFF2B2214;
    private static final int TEXT = 0xFFF5F0E7;
    private static final int MUTED = 0xFF8E96A4;
    private static final int GREEN = 0xFF4BE09A;

    private static final String[] TAGS = {"All", "App", "Feature", "Cooking", "Tablet", "Random"};
    private static final String[] ADD_TAGS = {"App", "Feature", "Cooking", "Tablet", "Random"};

    private String activeFilter = "All";
    private String selectedAddTag = "App";
    private LinearLayout listHost;
    private LinearLayout filterRow;
    private TextView countTv;
    private EditText inputEt;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(BG);
        w.setNavigationBarColor(BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(22), dp(18), dp(22), dp(16));

        // Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv("Ideas", 28, ACCENT, true, true);
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        countTv = tv("0 open", 11, MUTED, true, false);
        countTv.setPadding(dp(12), dp(5), dp(12), dp(5));
        countTv.setBackground(cardBg(99, CARD, BORDER));
        hdr.addView(countTv);
        root.addView(hdr);
        root.addView(gapH(12));

        // Quick Add bar
        LinearLayout addBox = new LinearLayout(this);
        addBox.setOrientation(LinearLayout.VERTICAL);
        addBox.setPadding(dp(14), dp(12), dp(14), dp(12));
        addBox.setBackground(cardBg(18, CARD, BORDER));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);

        inputEt = new EditText(this);
        inputEt.setHint("Drop a new idea...");
        inputEt.setHintTextColor(MUTED);
        inputEt.setTextColor(TEXT);
        inputEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        inputEt.setBackground(null);
        inputEt.setSingleLine(true);
        inputRow.addView(inputEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView addBtn = tv("ADD", 11, 0xFF0D1016, true, false);
        addBtn.setPadding(dp(16), dp(9), dp(16), dp(9));
        addBtn.setBackground(cardBg(99, ACCENT, ACCENT));
        addBtn.setOnClickListener(v -> {
            String txt = inputEt.getText().toString().trim();
            if (txt.isEmpty()) return;
            IdeaStore.add(this, txt, selectedAddTag);
            inputEt.setText("");
            renderList();
        });
        inputRow.addView(gapW(10));
        inputRow.addView(addBtn);
        addBox.addView(inputRow);
        addBox.addView(gapH(8));

        // Tag selector for new idea
        LinearLayout tagPick = new LinearLayout(this);
        tagPick.setOrientation(LinearLayout.HORIZONTAL);
        buildAddTagRow(tagPick);
        addBox.addView(tagPick);

        root.addView(addBox);
        root.addView(gapH(12));

        // Filter row
        filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(filterRow);
        root.addView(gapH(10));

        // Scrollable ideas list
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listHost);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        renderFilters();
        renderList();
    }

    @Override protected void onResume() {
        super.onResume();
        renderList();
    }

    private void buildAddTagRow(LinearLayout host) {
        host.removeAllViews();
        for (String tg : ADD_TAGS) {
            boolean sel = tg.equals(selectedAddTag);
            TextView pill = tv(tg, 10, sel ? ACCENT : MUTED, true, false);
            pill.setPadding(dp(10), dp(4), dp(10), dp(4));
            pill.setBackground(cardBg(99, sel ? ACCENT_SOFT : 0x18FFFFFF, sel ? ACCENT : 0x00000000));
            pill.setOnClickListener(v -> { selectedAddTag = tg; buildAddTagRow(host); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            host.addView(pill, lp);
        }
    }

    private void renderFilters() {
        filterRow.removeAllViews();
        for (String tg : TAGS) {
            boolean act = tg.equals(activeFilter);
            TextView p = tv(tg.toUpperCase(), 9.5f, act ? 0xFF0D1016 : MUTED, true, false);
            p.setPadding(dp(11), dp(6), dp(11), dp(6));
            p.setBackground(cardBg(99, act ? ACCENT : CARD, act ? ACCENT : BORDER));
            p.setOnClickListener(v -> { activeFilter = tg; renderFilters(); renderList(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            filterRow.addView(p, lp);
        }
    }

    private void renderList() {
        listHost.removeAllViews();
        List<IdeaStore.Item> items = IdeaStore.load(this);
        int openCount = 0;
        for (IdeaStore.Item it : items) if (!it.done) openCount++;
        countTv.setText(openCount + " open");

        int shown = 0;
        for (IdeaStore.Item it : items) {
            if (!"All".equals(activeFilter) && !activeFilter.equalsIgnoreCase(it.tag)) continue;
            shown++;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            row.setBackground(cardBg(16, CARD, it.done ? 0x444BE09A : BORDER));

            TextView chk = tv(it.done ? "✓" : "", 13, 0xFF0D1016, true, false);
            chk.setGravity(Gravity.CENTER);
            chk.setBackground(cardBg(8, it.done ? GREEN : 0x00000000, it.done ? GREEN : MUTED));
            chk.setOnClickListener(v -> {
                it.done = !it.done;
                IdeaStore.save(this, items);
                renderList();
            });
            row.addView(chk, new LinearLayout.LayoutParams(dp(24), dp(24)));
            row.addView(gapW(12));

            LinearLayout tx = new LinearLayout(this);
            tx.setOrientation(LinearLayout.VERTICAL);
            TextView ttl = tv(it.title, 14, it.done ? MUTED : TEXT, !it.done, false);
            ttl.setMaxLines(3);
            ttl.setEllipsize(TextUtils.TruncateAt.END);
            tx.addView(ttl);
            tx.addView(gapH(2));
            tx.addView(tv(it.tag.toUpperCase(), 8.5f, it.done ? MUTED : ACCENT, true, false));
            row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            row.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("Delete idea?")
                        .setMessage(it.title)
                        .setPositiveButton("DELETE", (d, w) -> {
                            items.remove(it);
                            IdeaStore.save(this, items);
                            renderList();
                            Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("CANCEL", null)
                        .show();
                return true;
            });

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            listHost.addView(row, rlp);
        }

        if (shown == 0) {
            TextView empty = tv("No ideas in this tag yet.", 12.5f, MUTED, false, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(36), 0, 0);
            listHost.addView(empty);
        }
    }

    private GradientDrawable cardBg(float rDp, int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(rDp));
        g.setColor(fill);
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView tv(String s, float sp, int col, boolean bold, boolean serif) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(col);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(Typeface.create(serif ? Typeface.SERIF : Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    private View gapW(int d) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(dp(d), 1)); return v; }
    private View gapH(int d) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(d))); return v; }
    private int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
}
