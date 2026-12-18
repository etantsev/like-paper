package ru.tantsev.vivobook;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.provider.Settings;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.Toast;

public class Paper extends Service {
    static Paper active;
    private Texture layer;
    private LayoutParams params;
    private WindowManager windows;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if ("stop".equals(intent.getAction()) || !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (active != null) return START_NOT_STICKY;
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("paper", "Режим чтения", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, Paper.class)
            .setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "paper")
            .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Бумажная текстура включена")
            .setContentText("Нажмите, чтобы выключить").setContentIntent(stop).setOngoing(true).build());
        windows = getSystemService(WindowManager.class);
        layer = new Texture(this);
        params = new LayoutParams(-1,-1, LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE | LayoutParams.FLAG_NOT_TOUCHABLE |
            LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        params.alpha = Main.level(this) / 255f;
        try {
            windows.addView(layer, params);
            active = this;
            Mono.apply(this, getSharedPreferences("paper",0).getBoolean("mono",false));
            BookTile.refresh();
            Main.refresh();
        } catch (SecurityException | WindowManager.BadTokenException e) {
            Toast.makeText(this,"Не удалось показать слой. Проверьте разрешение.",Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    void adjust(int level) {
        params.alpha = level / 255f;
        windows.updateViewLayout(layer, params);
    }

    @Override public void onDestroy() {
        if (active == this) {
            Mono.apply(this, false);
            windows.removeViewImmediate(layer);
            active = null;
            BookTile.refresh();
            Main.refresh();
        }
        super.onDestroy();
    }
}
