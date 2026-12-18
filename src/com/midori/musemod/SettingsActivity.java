package com.midori.musemod;

import android.app.Activity;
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

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

public class SettingsActivity extends Activity {
    static final String PREFS = "settings";
    static final String KEY_TRANSPARENT_WIDGETS = "transparent_widgets";
    static final String KEY_USAGE_INDICATOR = "usage_indicator";
    static final String KEY_AVATAR_CHROMA_KEY = "avatar_chroma_key";
    static final String KEY_RECORDABLE_CALLS = "recordable_calls";

    private static final String KEY_MIGRATED = "migrated";

    private final List<Runnable> binders = new ArrayList<>();
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService service) {
                new Thread(() -> load(service.getRemotePreferences(PREFS))).start();
            }

            @Override
            public void onServiceDied(XposedService service) {
            }
        });

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(24), dp(20), dp(24));
        content.addView(text(getString(R.string.app_name), 28, android.R.attr.textColorPrimary));
        TextView version = text(getString(R.string.settings_version, versionName()), 14, android.R.attr.textColorSecondary);
        version.setPadding(0, dp(4), 0, dp(24));
        content.addView(version);

        content.addView(toggleCard(KEY_TRANSPARENT_WIDGETS, true, R.string.transparent_widgets_title, R.string.transparent_widgets_summary));
        LinearLayout indicator = toggleCard(KEY_USAGE_INDICATOR, false, R.string.usage_indicator_title, R.string.usage_indicator_summary);
        ((LinearLayout.LayoutParams) indicator.getLayoutParams()).topMargin = dp(12);
        content.addView(indicator);
        LinearLayout chroma = toggleCard(KEY_AVATAR_CHROMA_KEY, false, R.string.avatar_chroma_key_title, R.string.avatar_chroma_key_summary);
        ((LinearLayout.LayoutParams) chroma.getLayoutParams()).topMargin = dp(12);
        content.addView(chroma);
        LinearLayout calls = toggleCard(KEY_RECORDABLE_CALLS, false, R.string.recordable_calls_title, R.string.recordable_calls_summary);
        ((LinearLayout.LayoutParams) calls.getLayoutParams()).topMargin = dp(12);
        content.addView(calls);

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

    // Toggles stay disabled until the framework service hands over the
    // remote preferences the hooks read.
    private LinearLayout toggleCard(String key, boolean def, int title, int summary) {
        LinearLayout card = card(title, summary);
        Switch toggle = new Switch(this);
        toggle.setChecked(def);
        toggle.setEnabled(false);
        binders.add(() -> {
            toggle.setChecked(prefs.getBoolean(key, def));
            toggle.setEnabled(true);
            toggle.setOnCheckedChangeListener((v, checked) -> prefs.edit().putBoolean(key, checked).apply());
            card.setOnClickListener(v -> toggle.toggle());
        });
        card.addView(toggle);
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

    // Up to 3.0.0 settings went to LSPosed's redirected world-readable
    // prefs under /data/misc, which only root can read; import them once.
    private void load(SharedPreferences remote) {
        if (!remote.contains(KEY_MIGRATED)) {
            SharedPreferences.Editor editor = remote.edit().putBoolean(KEY_MIGRATED, true);
            Matcher m = Pattern.compile("<boolean name=\"(\\w+)\" value=\"(true|false)\"").matcher(legacyPrefs());
            while (m.find()) {
                if (!remote.contains(m.group(1))) editor.putBoolean(m.group(1), Boolean.parseBoolean(m.group(2)));
            }
            editor.commit();
        }
        runOnUiThread(() -> {
            prefs = remote;
            binders.forEach(Runnable::run);
        });
    }

    private String legacyPrefs() {
        try {
            Process process = new ProcessBuilder("su", "-c", "f=$(ls -t /data/misc/*/prefs/" + getPackageName()
                + "/" + PREFS + ".xml 2>/dev/null | head -n 1); [ -n \"$f\" ] && cat \"$f\"").start();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                return in.lines().collect(Collectors.joining());
            }
        } catch (Exception e) {
            return "";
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
