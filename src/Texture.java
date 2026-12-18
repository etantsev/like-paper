package ru.tantsev.vivobook;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;

final class Texture extends View {
    private static final Executor worker = Executors.newSingleThreadExecutor();
    private Bitmap bitmap;
    private volatile int generation;

    Texture(Context context) { super(context); }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        int ticket = ++generation;
        if (w <= 0 || h <= 0) return;
        worker.execute(() -> {
            if (ticket != generation) return;
            Bitmap result = Bitmap.createBitmap(Grain.pixels(w,h), w,h, Bitmap.Config.ARGB_8888);
            result.setDensity(Bitmap.DENSITY_NONE);
            post(() -> {
                if (ticket == generation) {
                    bitmap = result;
                    invalidate();
                }
            });
        });
    }

    @Override protected void onDraw(Canvas canvas) {
        if (bitmap != null) canvas.drawBitmap(bitmap, 0, 0, null);
    }
}
