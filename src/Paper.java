package ru.tantsev.likepaper;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.provider.Settings;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.Toast;

public class Paper extends Service {
    static Paper active;
    static int currentProfile = -1;
    static boolean autoStarted;
    static boolean autoOverride;
    static int manualProfile = -1;
    static boolean starting;
    private static long timerEnd; // elapsedRealtime, including device sleep
    private static boolean pendingAuto;
    private boolean shuttingDown;
    private final BroadcastReceiver clock = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            if (active != Paper.this) return;
            scheduleTimer();
            if (Intent.ACTION_SHUTDOWN.equals(intent.getAction())) shuttingDown = true;
        }
    };

    private Texture layer;
    private LayoutParams params;
    private WindowManager windows;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::timerExpired;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("paper", 0); }

    /** Starts the reading overlay manually with the selected profile. */
    static boolean start(Context c) { return start(c, Profiles.selected(c), false); }

    static boolean start(Context c, int profile, boolean auto) {
        starting = true;
        pendingAuto = auto;
        Intent i = new Intent(c, Paper.class).putExtra("profile", profile).putExtra("auto", auto);
        try {
            c.startForegroundService(i);
            return true;
        } catch (SecurityException | IllegalStateException | NullPointerException e) {
            starting = pendingAuto = false;
            return false;
        }
    }

    static boolean startAuto(Context c, int profile) { return start(c, profile, true); }

    static void cancelAuto(Context c) {
        if (pendingAuto || autoStarted) disable(c);
        else if (active != null && autoOverride) {
            autoOverride = false;
            active.applyProfile(manualProfile >= 0 ? manualProfile : Profiles.selected(c));
        }
    }

    static void disable(Context c) {
        starting = pendingAuto = false;
        prefs(c).edit().putBoolean("running", false).putLong("timer_end", 0).apply();
        timerEnd = 0;
        c.stopService(new Intent(c, Paper.class));
    }

    /** Called by UI / tile: selects the base profile and applies it to the running overlay. */
    static void select(Context c, int profile) {
        Profiles.select(c, profile);
        if (active != null) active.applyProfile(profile);
        else Main.refresh();
    }

    static void setTimerMinutes(Context c, int minutes) {
        long duration = minutes > 0 && active != null ? minutes * 60000L : 0;
        long end = duration > 0 ? System.currentTimeMillis() + duration : 0;
        prefs(c).edit().putInt("timer_min", minutes).putLong("timer_end", end).apply();
        timerEnd = duration > 0 ? SystemClock.elapsedRealtime() + duration : 0;
        if (active != null) active.scheduleTimer();
        Main.refresh();
    }

    private void timerExpired() {
        if (active == this) disable(this);
    }

    static long timeLeft() { return Math.max(0, timerEnd - SystemClock.elapsedRealtime()); }

    private void scheduleTimer() {
        handler.removeCallbacks(timeout);
        if (timerEnd > 0 && active == this) {
            long delay = timeLeft();
            if (delay <= 0) { timerExpired(); return; }
            prefs(this).edit().putLong("timer_end", System.currentTimeMillis() + delay).apply();
            handler.postDelayed(timeout, delay);
        }
    }

    void applyProfile(int profile) {
        profile = Math.max(0, Math.min(profile, Profiles.COUNT - 1));
        currentProfile = profile;
        if (layer != null) layer.apply(Profiles.get(this, profile));
        BookTile.refresh();
        ProfileTile.refresh();
        Main.refresh();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        starting = pendingAuto = false;
        if (intent == null || "stop".equals(intent.getAction()) || !Settings.canDrawOverlays(this)) {
            prefs(this).edit().putBoolean("running", false).putLong("timer_end", 0).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (active != null) {
            if (intent.hasExtra("profile")) applyProfile(intent.getIntExtra("profile", currentProfile));
            return START_NOT_STICKY;
        }

        int profile = intent.getIntExtra("profile", Profiles.selected(this));
        profile = Math.max(0, Math.min(profile, Profiles.COUNT - 1));
        boolean auto = intent.getBooleanExtra("auto", false);
        autoStarted = auto;
        autoOverride = false;
        currentProfile = profile;
        manualProfile = auto ? Profiles.selected(this) : profile;

        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("paper", getString(R.string.reading_channel), NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, Paper.class)
            .setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "paper")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(getString(R.string.reading_on_title))
            .setContentText(getString(R.string.reading_on_text))
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(0, getString(R.string.reading_stop_action), stop).build());

        windows = getSystemService(WindowManager.class);
        params = new LayoutParams(-1, -1, LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE | LayoutParams.FLAG_NOT_TOUCHABLE |
            LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        params.alpha = Grain.windowAlpha(getSystemService(android.hardware.input.InputManager.class)
            .getMaximumObscuringOpacityForTouch());
        if (params.alpha <= 0) {
            Toast.makeText(this, R.string.fail_overlay, Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        layer = new Texture(this, params.alpha);
        layer.apply(Profiles.get(this, profile));
        try {
            int minutes = prefs(this).getInt("timer_min", 0);
            long duration = "restore".equals(intent.getAction())
                ? ReadingTimer.remaining(minutes, prefs(this).getLong("timer_end", 0), System.currentTimeMillis())
                : minutes * 60000L;
            if (duration < 0) { disable(this); return START_NOT_STICKY; }
            windows.addView(layer, params);
            active = this;
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_TIME_CHANGED);
            filter.addAction(Intent.ACTION_SHUTDOWN);
            registerReceiver(clock, filter);
            if ("restore".equals(intent.getAction()))
                prefs(this).edit().putInt("restoredBoot", Boot.count(this)).apply();
            prefs(this).edit().putBoolean("running", !auto).putLong("timer_end", 0).apply();
            timerEnd = duration > 0 ? SystemClock.elapsedRealtime() + duration : 0;
            scheduleTimer();
            Mono.apply(this, prefs(this).getBoolean("mono", false));
            BookTile.refresh();
            ProfileTile.refresh();
            Main.refresh();
        } catch (SecurityException | WindowManager.BadTokenException e) {
            Toast.makeText(this, R.string.fail_overlay, Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(timeout);
        if (active == this) {
            unregisterReceiver(clock);
            Mono.apply(this, false);
            if (layer != null) windows.removeViewImmediate(layer);
            active = null;
            currentProfile = -1;
            autoStarted = false;
            autoOverride = false;
            manualProfile = -1;
            timerEnd = 0;
            if (!shuttingDown) prefs(this).edit().putBoolean("running", false).putLong("timer_end", 0).apply();
            BookTile.refresh();
            ProfileTile.refresh();
            Main.refresh();
        }
        super.onDestroy();
    }
}
