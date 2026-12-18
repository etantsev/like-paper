package ru.tantsev.likepaper;

import android.content.*;
import android.provider.Settings;

public final class Boot extends BroadcastReceiver {
    static int count(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    static String status(Context c) {
        SharedPreferences p = c.getSharedPreferences("paper", 0);
        int now = count(c);
        if (!p.contains("firstBoot")) p.edit().putInt("firstBoot", now).apply();
        if (!p.getBoolean("restore", true)) return c.getString(R.string.boot_disabled);
        if (!Settings.canDrawOverlays(c)) return c.getString(R.string.boot_needs_overlay);
        if (c.getSystemService(android.app.ActivityManager.class).isBackgroundRestricted())
            return c.getString(R.string.boot_background_restricted);
        if (now >= 0 && p.getInt("receivedBoot", -1) == now) {
            if (p.getInt("restoredBoot", -1) == now) return c.getString(R.string.boot_restored);
            if (p.getBoolean("expectedRestore", false)) return c.getString(R.string.boot_signal_received_pending);
            return c.getString(R.string.boot_signal_received);
        }
        if (now > p.getInt("firstBoot", now) && p.getInt("firstBoot", -1) >= 0)
            return c.getString(R.string.boot_signal_missing);
        return c.getString(R.string.boot_needs_check);
    }

    @Override public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        SharedPreferences p = c.getSharedPreferences("paper", 0);
        if (ReadingTimer.remaining(p.getInt("timer_min", 0), p.getLong("timer_end", 0), System.currentTimeMillis()) < 0)
            p.edit().putBoolean("running", false).putLong("timer_end", 0).apply();
        p.edit().putInt("receivedBoot", count(c)).putBoolean("expectedRestore",
            Paper.active == null && p.getBoolean("running", false) && p.getBoolean("restore", true)).apply();
        Main.refresh();
        if (Paper.active != null) return;
        Mono.recover(c);
        Auto.restore(c);
        if (!p.getBoolean("running", false)) return;
        if (p.getBoolean("restore", true) && Settings.canDrawOverlays(c)) {
            try {
                c.startForegroundService(new Intent(c, Paper.class).setAction("restore"));
                return;
            } catch (IllegalStateException | SecurityException ignored) { }
        }
        p.edit().putBoolean("running", false).apply();
    }
}
