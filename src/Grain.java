package ru.tantsev.likepaper;

import java.util.Random;

/**
 * Procedural paper-noise generator for like-paper.
 *
 * The overlay is one ARGB bitmap. Per-pixel alpha carries the grain strength
 * (grain / 255, grain in 0..64, the same scale as the earlier overlay alpha),
 * and the tint color is composited underneath the noise. Grain size > 1 uses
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
        int ga = grainAlpha(profile.grain);
        int ta = tintAlpha(profile.tint);
        if (ga == 0 && ta == 0) return data;

        int color = profile.effectiveColor();
        int tr = (color >> 16) & 0xff;
        int tg = (color >> 8) & 0xff;
        int tb = color & 0xff;
        int size = Math.max(MIN_SIZE, Math.min(profile.size, MAX_SIZE));
        int lw = width / size + 2;
        int lh = height / size + 2;
        Random random = new Random(0x9E3779B97F4A7C15L ^ (size * 0x10001L));
        int[] lattice = new int[lw * lh];
        for (int i = 0; i < lattice.length; i++) lattice[i] = random.nextInt(256);

        int row = 0;
        for (int y = 0; y < height; y++) {
            int cy = y / size, fy = y % size;
            int row0 = cy * lw, row1 = (cy + 1) * lw;
            for (int x = 0; x < width; x++) {
                int cx = x / size, fx = x % size;
                int v00 = lattice[row0 + cx], v10 = lattice[row0 + cx + 1];
                int v01 = lattice[row1 + cx], v11 = lattice[row1 + cx + 1];
                int top = v00 + (v10 - v00) * fx / size;
                int bottom = v01 + (v11 - v01) * fx / size;
                int n = top + (bottom - top) * fy / size;
                data[row + x] = blend(n, ga, tr, tg, tb, ta);
            }
            row += width;
        }
        return data;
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
