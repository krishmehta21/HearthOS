package com.cyberos.dock;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Workbench UI & lifecycle helper for the HearthOS Wi-Fi File Drop server.
 */
public class WorkbenchFileDropHelper {

    private static final String PREFS_NAME = "cyberdock";
    private static final String PREF_FD_ENABLED = "fd_enabled";

    private static final int COLOR_AMBER = 0xFFE5AE53;
    private static final int COLOR_AMBER_SOFT = 0x26E5AE53;
    private static final int COLOR_CARD_OFF = 0x1AFFFFFF;
    private static final int COLOR_BORDER_OFF = 0x28FFFFFF;
    private static final int COLOR_TEXT_MAIN = 0xFFF2ECE0;
    private static final int COLOR_TEXT_MUTED = 0xFF9B8C76;
    private static final int COLOR_BADGE_TEXT_ON = 0xFF0E1116;
    private static final int COLOR_BADGE_BG_OFF = 0x22FFFFFF;

    public static void clearOnColdBoot(Context ctx) {
        if (ctx == null) {
            return;
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(PREF_FD_ENABLED, false)
                .apply();
    }

    public static View buildSettingsRow(final Context ctx, final FileDropServer server) {
        final float density = ctx.getResources().getDisplayMetrics().density;

        final LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);

        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = Math.round(12 * density);
        int padV = Math.round(9 * density);
        row.setPadding(padH, padV, padH, padV);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);

        final TextView titleView = new TextView(ctx);
        titleView.setText("Wi-Fi File Drop");
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(titleView);

        final TextView subView = new TextView(ctx);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        textCol.addView(subView);

        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView badge = new TextView(ctx);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        int bPadH = Math.round(8 * density);
        int bPadV = Math.round(3 * density);
        badge.setPadding(bPadH, bPadV, bPadH, bPadV);
        row.addView(badge);

        container.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // QR + connection info card shown only when server is running
        final LinearLayout qrPanel = new LinearLayout(ctx);
        qrPanel.setOrientation(LinearLayout.HORIZONTAL);
        qrPanel.setGravity(Gravity.CENTER_VERTICAL);
        int qpPad = Math.round(10 * density);
        qrPanel.setPadding(qpPad, qpPad, qpPad, qpPad);
        qrPanel.setBackground(makeCard(density, 12, 0x18E5AE53, 0x44E5AE53));
        LinearLayout.LayoutParams qrPanelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qrPanelLp.topMargin = Math.round(8 * density);

        final int qrSizePx = Math.round(132 * density);
        final int qrBorderPad = Math.round(4 * density);
        final ImageView qrView = new ImageView(ctx);
        qrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrView.setPadding(qrBorderPad, qrBorderPad, qrBorderPad, qrBorderPad);
        qrView.setBackground(makeCard(density, 8, 0xFFFFFFFF, 0x00000000));
        LinearLayout.LayoutParams qrImgLp = new LinearLayout.LayoutParams(qrSizePx, qrSizePx);
        qrImgLp.rightMargin = Math.round(12 * density);
        qrPanel.addView(qrView, qrImgLp);

        LinearLayout qrInfoCol = new LinearLayout(ctx);
        qrInfoCol.setOrientation(LinearLayout.VERTICAL);

        final TextView qrUrlView = new TextView(ctx);
        qrUrlView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        qrUrlView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        qrUrlView.setTextColor(COLOR_TEXT_MAIN);
        qrInfoCol.addView(qrUrlView);

        final TextView qrPinView = new TextView(ctx);
        qrPinView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        qrPinView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        qrPinView.setTextColor(COLOR_AMBER);
        LinearLayout.LayoutParams pinLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pinLp.topMargin = Math.round(3 * density);
        qrInfoCol.addView(qrPinView, pinLp);

        final TextView qrHintView = new TextView(ctx);
        qrHintView.setText("Scan with iPhone Camera \u00B7 multi-photo ready");
        qrHintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        qrHintView.setTextColor(COLOR_TEXT_MUTED);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = Math.round(5 * density);
        qrInfoCol.addView(qrHintView, hintLp);

        qrPanel.addView(qrInfoCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        container.addView(qrPanel, qrPanelLp);

        final Bitmap[] currentQr = new Bitmap[1];

        final Runnable refreshUi = () -> {
            boolean on = server != null && server.isRunning();
            row.setBackground(makeCard(density, 12, on ? COLOR_AMBER_SOFT : COLOR_CARD_OFF, on ? COLOR_AMBER : COLOR_BORDER_OFF));
            titleView.setTextColor(on ? COLOR_TEXT_MAIN : COLOR_TEXT_MUTED);
            if (on) {
                String url = server.getUrl();
                String pin = server.getPin();
                subView.setText(url + "  \u00B7  PIN " + pin);
                subView.setTextColor(COLOR_AMBER);
                qrUrlView.setText(url);
                qrPinView.setText("PIN " + pin);

                Bitmap prev = currentQr[0];
                Bitmap next = MiniQr.render(url + "/?pin=" + pin, qrSizePx, 0xFF000000, 0xFFFFFFFF);
                qrView.setImageBitmap(next);
                currentQr[0] = next;
                if (prev != null && !prev.isRecycled()) {
                    prev.recycle();
                }
                qrPanel.setVisibility(View.VISIBLE);
            } else {
                subView.setText("Send photos or files from any browser");
                subView.setTextColor(COLOR_TEXT_MUTED);
                qrPanel.setVisibility(View.GONE);
                qrView.setImageBitmap(null);
                if (currentQr[0] != null && !currentQr[0].isRecycled()) {
                    currentQr[0].recycle();
                    currentQr[0] = null;
                }
            }
            badge.setText(on ? "ON" : "OFF");
            badge.setTextColor(on ? COLOR_BADGE_TEXT_ON : COLOR_TEXT_MUTED);
            badge.setBackground(makeCard(density, 99, on ? COLOR_AMBER : COLOR_BADGE_BG_OFF, 0x00000000));
        };

        refreshUi.run();

        row.setOnClickListener(v -> {
            if (server == null) {
                return;
            }
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            if (server.isRunning()) {
                server.stop();
                prefs.edit().putBoolean(PREF_FD_ENABLED, false).apply();
            } else {
                boolean started = server.start();
                prefs.edit().putBoolean(PREF_FD_ENABLED, started).apply();
                if (!started) {
                    String err = server.getLastError();
                    Toast.makeText(ctx, err != null ? err : "Could not start File Drop", Toast.LENGTH_SHORT).show();
                }
            }
            refreshUi.run();
        });

        return container;
    }

    private static GradientDrawable makeCard(float density, int radiusDp, int fillColor, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(radiusDp * density);
        gd.setColor(fillColor);
        if ((strokeColor >>> 24) > 0) {
            gd.setStroke(Math.max(1, Math.round(density)), strokeColor);
        }
        return gd;
    }
}
