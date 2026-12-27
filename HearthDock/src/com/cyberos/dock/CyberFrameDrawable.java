package com.cyberos.dock;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Lightweight zero-allocation cyber HUD panel/tile drawable with crisp corner brackets.
 */
public class CyberFrameDrawable extends Drawable {
    private final Paint bgPaint = new Paint();
    private final Paint borderPaint = new Paint();
    private final Paint bracketPaint = new Paint();
    private final RectF rect = new RectF();
    private final float borderWidth;
    private final float bracketLen;
    private final float bracketWidth;
    private final boolean drawCorners;

    public CyberFrameDrawable(int bgColor, int borderColor, int bracketColor,
                              float borderWidth, float bracketLen, float bracketWidth,
                              boolean drawCorners) {
        this.borderWidth = borderWidth;
        this.bracketLen = bracketLen;
        this.bracketWidth = bracketWidth;
        this.drawCorners = drawCorners;

        bgPaint.setColor(bgColor);
        bgPaint.setStyle(Paint.Style.FILL);

        borderPaint.setColor(borderColor);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(borderWidth);

        bracketPaint.setColor(bracketColor);
        bracketPaint.setStyle(Paint.Style.STROKE);
        bracketPaint.setStrokeWidth(bracketWidth);
    }

    public void setColors(int bgColor, int borderColor, int bracketColor) {
        bgPaint.setColor(bgColor);
        borderPaint.setColor(borderColor);
        bracketPaint.setColor(bracketColor);
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        float pad = Math.max(borderWidth, bracketWidth) * 0.5f;
        float l = b.left + pad;
        float t = b.top + pad;
        float r = b.right - pad;
        float bt = b.bottom - pad;
        rect.set(l, t, r, bt);
        canvas.drawRect(rect, bgPaint);
        canvas.drawRect(rect, borderPaint);

        if (drawCorners) {
            float cl = Math.min(bracketLen, Math.min(rect.width(), rect.height()) * 0.28f);
            // Top-left
            canvas.drawLine(l, t, l + cl, t, bracketPaint);
            canvas.drawLine(l, t, l, t + cl, bracketPaint);
            // Top-right
            canvas.drawLine(r - cl, t, r, t, bracketPaint);
            canvas.drawLine(r, t, r, t + cl, bracketPaint);
            // Bottom-left
            canvas.drawLine(l, bt, l + cl, bt, bracketPaint);
            canvas.drawLine(l, bt - cl, l, bt, bracketPaint);
            // Bottom-right
            canvas.drawLine(r - cl, bt, r, bt, bracketPaint);
            canvas.drawLine(r, bt - cl, r, bt, bracketPaint);
        }
    }

    @Override public void setAlpha(int alpha) { bgPaint.setAlpha(alpha); borderPaint.setAlpha(alpha); bracketPaint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
