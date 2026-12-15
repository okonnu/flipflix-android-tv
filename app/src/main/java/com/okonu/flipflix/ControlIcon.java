package com.okonu.flipflix;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** Small native control glyphs, drawn at the device's density. */
final class ControlIcon extends Drawable {
    private final String name;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private android.content.res.ColorStateList tint;

    ControlIcon(String name, int color) {
        this.name = name;
        paint.setColor(color);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void color(int color) { paint.setColor(color); invalidateSelf(); }
    void tint(android.content.res.ColorStateList colors) { tint = colors; onStateChange(getState()); }
    @Override public boolean isStateful() { return tint != null; }
    @Override protected boolean onStateChange(int[] state) {
        if (tint == null) return false;
        color(tint.getColorForState(state, tint.getDefaultColor())); return true;
    }

    private void line(Canvas canvas, float... points) {
        Path path = new Path();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        canvas.drawPath(path, paint);
    }

    @Override public void draw(Canvas canvas) {
        canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        canvas.scale(getBounds().width() / 24f, getBounds().height() / 24f);
        paint.setStyle(Paint.Style.STROKE);
        if (name.equals("close")) {
            line(canvas, 6, 6, 18, 18); line(canvas, 18, 6, 6, 18);
        } else if (name.equals("check")) {
            line(canvas, 4, 12, 9, 17, 20, 6);
        } else if (name.equals("download")) {
            line(canvas, 12, 3, 12, 16); line(canvas, 7, 11, 12, 16, 17, 11); line(canvas, 4, 17, 4, 21, 20, 21, 20, 17);
        } else if (name.equals("web")) {
            canvas.drawCircle(12, 12, 9, paint); canvas.drawOval(8, 3, 16, 21, paint); line(canvas, 3, 12, 21, 12);
        } else if (name.equals("screen")) {
            canvas.drawRoundRect(2, 4, 22, 18, 2, 2, paint); line(canvas, 8, 22, 16, 22); line(canvas, 12, 18, 12, 22);
        } else if (name.equals("play")) {
            paint.setStyle(Paint.Style.FILL);
            line(canvas, 7, 4, 21, 12, 7, 20, 7, 4);
        } else if (name.equals("pause")) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRect(5, 4, 9, 20, paint); canvas.drawRect(15, 4, 19, 20, paint);
        } else if (name.equals("rewind") || name.equals("forward")) {
            boolean back = name.equals("rewind");
            canvas.drawArc(3, 4, 21, 22, back ? 205 : 335, 265, false, paint);
            if (back) line(canvas, 3, 4, 3, 10, 9, 10); else line(canvas, 15, 10, 21, 10, 21, 4);
            paint.setStyle(Paint.Style.FILL); paint.setTextSize(8); paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("10", 12, 16, paint);
        } else if (name.equals("volume") || name.equals("muted")) {
            line(canvas, 3, 9, 7, 9, 12, 5, 12, 19, 7, 15, 3, 15, 3, 9);
            if (name.equals("muted")) { line(canvas, 16, 9, 22, 15); line(canvas, 22, 9, 16, 15); }
            else { canvas.drawArc(11, 5, 23, 19, -65, 130, false, paint); canvas.drawArc(11, 8, 18, 16, -65, 130, false, paint); }
        } else if (name.equals("subtitles")) {
            line(canvas, 3, 4, 21, 4, 21, 18, 13, 18, 9, 22, 9, 18, 3, 18, 3, 4);
            line(canvas, 6, 9, 10, 9); line(canvas, 14, 9, 18, 9); line(canvas, 6, 13, 18, 13);
        } else if (name.equals("quality")) {
            canvas.drawRoundRect(2, 4, 22, 20, 2, 2, paint);
            paint.setStyle(Paint.Style.FILL); paint.setTextSize(9); paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("HD", 12, 15.5f, paint);
        } else if (name.equals("settings")) {
            for (int i = 0; i < 3; i++) {
                int x = 5 + i * 7, y = i == 1 ? 15 : 8;
                line(canvas, x, 3, x, y - 3); line(canvas, x, y + 3, x, 21);
                canvas.drawCircle(x, y, 3, paint);
            }
        } else if (name.equals("search")) {
            canvas.drawCircle(10, 10, 6.5f, paint);
            line(canvas, 15, 15, 21, 21);
        } else if (name.equals("info")) {
            canvas.drawCircle(12, 12, 9, paint);
            line(canvas, 12, 11, 12, 17); canvas.drawCircle(12, 7, 0.6f, paint);
        } else if (name.equals("browse")) {
            canvas.drawRoundRect(3, 3, 10, 10, 1, 1, paint); canvas.drawRoundRect(14, 3, 21, 10, 1, 1, paint);
            canvas.drawRoundRect(3, 14, 10, 21, 1, 1, paint); canvas.drawRoundRect(14, 14, 21, 21, 1, 1, paint);
        } else if (name.equals("library")) {
            line(canvas, 5, 3, 19, 3, 19, 22, 12, 17, 5, 22, 5, 3);
        } else if (name.equals("history")) {
            canvas.drawArc(3, 3, 21, 21, 205, 310, false, paint);
            line(canvas, 2, 3, 2, 9, 8, 9); line(canvas, 12, 7, 12, 12, 16, 14);
        } else if (name.equals("home")) {
            line(canvas, 3, 11, 12, 3, 21, 11);
            line(canvas, 6, 9, 6, 21, 18, 21, 18, 9);
        } else if (name.equals("back")) {
            line(canvas, 14, 5, 7, 12, 14, 19);
        } else if (name.equals("next") || name.equals("previous")) {
            if (name.equals("previous")) { canvas.translate(24, 0); canvas.scale(-1, 1); }
            paint.setStyle(Paint.Style.FILL);
            line(canvas, 5, 5, 16, 12, 5, 19, 5, 5);
            paint.setStyle(Paint.Style.STROKE);
            line(canvas, 19, 5, 19, 19);
        } else if (name.equals("source")) {
            canvas.drawRoundRect(3, 3, 17, 14, 1, 1, paint);
            line(canvas, 7, 18, 21, 18, 21, 7);
        } else if (name.equals("retry")) {
            canvas.drawArc(4, 4, 20, 20, 40, 285, false, paint);
            line(canvas, 20, 3, 20, 9, 14, 9);
        } else if (name.equals("fill")) {
            canvas.drawRect(2, 4, 22, 20, paint);
            line(canvas, 9, 11, 5, 7, 9, 7); line(canvas, 5, 7, 5, 11);
            line(canvas, 15, 13, 19, 17, 15, 17); line(canvas, 19, 17, 19, 13);
        } else if (name.equals("fit")) {
            canvas.drawRect(2, 4, 22, 20, paint);
            line(canvas, 2, 8, 22, 8); line(canvas, 2, 16, 22, 16);
        } else if (name.equals("fullscreen")) {
            line(canvas, 3, 9, 3, 3, 9, 3);
            line(canvas, 15, 3, 21, 3, 21, 9);
            line(canvas, 21, 15, 21, 21, 15, 21);
            line(canvas, 9, 21, 3, 21, 3, 15);
        }
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
