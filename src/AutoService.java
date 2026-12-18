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
    private int activeRule = -1;
    private boolean destroyed;
    private final AppOpsManager.OnOpChangedListener accessChanged = (op, pkg) ->
        handler.post(() -> { if (!destroyed) check(); });
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            handler.removeCallbacks(tick);
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) check();
        }
    };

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
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screen, filter); // Protected system broadcasts only.
        getSystemService(AppOpsManager.class).startWatchingMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, getPackageName(), accessChanged);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        return check() ? START_STICKY : START_NOT_STICKY;
    }

    private boolean check() {
        handler.removeCallbacks(tick);
        if (!Auto.canMonitor(this)) {
            Paper.cancelAuto(this);
            stopSelf();
            return false;
        }
        if (!getSystemService(PowerManager.class).isInteractive()) return true;
        String pkg = Auto.foregroundPackage(this);
        // After a minute without a resume event, still reconcile edits to the last rule.
        if (pkg == null) pkg = activePackage;
        int mapped = pkg == null ? -1 : Auto.profileFor(this, pkg);
        if (pkg != null && (!pkg.equals(activePackage) || mapped != activeRule)) {
            boolean handled = true;
            if (mapped >= 0) {
                if (Paper.active == null) {
                    handled = !Paper.starting && Paper.startAuto(this, mapped);
                } else {
                    if (!Paper.autoStarted && !Paper.autoOverride) {
                        Paper.manualProfile = Paper.currentProfile;
                        Paper.autoOverride = true;
                    }
                    if (Paper.currentProfile != mapped) Paper.active.applyProfile(mapped);
                }
            } else {
                Paper.cancelAuto(this);
            }
            if (handled) {
                activePackage = pkg;
                activeRule = mapped;
            }
        }
        handler.postDelayed(tick, POLL_MS);
        return true;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        destroyed = true;
        getSystemService(AppOpsManager.class).stopWatchingMode(accessChanged);
        handler.removeCallbacks(tick);
        unregisterReceiver(screen);
        Paper.cancelAuto(this);
        super.onDestroy();
    }
}
