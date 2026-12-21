package ru.tantsev.likepaper;

import java.util.Random;

/**
 * Procedural paper-noise generator for like-paper.
 *
 * The overlay is one ARGB bitmap. Per-pixel alpha carries the grain strength
 * (grain / 255, grain in 0..64, the same scale as the earlier overlay alpha),
 * and the tint color is composited underneath the noise. The original surface uses
 * bilinear interpolation of a coarse random lattice so the clumps are smooth
 * instead of blocky. Output is deterministic for a given profile and size.
 */
final class Grain {
    static final int MAX_GRAIN = 64;
    static final int MIN_SIZE = 1, MAX_SIZE = 5;
    static final int MAX_TINT = 100;
    private static final int MAX_TINT_ALPHA = 110;

    private Grain() {}

    static int grainAlpha(int grain) {
        return Math.max(0, Math.min(grain, MAX_GRAIN));
    }

    static int tintAlpha(int tint) {
        tint = Math.max(0, Math.min(tint, MAX_TINT));
        return (tint * MAX_TINT_ALPHA + 50) / 100;
    }

    static int[] pixels(int width, int height, Profiles profile) {
        if (width < 0 || height < 0) throw new IllegalArgumentException("negative size");
        int[] data = new int[Math.multiplyExact(width, height)];
        render(width, height, profile, 1f, (y, rows, pixels) -> {
            System.arraycopy(pixels, 0, data, y * width, rows * width);
            return true;
        });
        return data;
    }

    interface Sink { boolean put(int y, int rows, int[] pixels); }

    static float windowAlpha(float limit) {
        return Float.isFinite(limit) && limit > 0 ? Math.min(0.8f, limit) : 0f;
    }

    private static void fill(Random random, byte[] row) {
        for (int i = 0; i < row.length; i++) row[i] = (byte) random.nextInt(256);
    }

    static boolean render(int width, int height, Profiles profile, float alpha, Sink sink) {
        if (width <= 0 || height <= 0 || !(alpha > 0)) return false;
        int ga = grainAlpha(profile.grain), ta = tintAlpha(profile.tint);
        int color = profile.effectiveColor();
        int tr = (color >> 16) & 255, tg = (color >> 8) & 255, tb = color & 255;
        int size = Math.max(MIN_SIZE, Math.min(profile.size, MAX_SIZE));
        int stride = width / size + 2;
        Random random = new Random(0x9E3779B97F4A7C15L ^ (size * 0x10001L));
        byte[] top = new byte[stride], bottom = new byte[stride];
        boolean original = profile.surface == Surface.ORIGINAL;
        if (ga != 0 && original) fill(random, bottom);
        int block = Math.min(32, height);
        int[] data = new int[Math.multiplyExact(width, block)];
        int opacity = Math.min(255, Math.round((ta + ga * (255 - ta) / 255) / alpha)) << 24;
        if (ga == 0) java.util.Arrays.fill(data, opacity == 0 ? 0 : opacity | (color & 0xffffff));
        for (int y = 0; y < height; y++) {
            int fy = y % size, offset = (y % block) * width;
            if (ga != 0 && !original) {
                for (int x = 0; x < width; x++) {
                    int n = Surface.sample(profile.surface, x, y, size);
                    data[offset + x] = opacity | (blend(n, ga, tr, tg, tb, ta) & 0xffffff);
                }
            } else if (ga != 0) {
                if (fy == 0) {
                    byte[] tmp = top; top = bottom; bottom = tmp;
                    fill(random, bottom);
                }
                for (int x = 0; x < width; x++) {
                    int cx = x / size, fx = x % size;
                    int a = top[cx] & 255, b = bottom[cx] & 255;
                    a += ((top[cx + 1] & 255) - a) * fx / size;
                    b += ((bottom[cx + 1] & 255) - b) * fx / size;
                    int n = a + (b - a) * fy / size;
                    data[offset + x] = opacity | (blend(n, ga, tr, tg, tb, ta) & 0xffffff);
                }
            }
            int rows = y % block + 1;
            if ((rows == block || y == height - 1) && !sink.put(y + 1 - rows, rows, data)) return false;
        }
        return true;
    }

    private static int blend(int n, int ga, int tr, int tg, int tb, int ta) {
        int nWeight = ga * (255 - ta) / 255;
        int a = ta + nWeight;
        if (a == 0) return 0;
        int r = (tr * ta + n * nWeight) / a;
        int g = (tg * ta + n * nWeight) / a;
        int b = (tb * ta + n * nWeight) / a;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
