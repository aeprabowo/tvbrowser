package com.browsertv.bebasiklan;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Kursor (penunjuk) yang digerakkan dengan tombol arah remote. */
public class CursorView extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final float size;

    private float x = -1, y = -1;
    private boolean shown = true;

    private final Runnable autoHide = new Runnable() {
        @Override
        public void run() {
            shown = false;
            invalidate();
        }
    };

    public CursorView(Context ctx) {
        super(ctx);
        float d = ctx.getResources().getDisplayMetrics().density;
        size = 22 * d;
        fill.setColor(0xFFFFFFFF);
        fill.setStyle(Paint.Style.FILL);
        stroke.setColor(0xFF000000);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2 * d);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        setFocusable(false);
        setClickable(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (x < 0 || x > w || y > h) {
            x = w / 2f;
            y = h / 2f;
        }
    }

    public float getCursorX() { return x; }
    public float getCursorY() { return y; }

    public void setPosition(float nx, float ny) {
        x = Math.max(0, Math.min(getWidth() - 1, nx));
        y = Math.max(0, Math.min(getHeight() - 1, ny));
        poke();
    }

    /** Menggeser kursor. Mengembalikan sisa geseran yang melewati tepi layar (untuk scroll). */
    public float[] moveBy(float dx, float dy) {
        float nx = x + dx, ny = y + dy;
        float maxX = getWidth() - 1, maxY = getHeight() - 1;
        float overX = 0, overY = 0;
        if (nx < 0) { overX = nx; nx = 0; }
        if (nx > maxX) { overX = nx - maxX; nx = maxX; }
        if (ny < 0) { overY = ny; ny = 0; }
        if (ny > maxY) { overY = ny - maxY; ny = maxY; }
        x = nx;
        y = ny;
        poke();
        return new float[]{overX, overY};
    }

    /** Menampilkan kursor dan menyembunyikannya lagi setelah 6 detik tidak dipakai. */
    public void poke() {
        shown = true;
        removeCallbacks(autoHide);
        postDelayed(autoHide, 6000);
        invalidate();
    }

    public void hideNow() {
        removeCallbacks(autoHide);
        shown = false;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!shown || x < 0) return;
        arrow.reset();
        arrow.moveTo(x, y);
        arrow.lineTo(x, y + size);
        arrow.lineTo(x + size * 0.28f, y + size * 0.74f);
        arrow.lineTo(x + size * 0.48f, y + size * 1.1f);
        arrow.lineTo(x + size * 0.62f, y + size * 1.03f);
        arrow.lineTo(x + size * 0.43f, y + size * 0.68f);
        arrow.lineTo(x + size * 0.78f, y + size * 0.68f);
        arrow.close();
        c.drawPath(arrow, fill);
        c.drawPath(arrow, stroke);
    }
}
