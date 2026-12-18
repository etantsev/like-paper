package ru.tantsev.vivobook;

import android.app.Activity;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;

public class Main extends Activity {
    private static Main visible;
    private Texture preview;
    private Button toggle;
    private TextView label;
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    static int level(Context c) { return c.getSharedPreferences("paper",0).getInt("level",24); }
    static void refresh() { if (visible != null) visible.render(); }

    private TextView text(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(0xff243d35);
        t.setPadding(0,dp(14),0,dp(14));
        return t;
    }

    private GradientDrawable rounded(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(22));
        return bg;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xfff1f5f1);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24),dp(56),dp(24),dp(56));
        scroll.addView(body);
        body.addView(text("VIVO BOOK   /   03",12));
        body.addView(text("Бумажный экран",30));
        FrameLayout page = new FrameLayout(this);
        page.setBackground(rounded(0xfffffaef));
        page.setClipToOutline(true);
        TextView sample = text("Утро было тихим. Сквозь ветви старых лип на раскрытую книгу падали узкие полоски света.",21);
        sample.setTypeface(Typeface.SERIF);
        sample.setLineSpacing(dp(5),1);
        sample.setPadding(dp(22),dp(32),dp(22),dp(32));
        page.addView(sample,-1,-2);
        preview = new Texture(this);
        page.addView(preview,-1,-1);
        body.addView(page);
        label = text("",17);
        body.addView(label);
        SeekBar slider = new SeekBar(this);
        slider.setMax(64);
        slider.setProgress(level(this));
        slider.setContentDescription("Интенсивность зерна");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int n, boolean user) {
                getSharedPreferences("paper",0).edit().putInt("level",n).apply();
                if (Paper.active != null) Paper.active.adjust(n);
                render();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        body.addView(slider,-1,dp(52));
        Switch mono = new Switch(this);
        mono.setText("Ч/Б при чтении");
        mono.setTextSize(17);
        mono.setTextColor(0xff243d35);
        SharedPreferences prefs = getSharedPreferences("paper",0);
        mono.setChecked(prefs.getBoolean("mono",false));
        mono.setOnCheckedChangeListener((button, checked) -> {
            if (checked && !Mono.allowed(this)) {
                button.setChecked(false);
                Toast.makeText(this,"Для Ч/Б нужно разрешение WRITE_SECURE_SETTINGS через ADB",Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putBoolean("mono", checked).apply();
            if (Paper.active != null) Mono.apply(this, checked);
        });
        body.addView(mono,-1,dp(56));
        toggle = new Button(this);
        toggle.setAllCaps(false);
        toggle.setTextColor(0xffffffff);
        toggle.setBackground(rounded(0xff206451));
        toggle.setOnClickListener(v -> {
            Intent service = new Intent(this, Paper.class);
            if (Paper.active != null) stopService(service);
            else if (!Settings.canDrawOverlays(this)) startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName())));
            else startForegroundService(service);
        });
        body.addView(toggle,-1,dp(56));
        body.addView(text("Разрешите отображение поверх окон. Для быстрого включения добавьте плитку «Чтение» в шторке. Ч/Б действует на весь экран, пока включён режим чтения.",14));
        setContentView(scroll);
    }

    private void render() {
        int n = level(this);
        label.setText("Интенсивность зерна   ·   "+n+" / 64");
        boolean on = Paper.active != null;
        preview.setAlpha(on ? 0f : n/255f);
        toggle.setText(on ? "Выключить режим чтения" : Settings.canDrawOverlays(this) ?
            "Включить поверх приложений" : "Открыть разрешения");
    }
    @Override protected void onResume() { super.onResume(); Mono.recover(this); visible = this; render(); }
    @Override protected void onPause() { visible = null; super.onPause(); }
}
