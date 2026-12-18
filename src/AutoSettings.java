package ru.tantsev.likepaper;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.util.*;

public class AutoSettings extends Activity {
    private LinearLayout body, apps;
    private TextView usageDetail;
    private Switch toggle;
    private boolean updating;

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private int color(int id) { return getColor(id); }

    private GradientDrawable shape(int fill, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radius));
        d.setColor(fill);
        return d;
    }

    private void clickable(View v, int fill, Runnable run) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(color(R.color.ripple)),
            shape(fill, 18), shape(color(R.color.surface), 18)));
        v.setMinimumHeight(dp(48));
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(x -> run.run());
    }

    private TextView text(CharSequence s, int size, int tint) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(tint);
        t.setLineSpacing(dp(2), 1);
        return t;
    }

    private void add(View v, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        body.addView(v, lp);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(0);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(color(R.color.bg));
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(14), dp(20), dp(28));
        scroll.addView(body);
        setContentView(scroll);

        TextView title = text(getString(R.string.auto_title), 30, color(R.color.ink));
        title.setTypeface(Typeface.SERIF);
        title.setAccessibilityHeading(true);
        add(title, 0);

        add(text(getString(R.string.auto_desc), 16, color(R.color.muted)), 8);

        toggle = new Switch(this);
        toggle.setText(R.string.auto_enable);
        toggle.setTextSize(16);
        toggle.setTextColor(color(R.color.ink));
        toggle.setBackground(shape(color(R.color.accentSoft), 18));
        toggle.setPadding(dp(16), dp(16), dp(16), dp(16));
        toggle.setMinimumHeight(dp(56));
        toggle.setChecked(Auto.enabled(this));
        toggle.setOnCheckedChangeListener((b, on) -> {
            if (updating) return;
            if (on && !Auto.hasAccess(this)) {
                Toast.makeText(this, R.string.auto_usage_needed, Toast.LENGTH_LONG).show();
                openUsageAccess();
            }
            if (on && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9);
            }
            Auto.setEnabled(this, on);
        });
        add(toggle, 16);

        LinearLayout usage = new LinearLayout(this);
        usage.setGravity(Gravity.CENTER_VERTICAL);
        usage.setPadding(dp(16), dp(14), dp(16), dp(14));
        clickable(usage, color(R.color.surface), this::openUsageAccess);
        LinearLayout usageCol = new LinearLayout(this);
        usageCol.setOrientation(LinearLayout.VERTICAL);
        usageCol.addView(text(getString(R.string.auto_usage_access), 16, color(R.color.ink)));
        usageDetail = text("", 14, color(R.color.muted));
        usageCol.addView(usageDetail);
        usage.addView(usageCol, new LinearLayout.LayoutParams(0, -2, 1));
        usage.addView(text("  ›", 24, color(R.color.accent)));
        add(usage, 10);

        TextView appsTitle = text(getString(R.string.auto_apps), 21, color(R.color.ink));
        appsTitle.setTypeface(Typeface.SERIF);
        appsTitle.setAccessibilityHeading(true);
        add(appsTitle, 22);

        apps = new LinearLayout(this);
        apps.setOrientation(LinearLayout.VERTICAL);
        add(apps, 8);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        updating = true;
        toggle.setChecked(Auto.enabled(this));
        updating = false;
        usageDetail.setText(Auto.hasAccess(this) ? R.string.auto_usage_granted : R.string.auto_usage_needed);
        renderApps();
        Auto.refresh(this);
    }

    private void openUsageAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        } catch (RuntimeException e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (RuntimeException ignored) { }
        }
    }

    private void renderApps() {
        apps.removeAllViews();
        Map<String, Integer> map = Auto.mappings(this);
        List<App> list = loadApps();
        Set<String> known = new HashSet<>();
        for (App a : list) {
            known.add(a.pkg);
            Integer prof = map.get(a.pkg);
            addAppRow(appRow(a, prof));
        }
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (!known.contains(e.getKey())) {
                App fallback = new App(e.getKey(), e.getKey(), getDrawable(android.R.drawable.ic_menu_view));
                addAppRow(appRow(fallback, e.getValue()));
            }
        }
    }

    private void addAppRow(View row) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        apps.addView(row, lp);
    }

    private LinearLayout appRow(App app, Integer profileId) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(10), dp(8), dp(12), dp(8));
        clickable(r, color(R.color.surface), () -> toggleApp(app.pkg, app.label));
        CheckBox cb = new CheckBox(this);
        cb.setChecked(profileId != null);
        cb.setClickable(false);
        cb.setFocusable(false);
        r.addView(cb);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.icon);
        int s = dp(30);
        r.addView(icon, new LinearLayout.LayoutParams(s, s));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(10), 0, 0, 0);
        col.addView(text(app.label, 16, color(R.color.ink)));
        if (profileId != null) {
            col.addView(text(Profiles.name(this, profileId), 13, color(R.color.muted)));
        }
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        return r;
    }

    private void toggleApp(String pkg, String label) {
        if (Auto.profileFor(this, pkg) >= 0) {
            Auto.remove(this, pkg);
            renderApps();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle(getString(R.string.auto_choose_profile, label))
            .setItems(Profiles.names(this), (d, which) -> {
                Auto.put(this, pkg, which);
                renderApps();
            })
            .setNegativeButton(R.string.close, null)
            .show();
    }

    private List<App> loadApps() {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = getPackageManager().queryIntentActivities(intent, 0);
        Map<String, App> unique = new LinkedHashMap<>();
        for (ResolveInfo ri : resolved) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || unique.containsKey(pkg)) continue;
            CharSequence label = ri.loadLabel(getPackageManager());
            Drawable icon = ri.activityInfo.loadIcon(getPackageManager());
            unique.put(pkg, new App(pkg, label == null ? pkg : label.toString(), icon));
        }
        List<App> list = new ArrayList<>(unique.values());
        list.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return list;
    }

    private static final class App {
        final String pkg;
        final String label;
        final Drawable icon;

        App(String pkg, String label, Drawable icon) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
        }
    }
}
