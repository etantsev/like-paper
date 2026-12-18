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
import java.util.concurrent.*;

public class AutoSettings extends Activity {
    private LinearLayout body;
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private Future<?> pending;
    private int generation;
    private boolean loading;
    private final List<App> catalog = new ArrayList<>(), shown = new ArrayList<>();
    private Map<String, Integer> rules = Collections.emptyMap();
    private EditText search;
    private RadioButton selected;
    private ListView scroll;
    private final BaseAdapter rows = new BaseAdapter() {
        public int getCount() { return Math.max(1, shown.size()); }
        public Object getItem(int i) { return shown.isEmpty() ? null : shown.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View old, android.view.ViewGroup parent) {
            if (shown.isEmpty()) {
                if (loading) return new ProgressBar(AutoSettings.this);
                TextView empty = text(getString(selected.isChecked() && rules.isEmpty()
                    ? R.string.auto_no_apps : R.string.auto_no_matches), 16, color(R.color.muted));
                empty.setPadding(dp(8), dp(12), dp(8), dp(12));
                return empty;
            }
            App a = shown.get(i);
            return appRow(a, rules.get(a.pkg));
        }
    };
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
        scroll = new ListView(this);
        scroll.setItemsCanFocus(true);
        scroll.setDivider(null);
        scroll.setDividerHeight(dp(8));
        scroll.setSelector(android.R.color.transparent);
        scroll.setBackgroundColor(color(R.color.bg));
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(i.left + dp(20), i.top, i.right + dp(20), i.bottom + dp(16));
            return insets;
        });
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(14), 0, 0);
        body.setFocusableInTouchMode(true);
        scroll.addHeaderView(body, null, false);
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

        search = new EditText(this);
        search.setSingleLine(true);
        search.setHint(R.string.auto_search);
        search.setTextColor(color(R.color.ink));
        search.setHintTextColor(color(R.color.muted));
        search.setBackground(shape(color(R.color.surface), 16));
        search.setPadding(dp(14), dp(12), dp(14), dp(12));
        search.setMinimumHeight(dp(48));
        add(search, 10);
        RadioGroup filters = new RadioGroup(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        RadioButton all = filter(filters);
        all.setText(R.string.auto_all);
        selected = filter(filters);
        add(filters, 6);
        search.setText(state == null ? "" : state.getString("query", ""));
        filters.check(state != null && state.getBoolean("selected") ? selected.getId() : all.getId());
        scroll.setAdapter(rows);
        filters.setOnCheckedChangeListener((group, id) -> renderApps());
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable s) { renderApps(); }
        });
    }

    private RadioButton filter(RadioGroup group) {
        RadioButton button = new RadioButton(this);
        button.setId(View.generateViewId());
        button.setTextColor(color(R.color.ink));
        button.setMinHeight(dp(48));
        group.addView(button);
        return button;
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("query", search.getText().toString());
        state.putBoolean("selected", selected.isChecked());
        super.onSaveInstanceState(state);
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
        int ticket = ++generation;
        if (pending != null) pending.cancel(true);
        loading = true;
        renderApps();
        Auto.refresh(this);
        pending = loader.submit(() -> {
            List<App> result = loadApps();
            if (Thread.currentThread().isInterrupted()) return;
            runOnUiThread(() -> {
                if (ticket != generation || isDestroyed() || isFinishing()) return;
                loading = false;
                catalog.clear();
                catalog.addAll(result);
                renderApps();
            });
        });
    }

    @Override protected void onDestroy() {
        generation++;
        loader.shutdownNow();
        super.onDestroy();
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
        rules = Auto.mappings(this);
        selected.setText(getString(R.string.auto_selected, rules.size()));
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        Set<String> missing = new LinkedHashSet<>(rules.keySet());
        for (App app : catalog) {
            missing.remove(app.pkg);
            if (selected.isChecked() && !rules.containsKey(app.pkg)) continue;
            if (app.label.toLowerCase(Locale.ROOT).contains(query)
                    || app.pkg.toLowerCase(Locale.ROOT).contains(query)) shown.add(app);
        }
        // Keep unavailable packages editable; never resurrect a removed rule from a stale load.
        if (!loading) for (String pkg : missing) {
            if (pkg.toLowerCase(Locale.ROOT).contains(query)) shown.add(new App(pkg, pkg, null));
        }
        // Stable partition keeps both groups in locale order.
        shown.sort(Comparator.comparing(a -> !rules.containsKey(a.pkg)));
        rows.notifyDataSetChanged();
    }

    private LinearLayout appRow(App app, Integer profileId) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(10), dp(8), dp(12), dp(8));
        clickable(r, color(R.color.surface), () -> editRule(app.pkg, app.label));
        CheckBox cb = new CheckBox(this);
        cb.setChecked(profileId != null);
        cb.setClickable(false);
        cb.setFocusable(false);
        cb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(cb);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.icon != null ? app.icon : getDrawable(android.R.drawable.ic_menu_view));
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

    private void editRule(String pkg, String label) {
        int current = Auto.profileFor(this, pkg);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
            .setTitle(getString(R.string.auto_choose_profile, label))
            .setSingleChoiceItems(Profiles.names(this), current, (d, which) -> {
                Auto.put(this, pkg, which);
                d.dismiss();
                renderApps();
            })
            .setNegativeButton(R.string.close, null);
        if (current >= 0) dialog.setNeutralButton(R.string.auto_remove, (d, w) -> {
            Auto.remove(this, pkg);
            renderApps();
        });
        dialog.show();
    }

    private List<App> loadApps() {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = getPackageManager();
        List<ResolveInfo> resolved;
        try { resolved = pm.queryIntentActivities(intent, 0); }
        catch (RuntimeException unavailable) { return Collections.emptyList(); }
        Map<String, App> unique = new LinkedHashMap<>();
        for (ResolveInfo ri : resolved) {
            if (Thread.currentThread().isInterrupted()) return Collections.emptyList();
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || unique.containsKey(pkg)) continue;
            try {
                CharSequence label = ri.loadLabel(pm);
                Drawable icon = ri.activityInfo.loadIcon(pm);
                unique.put(pkg, new App(pkg, label == null ? pkg : label.toString(), icon));
            } catch (RuntimeException unavailable) {
                unique.put(pkg, new App(pkg, pkg, null));
            }
        }
        List<App> list = new ArrayList<>(unique.values());
        java.text.Collator order = java.text.Collator.getInstance();
        order.setStrength(java.text.Collator.SECONDARY);
        list.sort((a, b) -> order.compare(a.label, b.label));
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
