package ru.tantsev.likepaper;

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

    static boolean hasBackup(Context c) {
        return c.getSharedPreferences("mono_backup", 0).contains("saved");
    }

    // Called on the main thread. Android may kill us as soon as pm revoke runs.
    static boolean disable(Context c) {
        if (!c.getSharedPreferences("paper", 0).edit().putBoolean("mono", false).commit()) return false;
        return apply(c, false);
    }

    static boolean apply(Context c, boolean on) {
        SharedPreferences p = c.getSharedPreferences("mono_backup", 0);
        if (!on && !p.contains("saved")) return true;
        ContentResolver r = c.getContentResolver();
        try {
            if (!allowed(c)) throw new SecurityException(); // retain the backup until access returns
            String mode = Secure.getString(r, MODE), enabled = Secure.getString(r, ENABLED);
            if (on) {
                if (p.contains("saved")) return true;
                // Persist before touching system settings, even if the old mode was null.
                if (!p.edit().putBoolean("saved", true).putString(MODE, mode)
                        .putString(ENABLED, enabled).commit()) {
                    p.edit().clear().apply(); // failed commits still update the in-memory map
                    throw new SecurityException();
                }
                if (!Secure.putString(r, MODE, "0") || !Secure.putString(r, ENABLED, "1"))
                    throw new SecurityException();
            } else {
                String priorMode = p.getString(MODE, null), priorEnabled = p.getString(ENABLED, null);
                // Leave a different correction selected outside like-paper alone.
                if ("0".equals(mode)) {
                    if ("1".equals(enabled)) restore(r, ENABLED, priorEnabled);
                    restore(r, MODE, priorMode);
                }
                if (!p.edit().clear().commit()) {
                    p.edit().putBoolean("saved", true).putString(MODE, priorMode)
                        .putString(ENABLED, priorEnabled).apply();
                    throw new SecurityException();
                }
            }
            return true;
        } catch (RuntimeException denied) {
            if (on) apply(c, false);
            Toast.makeText(c, on ? R.string.mono_denied : R.string.mono_fallback, Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private static void restore(ContentResolver r, String key, String value) {
        if (!Secure.putString(r, key, value) || !java.util.Objects.equals(value, Secure.getString(r, key)))
            throw new SecurityException();
    }
}
