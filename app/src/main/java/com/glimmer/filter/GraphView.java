package com.glimmer.filter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Draws one line graph (FPS or ping over a session), with its own scale and labels. */
final class GraphView extends View {
    private final float[] data;
    private final int color;
    private final String unit;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    /** @param data values over time; -1 means "unknown" and leaves a gap. */
    GraphView(Context c, float[] data, int color, String unit) {
        super(c);
        this.data = data;
        this.color = color;
        this.unit = unit;
        d = c.getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2 * d);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(color);
        grid.setColor((Theme.small & 0x00FFFFFF) | 0x33000000); // faint lines, readable on light and dark
        grid.setStrokeWidth(d);
        label.setColor(Theme.small);
        label.setTextSize(11 * d);
    }

    @Override
    protected void onDraw(Canvas c) {
        float left = 40 * d, top = 8 * d, right = getWidth() - 8 * d, bottom = getHeight() - 8 * d;
        float max = 0;
        for (float v : data) max = Math.max(max, v);
        if (max <= 0) {
            c.drawText("No " + unit + " data", left, (top + bottom) / 2, label);
            return;
        }
        max = niceMax(max);
        for (int i = 0; i <= 2; i++) {
            float y = bottom - (bottom - top) * i / 2f;
            c.drawLine(left, y, right, y, grid);
            c.drawText(String.valueOf(Math.round(max * i / 2f)), 2 * d, y + 4 * d, label);
        }
        Path p = new Path();
        boolean pen = false;
        int n = data.length;
        for (int i = 0; i < n; i++) {
            if (data[i] < 0) { pen = false; continue; }
            float x = n == 1 ? left : left + (right - left) * i / (n - 1f);
            float y = bottom - (bottom - top) * Math.min(1f, data[i] / max);
            if (pen) p.lineTo(x, y); else { p.moveTo(x, y); pen = true; }
        }
        c.drawPath(p, line);
    }

    /** Rounds the top of the scale up to a tidy number (30, 60, 100, 200...). */
    private static float niceMax(float m) {
        float[] steps = {10, 20, 30, 60, 90, 120, 150, 200, 300, 500, 1000, 2000};
        for (float s : steps) if (m <= s) return s;
        return (float) Math.ceil(m / 1000) * 1000;
    }
}
