package ru.tantsev.vivobook;

import android.content.*;
import android.content.pm.PackageManager;
import android.provider.Settings.Secure;
import android.widget.Toast;

final class Mono {
    private static final String MODE = "accessibility_display_daltonizer";
    private static final String ENABLED = MODE + "_enabled";
    static boolean allowed(Context c) {
        return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED;
    }
    static void recover(Context c) { if (Paper.active == null) apply(c, false); }
    static void apply(Context c, boolean on) {
        SharedPreferences p = c.getSharedPreferences("mono_backup", 0);
        if (!on && !p.contains("saved")) return;
        ContentResolver r = c.getContentResolver();
        try {
            String mode = Secure.getString(r, MODE), enabled = Secure.getString(r, ENABLED);
            if (on) {
                if (!allowed(c)) throw new SecurityException();
                if (p.contains("saved")) return;
                // Persist before touching system settings, even if the old mode was null.
                if (!p.edit().putBoolean("saved", true).putString(MODE, mode)
                        .putString(ENABLED, enabled).commit()) throw new SecurityException();
                if (!Secure.putString(r, MODE, "0") || !Secure.putString(r, ENABLED, "1"))
                    throw new SecurityException();
            } else {
                // Leave a different correction selected outside Vivo Book alone.
                if ("0".equals(mode)) {
                    if ("1".equals(enabled) && !Secure.putString(r, ENABLED, p.getString(ENABLED, null)))
                        throw new SecurityException();
                    if (!Secure.putString(r, MODE, p.getString(MODE, null))) throw new SecurityException();
                }
                p.edit().clear().commit();
            }
        } catch (SecurityException denied) {
            if (on) apply(c, false);
            Toast.makeText(c, on ? "Ч/Б недоступен. Проверьте разрешение ADB." :
                "Проверьте цветокоррекцию в специальных возможностях Android.", Toast.LENGTH_LONG).show();
        }
    }
}
