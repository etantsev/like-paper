package ru.tantsev.likepaper;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Process;
import android.provider.Settings;
import java.util.*;

/** Per-app auto profile: persistence, permission checks and foreground detection. */
final class Auto {
    private Auto() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("paper", 0); }

    static boolean enabled(Context c) { return prefs(c).getBoolean("auto_enabled", false); }

    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean("auto_enabled", on).apply();
        refresh(c);
    }

    static boolean hasAccess(Context c) {
        try {
            AppOpsManager ops = c.getSystemService(AppOpsManager.class);
            int mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName());
            if (mode == AppOpsManager.MODE_DEFAULT)
                mode = c.checkCallingOrSelfPermission("android.permission.PACKAGE_USAGE_STATS")
                    == PackageManager.PERMISSION_GRANTED ? AppOpsManager.MODE_ALLOWED : AppOpsManager.MODE_IGNORED;
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static Map<String, Integer> mappings(Context c) {
        Map<String, Integer> out = new LinkedHashMap<>();
        String raw = prefs(c).getString("auto_map", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split(";")) {
            int i = part.indexOf(':');
            if (i <= 0) continue;
            try {
                int id = Integer.parseInt(part.substring(i + 1));
                if (id >= 0 && id < Profiles.COUNT) out.put(part.substring(0, i), id);
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    private static void write(Context c, Map<String, Integer> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        prefs(c).edit().putString("auto_map", sb.toString()).apply();
        refresh(c);
    }

    static int profileFor(Context c, String pkg) {
        Integer id = mappings(c).get(pkg);
        return id == null ? -1 : id;
    }

    static void put(Context c, String pkg, int profile) {
        Map<String, Integer> map = mappings(c);
        map.put(pkg, profile);
        write(c, map);
    }

    static void remove(Context c, String pkg) {
        Map<String, Integer> map = mappings(c);
        map.remove(pkg);
        write(c, map);
    }

    static boolean canMonitor(Context c) {
        return enabled(c) && !prefs(c).getString("auto_map", "").isEmpty()
            && hasAccess(c) && Settings.canDrawOverlays(c);
    }

    static void refresh(Context c) {
        if (canMonitor(c)) {
            try {
                c.startForegroundService(new Intent(c, AutoService.class));
                return;
            } catch (RuntimeException ignored) { }
        }
        Paper.cancelAuto(c);
        c.stopService(new Intent(c, AutoService.class));
    }

    static void restore(Context c) { refresh(c); }

    static String foregroundPackage(Context c) {
        try {
            UsageStatsManager usm = c.getSystemService(UsageStatsManager.class);
            long now = System.currentTimeMillis();
            UsageEvents events = usm.queryEvents(now - 60000, now);
            if (events == null) return null;
            UsageEvents.Event e = new UsageEvents.Event();
            String last = null;
            while (events.hasNextEvent()) {
                events.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) {
                    String p = e.getPackageName();
                    if (p != null) last = p;
                }
            }
            return last;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
