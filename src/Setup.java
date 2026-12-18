package ru.tantsev.likepaper;

import android.app.*;
import android.content.*;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.*;

final class Setup {
    private final Main app;
    private TextView mono, notifications, startup;
    private Switch automatic;
    private final Uri pkg;

    Setup(Main app) {
        this.app = app;
        pkg = Uri.parse("package:" + app.getPackageName());
    }

    void populate() {
        SharedPreferences prefs = app.getSharedPreferences("paper", 0);
        app.section(app.getString(R.string.section_reading));
        notifications = app.option(app.getString(R.string.notifications), this::openNotifications);
        app.option(app.getString(R.string.tile_reading), this::tile).setText(R.string.tile_reading_desc);
        app.option(app.getString(R.string.tile_profile), this::profileTile).setText(R.string.tile_profile_desc);
        app.section(app.getString(R.string.section_background));
        app.setting(app.getString(R.string.restore_reading), prefs.getBoolean("restore", true), (b, on) -> {
            prefs.edit().putBoolean("restore", on).apply();
            refresh();
        });
        startup = app.option(app.getString(R.string.autostart), this::checkStartup);
        app.option(app.getString(R.string.battery), () -> new AlertDialog.Builder(app)
            .setTitle(R.string.battery_title)
            .setMessage(R.string.battery_message)
            .setPositiveButton(R.string.open, (d, w) -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg), Settings.ACTION_SETTINGS))
            .setNegativeButton(R.string.back, null).show()).setText(R.string.battery_desc);
        app.section(app.getString(R.string.section_automation));
        app.option(app.getString(R.string.auto_title), () -> app.startActivity(new Intent(app, AutoSettings.class)))
            .setText(R.string.auto_desc);
        app.section(app.getString(R.string.section_gray));
        app.option(app.getString(R.string.gray_manual), () -> new AlertDialog.Builder(app)
            .setTitle(R.string.gray_manual_title)
            .setMessage(R.string.gray_manual_message)
            .setPositiveButton(R.string.open, (d, w) -> open(new Intent("android.settings.COLOR_CORRECTION_SETTINGS"), Settings.ACTION_ACCESSIBILITY_SETTINGS))
            .setNegativeButton(R.string.back, null).show()).setText(R.string.gray_manual_desc);
        mono = app.option(app.getString(R.string.gray_auto), this::grayscale);
        automatic = app.setting(app.getString(R.string.gray_auto_toggle), prefs.getBoolean("mono", false), (b, on) -> {
            if (on && !Mono.allowed(app)) { b.setChecked(false); grayscale(); return; }
            prefs.edit().putBoolean("mono", on).apply();
            if (Paper.active != null) Mono.apply(app, on);
        });
    }

    private void openNotifications() {
        open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, app.getPackageName()), Settings.ACTION_SETTINGS);
    }

    void refresh() {
        startup.setText(Boot.status(app));
        automatic.setVisibility(Mono.allowed(app) ? android.view.View.VISIBLE : android.view.View.GONE);
        mono.setText(Mono.allowed(app) ? R.string.gray_auto_granted : R.string.gray_auto_not_granted);
        notifications.setText(app.getSystemService(NotificationManager.class).areNotificationsEnabled() ?
            R.string.notifications_on : R.string.notifications_off);
    }

    void overlay() {
        open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg), Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
    }

    void checkStartup() {
        new AlertDialog.Builder(app).setTitle(R.string.autostart_title)
            .setMessage(Boot.status(app) + ".\n\n" + app.getString(R.string.autostart_message_tail))
            .setPositiveButton(R.string.autostart_settings, (d, w) -> open(new Intent(Settings.ACTION_SETTINGS), Settings.ACTION_APPLICATION_SETTINGS))
            .setNeutralButton(R.string.autostart_about, (d, w) -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg), Settings.ACTION_SETTINGS))
            .setNegativeButton(R.string.close, null).show();
    }

    private void open(Intent intent, String fallback) {
        try { app.startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException e) {
            try { app.startActivity(new Intent(fallback)); }
            catch (ActivityNotFoundException | SecurityException ignored) {
                Toast.makeText(app, R.string.open_settings_manually, Toast.LENGTH_LONG).show();
            }
        }
    }

    void tile() {
        addTile(BookTile.class, R.drawable.reading, app.getString(R.string.reading_tile_label));
    }

    void profileTile() {
        addTile(ProfileTile.class, R.drawable.profile, app.getString(R.string.tile_profile_label));
    }

    private void addTile(Class<?> service, int iconRes, String label) {
        String hint = app.getString(R.string.tile_hint, label);
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                Icon icon = Icon.createWithResource(app, iconRes);
                app.getSystemService(StatusBarManager.class).requestAddTileService(
                    new ComponentName(app, service), label, icon, app.getMainExecutor(),
                    result -> Toast.makeText(app,
                        result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ?
                            app.getString(R.string.tile_added) : hint, Toast.LENGTH_LONG).show());
                return;
            } catch (IllegalStateException | SecurityException ignored) { }
        }
        Toast.makeText(app, hint, Toast.LENGTH_LONG).show();
    }

    void grayscale() {
        if (!Mono.allowed(app)) {
            Intent launch = app.getPackageManager().getLaunchIntentForPackage(ShizukuBridge.MANAGER);
            boolean ready = ShizukuBridge.running();
            int action = ready ? R.string.shizuku_grant : launch == null ? R.string.shizuku_install : R.string.shizuku_open;
            int message = ready ? R.string.shizuku_confirm : launch == null ? R.string.shizuku_intro : R.string.shizuku_start;
            new AlertDialog.Builder(app).setTitle(R.string.gray_title).setMessage(message)
                .setPositiveButton(action, (d, w) -> {
                    if (ready) { ShizukuBridge.request(app); return; }
                    try {
                        app.startActivity(launch != null ? launch : new Intent(Intent.ACTION_VIEW, Uri.parse(ShizukuBridge.RELEASE)));
                    } catch (ActivityNotFoundException | SecurityException e) {
                        Toast.makeText(app, R.string.shizuku_unavailable, Toast.LENGTH_LONG).show();
                    }
                }).setNegativeButton(R.string.back, null).show();
            return;
        }
        String command = "pm revoke " + app.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS";
        new AlertDialog.Builder(app).setTitle(R.string.gray_title)
            .setMessage(app.getString(R.string.gray_granted_message) + "\n\n" + command)
            .setNeutralButton(R.string.copy, (d, w) -> app.getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("ADB shell", command)))
            .setPositiveButton(R.string.developer_options, (d, w) -> open(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), Settings.ACTION_SETTINGS))
            .setNegativeButton(R.string.back, null).show();
    }
}
