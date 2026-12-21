package ru.tantsev.likepaper;

import java.util.Arrays;

public class Check {
    private static void surfaces() {
        assert new Profiles(24, 1, 0, 0, 0, -1).surface == Surface.ORIGINAL;
        assert new Profiles(24, 1, 0, 0, 0, Surface.COUNT).surface == Surface.ORIGINAL;
        int[] tint = Grain.pixels(37, 65, new Profiles(0, 2, 20, 40, 0xffeeddcc));
        for (int size = 1; size <= Grain.MAX_SIZE; size++) {
            java.util.Set<Integer> hashes = new java.util.HashSet<>();
            for (int type = 0; type < Surface.COUNT; type++) {
                Profiles p = new Profiles(24, size, 0, 0, 0, type);
                int[] image = Grain.pixels(103, 77, p);
                assert hashes.add(Arrays.hashCode(image)) : "duplicate surface " + type;
                assert Arrays.equals(image, Grain.pixels(103, 77, p.copy()));
                assert Arrays.equals(tint, Grain.pixels(37, 65, new Profiles(0, size, 20, 40, 0xffeeddcc, type)));
                assert !Grain.render(103, 77, p, .8f, (y, rows, data) -> false);
                for (int i = 0; i < image.length; i++) {
                    assert image[i] >>> 24 == 24;
                    if (type != Surface.ORIGINAL)
                        assert (image[i] & 255) == Surface.sample(type, i % 103, i / 103, size);
                }
            }
        }
    }

    public static void main(String[] args) {
        surfaces();
        int w = 1216, h = 2640;
        for (int i = 0; i < Profiles.COUNT; i++) {
            Profiles p = Profiles.preset(i);
            assert p.surface == Surface.ORIGINAL;
            if (p.grain < 0 || p.grain > Grain.MAX_GRAIN) throw new AssertionError("grain preset " + i);
            if (p.size < Grain.MIN_SIZE || p.size > Grain.MAX_SIZE) throw new AssertionError("size preset " + i);
            if (p.warmth < 0 || p.warmth > 100) throw new AssertionError("warmth preset " + i);
            if (p.tint < 0 || p.tint > Grain.MAX_TINT) throw new AssertionError("tint preset " + i);
            if (Profiles.profileNameRes(i) == 0) throw new AssertionError("name preset " + i);
        }

        Profiles classic = Profiles.preset(Profiles.CLASSIC);
        int[] a = Grain.pixels(w, h, classic);
        if (a.length != w * h) throw new AssertionError("length");
        if (!Arrays.equals(a, Grain.pixels(w, h, classic))) throw new AssertionError("determinism");
        int visible = 0;
        for (int v : a) if ((v >>> 24) != 0) visible++;
        if (visible == 0) throw new AssertionError("empty grain");

        Profiles blank = new Profiles(0, 1, 0, 0, 0xFF000000);
        for (int v : Grain.pixels(32, 32, blank)) if (v != 0) throw new AssertionError("zero profile not transparent");

        if (Grain.grainAlpha(24) != 24) throw new AssertionError("grainAlpha");
        if (Grain.grainAlpha(1000) != Grain.MAX_GRAIN) throw new AssertionError("grainAlpha max");
        if (Grain.tintAlpha(0) != 0 || Grain.tintAlpha(100) != 110) throw new AssertionError("tintAlpha");

        int[] small = Grain.pixels(128, 128, new Profiles(20, 1, 0, 0, 0xFF808080));
        int[] big = Grain.pixels(128, 128, new Profiles(20, 5, 0, 0, 0xFF808080));
        if (Arrays.equals(small, big)) throw new AssertionError("size has no effect");

        Profiles warm = new Profiles(10, 1, 100, 50, 0xFF000000);
        if ((warm.effectiveColor() & 0xffffff) != 0xFFD8A0) throw new AssertionError("warmth");
        Profiles cold = new Profiles(10, 1, 0, 50, 0xFFFF0000);
        if ((cold.effectiveColor() & 0xffffff) != 0xFF0000) throw new AssertionError("warmth 0");

        int[] legacy = {-181355859, 1829450990, -1964928926, 873994974, -367992008};
        for (int size = 1; size <= 5; size++) {
            Profiles profile = new Profiles(24, size, 23, 15, 0xFFAABBCC);
            int[] original = Grain.pixels(103, 77, profile);
            if (Arrays.hashCode(original) != legacy[size - 1]) throw new AssertionError("grain regression");
            float alpha = Grain.windowAlpha(.8f);
            Grain.render(103, 77, profile, alpha, (y, rows, pixels) -> {
                for (int i = 0; i < rows * 103; i++) {
                    int old = original[y * 103 + i];
                    if (Math.abs((old >>> 24) - (pixels[i] >>> 24) * alpha) > .51f
                            || ((old ^ pixels[i]) & 0xffffff) != 0) throw new AssertionError("overlay alpha");
                }
                return true;
            });
        }
        if (Grain.windowAlpha(.45f) > .45f || Grain.windowAlpha(1f) > .8f
                || Grain.windowAlpha(Float.NaN) != 0) throw new AssertionError("unsafe window");
        if (ReadingTimer.remaining(30, 1800000, 1500000) != 300000
                || ReadingTimer.remaining(30, 1800000, 1800000) != -1
                || ReadingTimer.remaining(0, 0, 1000) != 0
                || ReadingTimer.remaining(5, 800000, 1) != 300000) throw new AssertionError("timer restore");
        System.out.println("Grain + profiles + overlay + timer OK");
    }
}
