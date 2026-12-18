package com.midori.musemod;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.TypedArray;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    static final String PREFS = "settings";
    static final String KEY_TRANSPARENT_WIDGETS = "transparent_widgets";
    static final String KEY_USAGE_INDICATOR = "usage_indicator";
    static final String KEY_AVATAR_CHROMA_KEY = "avatar_chroma_key";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences prefs = openPrefs();

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(24), dp(20), dp(24));
        content.addView(text(getString(R.string.app_name), 28, android.R.attr.textColorPrimary));
        TextView version = text(getString(R.string.settings_version, versionName()), 14, android.R.attr.textColorSecondary);
        version.setPadding(0, dp(4), 0, dp(24));
        content.addView(version);

        content.addView(toggleCard(prefs, KEY_TRANSPARENT_WIDGETS, true, R.string.transparent_widgets_title, R.string.transparent_widgets_summary));
        LinearLayout indicator = toggleCard(prefs, KEY_USAGE_INDICATOR, false, R.string.usage_indicator_title, R.string.usage_indicator_summary);
        ((LinearLayout.LayoutParams) indicator.getLayoutParams()).topMargin = dp(12);
        content.addView(indicator);
        LinearLayout chroma = toggleCard(prefs, KEY_AVATAR_CHROMA_KEY, false, R.string.avatar_chroma_key_title, R.string.avatar_chroma_key_summary);
        ((LinearLayout.LayoutParams) chroma.getLayoutParams()).topMargin = dp(12);
        content.addView(chroma);

        LinearLayout stop = card(R.string.force_stop_title, R.string.force_stop_summary);
        ((LinearLayout.LayoutParams) stop.getLayoutParams()).topMargin = dp(12);
        stop.setOnClickListener(v -> forceStopMuse());
        content.addView(stop);

        TextView note = text(getString(R.string.settings_note), 13, android.R.attr.textColorSecondary);
        note.setPadding(dp(4), dp(16), dp(4), 0);
        content.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(scroll);
    }

    private LinearLayout toggleCard(SharedPreferences prefs, String key, boolean def, int title, int summary) {
        LinearLayout card = card(title, summary);
        Switch toggle = new Switch(this);
        toggle.setChecked(prefs.getBoolean(key, def));
        toggle.setOnCheckedChangeListener((v, checked) -> prefs.edit().putBoolean(key, checked).apply());
        card.addView(toggle);
        card.setOnClickListener(v -> toggle.toggle());
        return card;
    }

    private LinearLayout card(int title, int summary) {
        LinearLayout card = new LinearLayout(this);
        card.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(20), dp(18), dp(16), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(attrColor(android.R.attr.colorBackgroundFloating));
        card.setBackground(bg);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(getString(title), 18, android.R.attr.textColorPrimary));
        TextView text = text(getString(summary), 14, android.R.attr.textColorSecondary);
        text.setPadding(0, dp(2), dp(12), 0);
        labels.addView(text);
        card.addView(labels, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        return card;
    }

    private void forceStopMuse() {
        new Thread(() -> {
            int result;
            try {
                result = new ProcessBuilder("su", "-c", "am force-stop " + MainHook.TARGET_PKG).start().waitFor() == 0
                    ? R.string.force_stop_done : R.string.force_stop_denied;
            } catch (Exception e) {
                result = R.string.force_stop_denied;
            }
            int message = result;
            runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show());
        }).start();
    }

    @SuppressWarnings("deprecation")
    private SharedPreferences openPrefs() {
        try {
            return getSharedPreferences(PREFS, Context.MODE_WORLD_READABLE);
        } catch (SecurityException e) {
            return getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        }
    }

    private TextView text(CharSequence value, int sp, int colorAttr) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(attrColor(colorAttr));
        return view;
    }

    private int attrColor(int attr) {
        TypedArray a = obtainStyledAttributes(new int[] {attr});
        int color = a.getColor(0, 0);
        a.recycle();
        return color;
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
