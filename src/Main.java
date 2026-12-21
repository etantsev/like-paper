package ru.tantsev.likepaper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import static ru.tantsev.likepaper.Flow.*;

public class Main extends Activity {
    private static Main visible;
    private SharedPreferences prefs;
    private Setup setup;
    private LinearLayout body;
    private ScrollView scroll;
    private int screen;
    private boolean fromHome, attempted;
    private Texture preview, editorPreview;
    private TextView value, status, action, desc, timerStatus;
    private int shownProfile = -1;
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;

    static void refresh() { if (visible != null) visible.update(); }
    private boolean allowed() { return Settings.canDrawOverlays(this); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private int color(int id) { return getColor(id); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("paper", 0);
        setup = new Setup(this);
        fromHome = prefs.getBoolean("guided", false) || allowed();
        screen = initial(fromHome, allowed());
        if (state != null) {
            screen = state.getInt("screen", screen);
            attempted = state.getBoolean("attempted");
            fromHome = state.getBoolean("fromHome");
        }
        if (fromHome) finishGuide();
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(color(R.color.bg));
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(color(R.color.bg));
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        body = column();
        body.setPadding(dp(20), dp(14), dp(20), dp(28));
        scroll.addView(body);
        setContentView(scroll);
        Boot.status(this); // Record the baseline boot even before opening options.
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("screen", screen);
        out.putBoolean("attempted", attempted);
        out.putBoolean("fromHome", fromHome);
        super.onSaveInstanceState(out);
    }

    @Override protected void onResume() {
        super.onResume();
        Mono.recover(this);
        Auto.refresh(this);
        visible = this;
        int next = resume(screen, allowed());
        if (next != screen || body.getChildCount() == 0) show(next);
        else update();
        ticker.removeCallbacks(tick);
        ticker.postDelayed(tick, 500);
    }

    @Override protected void onPause() {
        visible = null;
        ticker.removeCallbacks(tick);
        super.onPause();
    }

    private void tick() {
        if (visible == this) {
            updateTimer();
            ticker.postDelayed(tick, 1000);
        }
    }

    @Override public void onBackPressed() {
        int previous = back(screen, fromHome);
        if (previous < 0) super.onBackPressed();
        else show(previous);
    }

    private void finishGuide() {
        fromHome = true;
        prefs.edit().putBoolean("guided", true).apply();
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private GradientDrawable shape(int fill, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radius));
        d.setColor(fill);
        return d;
    }

    private void add(LinearLayout parent, View v, int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(gap);
        parent.addView(v, lp);
    }

    private void flex(LinearLayout parent, View v) {
        parent.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private TextView text(CharSequence s, int size, int tint) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(tint);
        t.setLineSpacing(dp(2), 1);
        return t;
    }

    private TextView heading(String s, int size) {
        TextView t = text(s, size, color(R.color.ink));
        t.setTypeface(Typeface.SERIF);
        t.setAccessibilityHeading(true);
        return t;
    }

