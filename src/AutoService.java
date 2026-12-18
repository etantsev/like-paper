package ru.tantsev.likepaper;

import android.app.*;
import android.content.*;
import android.os.*;

/** Watches the foreground app and turns the reading overlay on/off per mapping. */
public class AutoService extends Service {
    private static final long POLL_MS = 1000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::check;
    private String activePackage;

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("auto", getString(R.string.auto_channel), NotificationManager.IMPORTANCE_MIN));
        PendingIntent open = PendingIntent.getActivity(this, 2,
            new Intent(this, AutoSettings.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(3, new Notification.Builder(this, "auto")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(getString(R.string.auto_running_title))
            .setContentText(getString(R.string.auto_running_text))
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).build());
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (!Auto.enabled(this) || !Auto.hasAccess(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        handler.removeCallbacks(tick);
        check();
        return START_STICKY;
    }

    private void check() {
        if (!Auto.enabled(this) || !Auto.hasAccess(this)) {
            stopSelf();
            return;
        }
        String pkg = Auto.foregroundPackage(this);
        if (pkg != null && !pkg.equals(activePackage)) {
            int mapped = Auto.profileFor(this, pkg);
            boolean handled = true;
            if (mapped >= 0) {
                if (Paper.active == null) {
                    if (!Paper.starting) Paper.startAuto(this, mapped);
                    else handled = false;
                } else {
                    if (!Paper.autoStarted && !Paper.autoOverride) {
                        Paper.manualProfile = Paper.currentProfile;
                        Paper.autoOverride = true;
                    }
                    if (Paper.currentProfile != mapped) Paper.active.applyProfile(mapped);
                }
            } else if (Paper.active != null) {
                if (Paper.autoStarted) {
                    Paper.disable(this);
                } else if (Paper.autoOverride) {
                    Paper.autoOverride = false;
                    if (Paper.manualProfile >= 0) Paper.active.applyProfile(Paper.manualProfile);
                }
            }
            if (handled) activePackage = pkg;
        }
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, POLL_MS);
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        super.onDestroy();
    }
}
