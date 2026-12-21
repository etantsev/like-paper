package ru.tantsev.likepaper;

import android.content.Context;
import android.content.SharedPreferences;

final class Profiles {
    static final int COUNT = 7;
    static final int CLASSIC = 0, KINDLE = 1, BOOK = 2, NEWSPAPER = 3, VINTAGE = 4, NIGHT = 5, CUSTOM = 6;
    static final int DEFAULT = CLASSIC;

    final int grain;   // 0..64
    final int size;    // 1..5
    final int warmth;  // 0..100
    final int tint;    // 0..100, color tint intensity
    final int color;   // ARGB
    final int surface;

    Profiles(int grain, int size, int warmth, int tint, int color) {
        this(grain, size, warmth, tint, color, Surface.ORIGINAL);
    }

    Profiles(int grain, int size, int warmth, int tint, int color, int surface) {
        this.grain = grain;
        this.size = size;
        this.warmth = warmth;
        this.tint = tint;
        this.color = color;
        this.surface = surface >= 0 && surface < Surface.COUNT ? surface : Surface.ORIGINAL;
    }

    Profiles copy() { return new Profiles(grain, size, warmth, tint, color, surface); }

    /** Warmth shifts the tint color toward warm amber without changing the user's color pick. */
    int effectiveColor() {
        return blend(color, 0xFFFFD8A0, Math.max(0, Math.min(100, warmth)));
    }

    private static int blend(int base, int toward, int amount) {
        amount = Math.max(0, Math.min(100, amount));
        int br = (base >> 16) & 0xff, bg = (base >> 8) & 0xff, bb = base & 0xff;
        int tr = (toward >> 16) & 0xff, tg = (toward >> 8) & 0xff, tb = toward & 0xff;
        int r = br + (tr - br) * amount / 100;
        int g = bg + (tg - bg) * amount / 100;
        int b = bb + (tb - bb) * amount / 100;
        return 0xff000000 | (r << 16) | (g << 8) | b;
    }

    static Profiles preset(int id) {
        switch (id) {
            case KINDLE:    return new Profiles(14, 1, 10, 25, 0xFFFFFDF5);
            case BOOK:      return new Profiles(20, 2, 45, 40, 0xFFF6E7C8);
            case NEWSPAPER: return new Profiles(40, 3, 35, 30, 0xFFEDE4D0);
            case VINTAGE:   return new Profiles(28, 3, 85, 50, 0xFFE8D3A8);
            case NIGHT:     return new Profiles(18, 2, 0, 35, 0xFF20242A);
            case CUSTOM:    return new Profiles(24, 2, 40, 30, 0xFFF5E6C8);
            default:        return new Profiles(24, 1, 0, 0, 0xFFFFF8E9);
        }
    }

    static int profileNameRes(int id) {
        switch (id) {
            case KINDLE:    return R.string.profile_kindle;
            case BOOK:      return R.string.profile_book;
            case NEWSPAPER: return R.string.profile_newspaper;
            case VINTAGE:   return R.string.profile_vintage;
            case NIGHT:     return R.string.profile_night;
            case CUSTOM:    return R.string.profile_custom;
            default:        return R.string.profile_classic;
        }
    }

    static String name(Context c, int id) { return c.getString(profileNameRes(id)); }
    static String[] names(Context c) {
        String[] out = new String[COUNT];
        for (int i = 0; i < COUNT; i++) out[i] = name(c, i);
        return out;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("paper", 0); }

    static int selected(Context c) {
        return clamp(prefs(c).getInt("profile", DEFAULT));
    }

    static void select(Context c, int id) {
        prefs(c).edit().putInt("profile", clamp(id)).apply();
    }

    static Profiles get(Context c, int id) {
        id = clamp(id);
        SharedPreferences p = prefs(c);
        String key = "profile_" + id;
        if (!p.contains(key + "_grain")) return preset(id);
        Profiles d = preset(id);
        return new Profiles(
            clampInt(p.getInt(key + "_grain", d.grain), 0, Grain.MAX_GRAIN),
            clampInt(p.getInt(key + "_size", d.size), Grain.MIN_SIZE, Grain.MAX_SIZE),
            clampInt(p.getInt(key + "_warmth", d.warmth), 0, 100),
            clampInt(p.getInt(key + "_tint", d.tint), 0, Grain.MAX_TINT),
            p.getInt(key + "_color", d.color),
            p.getInt(key + "_surface", d.surface));
    }

    void save(Context c, int id) {
        id = clamp(id);
        SharedPreferences.Editor e = prefs(c).edit();
        String key = "profile_" + id;
        e.putInt(key + "_grain", clampInt(grain, 0, Grain.MAX_GRAIN));
        e.putInt(key + "_size", clampInt(size, Grain.MIN_SIZE, Grain.MAX_SIZE));
        e.putInt(key + "_warmth", clampInt(warmth, 0, 100));
        e.putInt(key + "_tint", clampInt(tint, 0, Grain.MAX_TINT));
        e.putInt(key + "_color", 0xff000000 | (color & 0xffffff));
        e.putInt(key + "_surface", surface);
        e.apply();
    }

    static void reset(Context c, int id) {
        id = clamp(id);
        SharedPreferences.Editor e = prefs(c).edit();
        String key = "profile_" + id;
        e.remove(key + "_grain").remove(key + "_size").remove(key + "_warmth")
         .remove(key + "_tint").remove(key + "_color").remove(key + "_surface").apply();
    }

    private static int clamp(int v) { return clampInt(v, 0, COUNT - 1); }
    static int clampInt(int v, int lo, int hi) { return Math.max(lo, Math.min(v, hi)); }
}