    private void clickable(View v, int fill, Runnable run) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(color(R.color.ripple)),
            shape(fill, 18), shape(color(R.color.surface), 18)));
        v.setMinimumHeight(dp(48));
        v.setOnClickListener(x -> run.run());
        v.setFocusable(true);
    }

    private Button button(String title, boolean primary, Runnable run) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setAllCaps(false);
        b.setText(title);
        b.setTextSize(16);
        b.setTextColor(primary ? color(R.color.onAccent) : color(R.color.accent));
        clickable(b, primary ? color(R.color.accent) : color(R.color.bg), run);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        b.setMinHeight(dp(primary ? 56 : 48));
        return b;
    }

    private Button chip(String title, boolean active, Runnable run) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setAllCaps(false);
        b.setText(title);
        b.setTextSize(14);
        b.setTextColor(active ? color(R.color.onAccent) : color(R.color.ink));
        clickable(b, active ? color(R.color.accent) : color(R.color.surface), run);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setMinHeight(dp(40));
        b.setMinWidth(0);
        return b;
    }

    private void show(int page) {
        screen = page;
        body.removeAllViews();
        preview = null;
        value = status = action = desc = timerStatus = null;
        LinearLayout bar = row();
        flex(bar, heading("like-paper", 23));
        if (page == HOME) bar.addView(button(getString(R.string.settings), false, () -> show(OPTIONS)));
        else if (page == OPTIONS) bar.addView(button(getString(R.string.back_to_reading), false, () -> show(HOME)));
        else bar.addView(text(getString(R.string.step_of, page + 1, 3), 14, color(R.color.accent)));
        add(body, bar, 0);
        if (page < HOME) guide();
        else if (page == HOME) home();
        else options();
        update();
        scroll.scrollTo(0, 0);
    }

    private void guide() {
        LinearLayout progress = row();
        for (int i = 0; i < 3; i++) {
            View line = new View(this);
            line.setBackground(shape(i <= screen ? color(R.color.accent) : color(R.color.track), 2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(4), 1);
            lp.leftMargin = i == 0 ? 0 : dp(5);
            progress.addView(line, lp);
        }
        add(body, progress, 18);
        if (screen == TRY) {
            add(body, heading(getString(R.string.try_title), 31), 26);
            desc = text(Paper.active == null ? getString(R.string.try_desc_preview) : getString(R.string.try_desc_live), 16, color(R.color.muted));
            add(body, desc, 8);
            sample();
            add(body, button(getString(R.string.next), true, () -> show(ACCESS)), 20);
        } else if (screen == ACCESS) {
            add(body, heading(getString(R.string.access_title), 30), 26);
            add(body, text(getString(R.string.access_desc), 16, color(R.color.muted)), 10);
            LinearLayout card = column();
            card.setBackground(shape(color(R.color.surface), 22));
            card.setPadding(dp(18), dp(8), dp(18), dp(20));
            String[] hints = { getString(R.string.access_hint1), getString(R.string.access_hint2), getString(R.string.access_hint3) };
            for (int i = 0; i < hints.length; i++) {
                LinearLayout r = row();
                r.addView(text("0" + (i + 1), 14, color(R.color.rust)), dp(36), -2);
                flex(r, text(hints[i], 16, color(R.color.ink)));
                add(card, r, 16);
            }
            if (!allowed()) add(body, card, 22);
            status = text("", 15, color(R.color.rust));
            add(body, status, 12);
            if (allowed()) {
                add(body, text(getString(R.string.access_granted_hint), 16, color(R.color.accent)), 14);
                add(body, button(getString(R.string.next), true, () -> show(resume(ACCESS, allowed()))), 16);
            } else {
                add(body, button(getString(R.string.open_android_settings), true, () -> { attempted = true; setup.overlay(); }), 16);
            }
        } else {
            add(body, heading(getString(R.string.ready_title), 32), 26);
            desc = text(Paper.active == null ? getString(R.string.ready_desc_off) : getString(R.string.ready_desc_on), 16, color(R.color.muted));
            add(body, desc, 8);
            sample();
            add(body, button(Paper.active == null ? getString(R.string.enable_reading) : getString(R.string.back_to_reading), true, () -> {
                if (!allowed()) { show(ACCESS); return; }
                finishGuide();
                show(HOME);
                if (Paper.active == null) startReading();
            }), 20);
        }
        if (screen != READY || Paper.active == null)
            add(body, button(getString(screen == READY ? R.string.ready_skip : R.string.later), false, () -> { finishGuide(); show(HOME); }), 4);
    }

    private void home() {
        status = text("", 14, color(R.color.accent));
        add(body, status, 16);
        add(body, heading(getString(R.string.reading_mode), 32), 2);
        profilesRow();
        sample();
        setup.grayscaleSwitch();
        timerRow();
        action = button("", true, () -> {
            if (Paper.active != null) Paper.disable(this);
            else if (!allowed()) { attempted = false; show(ACCESS); }
            else startReading();
        });
        add(body, action, 18);
        add(body, button(getString(R.string.add_reading_tile), false, setup::tile), 6);
        add(body, button(getString(R.string.add_profile_tile), false, setup::profileTile), 6);
        add(body, button(getString(R.string.section_automation) + "  ›", false, () -> startActivity(new Intent(this, AutoSettings.class))), 6);
    }

    private void profilesRow() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = row();
        int selected = Profiles.selected(this);
        shownProfile = selected;
        for (int i = 0; i < Profiles.COUNT; i++) {
            final int id = i;
            Button b = chip(Profiles.name(this, i), i == selected, () -> selectProfile(id));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(6);
            row.addView(b, lp);
        }
        hs.addView(row);
        add(body, hs, 14);
        add(body, button(getString(R.string.paper_settings), false, this::editPaper), 6);
    }

    private void selectProfile(int id) {
        Profiles.select(this, id);
        if (Paper.active != null) Paper.active.applyProfile(id);
        show(screen);
    }

    private void startReading() {
        if (!Paper.start(this))
            Toast.makeText(this, R.string.fail_reading, Toast.LENGTH_LONG).show();
    }

    private void sample() {
        FrameLayout page = new FrameLayout(this);
        GradientDrawable sheet = shape(color(R.color.page), 22);
        sheet.setStroke(dp(1), color(R.color.pageStroke));
        page.setBackground(sheet);
        page.setClipToOutline(true);
        LinearLayout copy = column();
        copy.setPadding(dp(22), dp(22), dp(22), dp(24));
        TextView kicker = text(getString(R.string.chapter), 12, color(R.color.rust));
        kicker.setLetterSpacing(0.16f);
        add(copy, kicker, 0);
        TextView excerpt = text(getString(R.string.excerpt), 20, color(R.color.pageInk));
        excerpt.setTypeface(Typeface.SERIF);
        excerpt.setLineSpacing(dp(5), 1);
        add(copy, excerpt, 14);
        page.addView(copy, -1, -2);
        final int rust = color(R.color.rust);
        View ribbon = new View(this) {
            @Override protected void onDraw(Canvas c) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(rust);
                Path path = new Path();
                path.lineTo(getWidth(), 0);
                path.lineTo(getWidth(), getHeight());
                path.lineTo(getWidth() / 2f, getHeight() * 0.76f);
                path.lineTo(0, getHeight());
                path.close();
                c.drawPath(path, p);
            }
        };
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(dp(19), dp(34), Gravity.TOP | Gravity.END);
        rp.rightMargin = dp(26);
        page.addView(ribbon, rp);
        preview = new Texture(this);
        page.addView(preview, -1, -1);
        add(body, page, 18);
        LinearLayout controls = column();
        controls.setBackground(shape(color(R.color.surface), 20));
        controls.setPadding(dp(16), dp(16), dp(16), dp(6));
        LinearLayout line = row();
        flex(line, text(getString(R.string.grain), 17, color(R.color.ink)));
        value = text("", 15, color(R.color.accent));
        value.setBackground(shape(color(R.color.accentSoft), 12));
        value.setPadding(dp(10), dp(4), dp(10), dp(4));
        line.addView(value);
        add(controls, line, 0);
        final SeekBar slider = new SeekBar(this);
        slider.setMax(Grain.MAX_GRAIN);
        slider.setProgress(Profiles.get(this, Profiles.selected(this)).grain);
        slider.setThumbTintList(ColorStateList.valueOf(color(R.color.accent)));
        slider.setProgressTintList(ColorStateList.valueOf(color(R.color.accent)));
        slider.setContentDescription(getString(R.string.grain));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int n, boolean user) {
                if (!user) return;
                int id = Profiles.selected(Main.this);
                Profiles p = Profiles.get(Main.this, id);
                if (n == p.grain) return;
                new Profiles(n, p.size, p.warmth, p.tint, p.color, p.surface).save(Main.this, id);
                if (Paper.active != null) Paper.active.applyProfile(id);
                updateSample();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        controls.addView(slider, -1, dp(52));
        add(body, controls, 12);
    }

    private void updateSample() {
        if (preview == null) return;
        Profiles p = Profiles.get(this, Profiles.selected(this));
        if (value != null) value.setText(getString(R.string.grain_value, p.grain, Grain.MAX_GRAIN));
        Texture sample = editorPreview != null ? editorPreview : preview;
        sample.setVisibility(Paper.active == null ? View.VISIBLE : View.GONE);
        if (Paper.active == null) sample.apply(p);
    }

    private void timerRow() {
        add(body, text(getString(R.string.timer), 16, color(R.color.ink)), 14);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        int current = prefs.getInt("timer_min", 0);
        int[] opts = { 0, 5, 15, 30, 60 };
        for (int m : opts) {
            Button b = chip(m == 0 ? getString(R.string.timer_off) : getString(R.string.timer_minutes, m),
                m == current, () -> {
                    Paper.setTimerMinutes(Main.this, m);
                    show(screen);
                });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(6);
            r.addView(b, lp);
        }
        hs.addView(r);
        add(body, hs, 6);
        timerStatus = text("", 14, color(R.color.muted));
        add(body, timerStatus, 4);
    }

    private void updateTimer() {
        if (timerStatus == null) return;
        long end = prefs.getLong("timer_end", 0);
        if (Paper.active != null && end > 0) {
            long left = Paper.timeLeft();
            long s = (left + 999) / 1000;
            String time = String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
            timerStatus.setText(getString(R.string.timer_remaining, time));
            timerStatus.setVisibility(View.VISIBLE);
        } else {
            timerStatus.setVisibility(View.GONE);
        }
    }

    private void update() {
        if (screen == OPTIONS) { setup.refresh(); return; }
        updateSample();
        updateTimer();
        if (screen == ACCESS) {
            status.setVisibility(attempted ? View.VISIBLE : View.GONE);
            status.setText(R.string.access_needed);
        } else if (screen == HOME) {
            if (shownProfile != Profiles.selected(this)) { show(HOME); return; }
            setup.refreshGrayscaleSwitch();
            boolean on = Paper.active != null;
            status.setText(on ? getString(R.string.status_on) : getString(R.string.status_off));
            action.setText(on ? getString(R.string.disable_reading) : allowed() ? getString(R.string.enable_reading) : getString(R.string.status_needs_access));
        } else if (screen == TRY && desc != null) {
            desc.setText(Paper.active == null ? R.string.try_desc_preview : R.string.try_desc_live);
        } else if (screen == READY && desc != null) {
            desc.setText(Paper.active == null ? R.string.ready_desc_off : R.string.ready_desc_on);
        }
    }

    private void options() {
        add(body, heading(getString(R.string.settings_title), 32), 16);
        setup.populate();
        add(body, button(getString(R.string.onboarding_again), false, () -> { attempted = false; show(TRY); }), 18);
        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) { }
        add(body, text("like-paper   /   " + version, 13, color(R.color.muted)), 14);
    }

    void section(String title) { add(body, heading(title, 21), 22); }

    TextView option(String name, Runnable run) {
        LinearLayout r = row();
        clickable(r, color(R.color.surface), run);
        r.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout col = column();
        add(col, text(name, 16, color(R.color.ink)), 0);
        TextView detail = text("", 14, color(R.color.muted));
        add(col, detail, 3);
        flex(r, col);
        r.addView(text("  ›", 24, color(R.color.accent)));
        add(body, r, 8);
        return detail;
    }

    Switch setting(String title, boolean on, CompoundButton.OnCheckedChangeListener listener) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(16);
        s.setTextColor(color(R.color.ink));
        s.setSwitchPadding(dp(12));
        s.setBackground(shape(color(R.color.accentSoft), 18));
        s.setPadding(dp(16), dp(16), dp(16), dp(16));
        s.setMinimumHeight(dp(56));
        s.setChecked(on);
        s.setOnCheckedChangeListener(listener);
        add(body, s, 8);
        return s;
    }

    private interface OnSlide { void on(int value); }

    private SeekBar.OnSeekBarChangeListener slide(OnSlide cb) {
        return new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int value, boolean fromUser) { if (fromUser) cb.on(value); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        };
    }

    private SeekBar editorSlider(LinearLayout col, String label, int max, int value) {
        final TextView title = text(label, 15, color(R.color.ink));
        add(col, title, 6);
        final SeekBar slider = new SeekBar(this);
        slider.setMax(max);
        slider.setProgress(value);
        slider.setThumbTintList(ColorStateList.valueOf(color(R.color.accent)));
        slider.setProgressTintList(ColorStateList.valueOf(color(R.color.accent)));
        add(col, slider, 0);
        return slider;
    }

    private void editPaper() {
        final int id = Profiles.selected(this);
        final Profiles start = Profiles.get(this, id);
        final int[] v = { start.grain, start.size, start.warmth, start.tint, start.color, start.surface };

        LinearLayout col = column();
        col.setPadding(dp(22), dp(8), dp(22), 0);

        FrameLayout sample = new FrameLayout(this);
        sample.setBackground(shape(color(R.color.page), 12));
        sample.setClipToOutline(true);
        TextView excerpt = text(getString(R.string.excerpt), 17, color(R.color.pageInk));
        excerpt.setTypeface(Typeface.SERIF);
        excerpt.setMaxLines(3);
        excerpt.setPadding(dp(14), dp(12), dp(14), dp(12));
        sample.addView(excerpt, -1, -2);
        editorPreview = new Texture(this);
        sample.addView(editorPreview, -1, -1);
        updateSample();
        add(col, sample, 4);
        String[] surfaces = getResources().getStringArray(R.array.surfaces);
        Button surface = new Button(this, null, android.R.attr.borderlessButtonStyle);
        surface.setAllCaps(false);
        surface.setTextColor(color(R.color.accent));
        surface.setText(getString(R.string.surface_value, surfaces[start.surface]));
        add(col, surface, 6);

        final TextView grainLabel = text(getString(R.string.grain_value, v[0], Grain.MAX_GRAIN), 15, color(R.color.ink));
        add(col, grainLabel, 6);
        final SeekBar grainSlider = new SeekBar(this);
        grainSlider.setMax(Grain.MAX_GRAIN);
        grainSlider.setProgress(v[0]);
        add(col, grainSlider, 0);

        final TextView sizeLabel = text(getString(R.string.grain_size, v[1]), 15, color(R.color.ink));
        add(col, sizeLabel, 6);
        final SeekBar sizeSlider = new SeekBar(this);
        sizeSlider.setMax(Grain.MAX_SIZE - Grain.MIN_SIZE);
        sizeSlider.setProgress(v[1] - Grain.MIN_SIZE);
        add(col, sizeSlider, 0);

        final TextView warmthLabel = text(getString(R.string.warmth, v[2]), 15, color(R.color.ink));
        add(col, warmthLabel, 6);
        final SeekBar warmthSlider = new SeekBar(this);
        warmthSlider.setMax(100);
        warmthSlider.setProgress(v[2]);
        add(col, warmthSlider, 0);

        final TextView tintLabel = text(getString(R.string.tint, v[3]), 15, color(R.color.ink));
        add(col, tintLabel, 6);
        final SeekBar tintSlider = new SeekBar(this);
        tintSlider.setMax(Grain.MAX_TINT);
        tintSlider.setProgress(v[3]);
        add(col, tintSlider, 0);

        add(col, text(getString(R.string.color_hex), 15, color(R.color.ink)), 10);
        final EditText hex = new EditText(this);
        hex.setText(String.format(Locale.US, "#%06X", v[4] & 0xffffff));
        hex.setTextSize(16);
        hex.setTextColor(color(R.color.ink));
        hex.setHintTextColor(color(R.color.muted));
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setSingleLine(true);
        add(col, hex, 2);

        final Runnable persist = () -> {
            Profiles p = new Profiles(v[0], v[1], v[2], v[3], v[4], v[5]);
            p.save(this, id);
            if (Paper.active != null) Paper.active.applyProfile(id);
            else updateSample();
        };

        clickable(surface, color(R.color.accentSoft), () -> new AlertDialog.Builder(this)
            .setTitle(R.string.surface_title)
            .setSingleChoiceItems(surfaces, v[5], (picker, which) -> {
                picker.dismiss();
                v[5] = which;
                surface.setText(getString(R.string.surface_value, surfaces[which]));
                persist.run();
            }).setNegativeButton(android.R.string.cancel, null).show());

        grainSlider.setOnSeekBarChangeListener(slide(n -> {
            v[0] = n;
            grainLabel.setText(getString(R.string.grain_value, n, Grain.MAX_GRAIN));
            persist.run();
        }));
        sizeSlider.setOnSeekBarChangeListener(slide(n -> {
            v[1] = Grain.MIN_SIZE + n;
            sizeLabel.setText(getString(R.string.grain_size, v[1]));
            persist.run();
        }));
        warmthSlider.setOnSeekBarChangeListener(slide(n -> {
            v[2] = n;
            warmthLabel.setText(getString(R.string.warmth, n));
            persist.run();
        }));
        tintSlider.setOnSeekBarChangeListener(slide(n -> {
            v[3] = n;
            tintLabel.setText(getString(R.string.tint, n));
            persist.run();
        }));
        hex.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                String t = s.toString().trim();
                if (t.matches("#[0-9a-fA-F]{6}")) {
                    v[4] = 0xff000000 | Integer.parseInt(t.substring(1), 16);
                    persist.run();
                }
            }
        });

        ScrollView viewport = new ScrollView(this);
        viewport.addView(col);
        final AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle(getString(R.string.editor_title, Profiles.name(this, id)))
            .setView(viewport)
            .setPositiveButton(R.string.close, null)
            .setNeutralButton(R.string.reset, (d, w) -> {
                Profiles.reset(this, id);
                if (Paper.active != null) Paper.active.applyProfile(id);
            })
            .create();
        dialog.setOnDismissListener(d -> {
            editorPreview = null;
            if (!isFinishing() && visible == this) show(screen);
        });
        dialog.show();
    }
}
