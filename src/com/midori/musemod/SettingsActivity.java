package com.midori.musemod;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.TypedArray;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.json.JSONObject;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

public class SettingsActivity extends Activity {
    static final String PREFS = "settings";
    static final String KEY_TRANSPARENT_WIDGETS = "transparent_widgets";
    static final String KEY_USAGE_INDICATOR = "usage_indicator";
    static final String KEY_AVATAR_CHROMA_KEY = "avatar_chroma_key";
    static final String KEY_RECORDABLE_CALLS = "recordable_calls";

    private static final String KEY_MIGRATED = "migrated";
    private static final String REPO = "https://github.com/midori01/MuseMod";
    private static final String LATEST_RELEASE = "https://api.github.com/repos/midori01/MuseMod/releases/latest";

    private final List<Runnable> binders = new ArrayList<>();
    private SharedPreferences prefs;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService service) {
                String framework = getString(R.string.status_active, service.getFrameworkName(), service.getFrameworkVersion(), service.getApiVersion());
                runOnUiThread(() -> setStatus(framework, 0xFF34A853));
                new Thread(() -> load(service.getRemotePreferences(PREFS))).start();
            }

            @Override
            public void onServiceDied(XposedService service) {
            }
        });

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(24), dp(20), dp(24));
        content.addView(header());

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
        return card(getString(title), getString(summary));
    }

    private LinearLayout header() {
        int accent = attrColor(android.R.attr.colorAccent);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(20), dp(20), dp(18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {alpha(accent, 0x4D), alpha(accent, 0x14)});
        bg.setCornerRadius(dp(28));
        header.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(20);
        header.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getDrawable(R.mipmap.ic_launcher));
        top.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(16), 0, 0, 0);
        TextView title = text(getString(R.string.app_name), 26, android.R.attr.textColorPrimary);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titles.addView(title);
        titles.addView(text(getString(R.string.tagline), 14, android.R.attr.textColorSecondary));
        top.addView(titles);
        header.addView(top);

        LinearLayout chips = new LinearLayout(this);
        chips.setPadding(0, dp(18), 0, 0);
        chips.addView(chip(getString(R.string.settings_version, versionName())));
        TextView update = chip(getString(R.string.update_checking));
        chips.addView(update);
        TextView github = chip(getString(R.string.github));
        github.setOnClickListener(v -> open(REPO));
        chips.addView(github);
        header.addView(chips);
        checkUpdate(update);

        status = text("", 13, android.R.attr.textColorSecondary);
        status.setPadding(dp(4), dp(14), 0, 0);
        header.addView(status);
        setStatus(getString(R.string.status_inactive), attrColor(android.R.attr.textColorSecondary));
        return header;
    }

    private TextView chip(CharSequence value) {
        TextView view = text(value, 13, android.R.attr.textColorPrimary);
        view.setPadding(dp(12), dp(6), dp(12), dp(6));
        view.setBackground(round(alpha(attrColor(android.R.attr.textColorPrimary), 0x1A), dp(16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        view.setLayoutParams(lp);
        return view;
    }

    private void setStatus(String value, int dot) {
        SpannableString text = new SpannableString("\u25CF  " + value);
        text.setSpan(new ForegroundColorSpan(dot), 0, 1, 0);
        status.setText(text);
    }

    private LinearLayout card(CharSequence title, CharSequence summary) {
        LinearLayout card = new LinearLayout(this);
        card.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(20), dp(18), dp(16), dp(18));
        card.setBackground(round(attrColor(android.R.attr.colorBackgroundFloating), dp(24)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(title, 18, android.R.attr.textColorPrimary));
        TextView text = text(summary, 14, android.R.attr.textColorSecondary);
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

    private void checkUpdate(TextView chip) {
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(LATEST_RELEASE).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                JSONObject release;
                try (BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    release = new JSONObject(in.lines().collect(Collectors.joining()));
                }
                String tag = release.getString("tag_name");
                String url = release.getString("html_url");
                boolean newer = newer(tag.replaceFirst("^v", ""), versionName());
                runOnUiThread(() -> {
                    if (!newer) {
                        chip.setText(R.string.update_latest);
                        return;
                    }
                    chip.setText(getString(R.string.update_available, tag));
                    chip.setTextColor(attrColor(android.R.attr.colorBackground));
                    chip.setBackground(round(attrColor(android.R.attr.colorAccent), dp(16)));
                    chip.setOnClickListener(v -> open(url));
                });
            } catch (Exception e) {
                runOnUiThread(() -> chip.setVisibility(View.GONE));
            }
        }).start();
    }

    private void open(String url) {
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private static int alpha(int color, int alpha) {
        return (color & 0xFFFFFF) | (alpha << 24);
    }

    private static boolean newer(String latest, String current) {
        String[] a = latest.split("\\."), b = current.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? Integer.parseInt(a[i]) : 0;
            int y = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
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
