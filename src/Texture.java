package ru.tantsev.likepaper;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

final class Texture extends View {
    private static final Executor worker = Executors.newSingleThreadExecutor();
    private Bitmap bitmap;
    private volatile int generation;
    private Profiles profile = Profiles.preset(Profiles.DEFAULT);
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    private final float windowAlpha;
    Texture(Context context) { this(context, 1f); }
    Texture(Context context, float alpha) { super(context); windowAlpha = alpha; }

    void apply(Profiles p) {
        if (bitmap != null && same(profile, p)) return;
        profile = p.copy();
        request();
    }

    private static boolean same(Profiles a, Profiles b) {
        return a.grain == b.grain && a.size == b.size && a.warmth == b.warmth
            && a.tint == b.tint && a.color == b.color && a.surface == b.surface;
    }

    private void request() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        final int ticket = ++generation;
        final Profiles snap = profile.copy();
        worker.execute(() -> {
            if (ticket != generation) return;
            Bitmap result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            if (!Grain.render(w, h, snap, windowAlpha, (y, rows, data) -> {
                if (ticket != generation) return false;
                result.setPixels(data, 0, w, 0, y, w, rows);
                return true;
            })) {
                result.recycle();
                return;
            }
            result.setDensity(Bitmap.DENSITY_NONE);
            post(() -> {
                if (ticket == generation) {
                    bitmap = result;
                    invalidate();
                }
            });
        });
    }

    @Override protected void onDetachedFromWindow() {
        generation++;
        bitmap = null;
        super.onDetachedFromWindow();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (bitmap == null) request();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w > 0 && h > 0) request();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (bitmap != null) canvas.drawBitmap(bitmap, 0, 0, paint);
    }
}
