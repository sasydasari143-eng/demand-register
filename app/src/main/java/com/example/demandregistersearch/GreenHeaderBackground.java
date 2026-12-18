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
        drawLeaves(canvas, bounds.left + 12 * density, bounds.top + 9 * density, -28);
        drawLeaves(canvas, bounds.right - 12 * density, bounds.bottom - 9 * density, 152);
    }

    private void drawLeaves(Canvas canvas, float x, float y, float angle) {
        int position = canvas.save();
        canvas.translate(x, y);
        canvas.scale(density, density);
        canvas.rotate(angle);
        paint.setColor(0xff779266);
        canvas.drawOval(-2, -4, 10, 3, paint);
        canvas.rotate(50);
        paint.setColor(0xffa4ac78);
        canvas.drawOval(-1, -3, 11, 3, paint);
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
