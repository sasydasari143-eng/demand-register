package com.example.demandregistersearch;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

final class GreenHeaderBackground extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final boolean dark;

    GreenHeaderBackground(float density, boolean dark) {
        this.density = density;
        this.dark = dark;
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        float corner = 16 * density;
        paint.setColor(dark ? 0xff173a2b : 0xff204730);
        canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, corner, corner, paint);
        int clip = canvas.save();
        android.graphics.Path outline = new android.graphics.Path();
        outline.addRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom,
                corner, corner, android.graphics.Path.Direction.CW);
        canvas.clipPath(outline);
        drawLeaves(canvas, bounds.left + 4 * density, bounds.top + 4 * density, 20);
        drawLeaves(canvas, bounds.right - 4 * density, bounds.bottom - 4 * density, 200);
        canvas.restoreToCount(clip);
    }

    private void drawLeaves(Canvas canvas, float x, float y, float angle) {
        int position = canvas.save();
        canvas.translate(x, y);
        canvas.scale(density, density);
        canvas.rotate(angle);
        paint.setColor(0xff9ca96d);
        paint.setStrokeWidth(1.1f);
        canvas.drawLine(0, 0, 35, 0, paint);
        for (int index = 0; index < 4; index++) {
            float offset = 3 + index * 7;
            float length = 13 - index;
            drawLeaf(canvas, offset, -38, length, 0xff839861);
            drawLeaf(canvas, offset, 34, length - 1, 0xffa7af77);
        }
        drawLeaf(canvas, 28, -8, 11, 0xffb5ba7f);
        canvas.restoreToCount(position);
    }

    private void drawLeaf(Canvas canvas, float x, float angle, float length, int color) {
        int position = canvas.save();
        canvas.translate(x, 0);
        canvas.rotate(angle);
        paint.setColor(color);
        canvas.drawOval(0, -2.4f, length, 2.4f, paint);
        canvas.restoreToCount(position);
    }

    @Override public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
