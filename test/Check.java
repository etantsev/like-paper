package ru.tantsev.likepaper;

import java.util.Arrays;

public class Check {
    public static void main(String[] args) {
        int w = 1216, h = 2640;
        for (int i = 0; i < Profiles.COUNT; i++) {
            Profiles p = Profiles.preset(i);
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

        System.out.println("Grain + profiles OK");
    }
}
