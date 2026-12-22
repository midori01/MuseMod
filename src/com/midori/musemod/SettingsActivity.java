package com.midori.musemod;

import android.animation.LayoutTransition;
import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.json.JSONObject;

import io.github.libxposed.service.HookedTarget;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

public class SettingsActivity extends Activity {
    static final String PREFS = "settings";
    static final String KEY_TRANSPARENT_WIDGETS = "transparent_widgets";
    static final String KEY_USAGE_INDICATOR = "usage_indicator";
    static final String KEY_USAGE_REMAINING = "usage_remaining";
    static final String KEY_REMAINING_SET = "usage_remaining_set";
    static final String KEY_USAGE_SIZE = "usage_size";
    static final String KEY_USAGE_OFFSET = "usage_offset";
    static final String KEY_USAGE_RESET = "usage_reset";
    static final String KEY_UPDATE_IN_MUSE = "update_in_muse";
    static final String KEY_USAGE_TOKENS = "usage_tokens";
    static final String KEY_AVATAR_CHROMA_KEY = "avatar_chroma_key";
    static final String KEY_RECORDABLE_CALLS = "recordable_calls";
    static final String KEY_HIDE_UPSELL = "hide_upsell";
    static final String KEY_HIDE_CALL = "hide_call_button";
    static final String KEY_CHAT_TEXT_SIZE = "chat_text_size";
    static final String KEY_HIDE_TABS = "hide_tabs";
    static final String KEY_HIDE_CALL_WINDOW = "hide_call_window";
    static final String KEY_HIDE_NAME = "hide_name";
    static final String KEY_HIDE_ACTIVITY = "hide_activity";

    private static final String KEY_MIGRATED = "migrated";
    private static final String UI_PREFS = "ui";
    private static final String KEY_LANGUAGE = "language";
    private static final String REPO = "https://github.com/midori01/MuseMod";

    private final List<Runnable> binders = new ArrayList<>();
    private SharedPreferences prefs;
    private TextView status, stop;
    // Delivered once per process, so it has to outlive the activity.
    private static volatile XposedService service;
    private volatile String framework;

    @Override
    protected void attachBaseContext(Context base) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            String tag = base.getSharedPreferences(UI_PREFS, MODE_PRIVATE).getString(KEY_LANGUAGE, "");
            if (!tag.isEmpty()) {
                Configuration config = new Configuration(base.getResources().getConfiguration());
                config.setLocale(Locale.forLanguageTag(tag));
                base = base.createConfigurationContext(config);
            }
        }
        super.attachBaseContext(base);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        XposedService known = service;
        if (known != null) connect(known);
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService bound) {
                service = bound;
                connect(bound);
            }

            @Override
            public void onServiceDied(XposedService died) {
                if (service != died) return;
                service = null;
                runOnUiThread(SettingsActivity.this::recreate);
            }
        });

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(20), dp(16), dp(28));
        content.addView(header());

        content.addView(sectionTitle(R.string.section_appearance));
        content.addView(toggleTile(KEY_TRANSPARENT_WIDGETS, true, R.drawable.ic_widgets,
            R.string.transparent_widgets_title, R.string.transparent_widgets_summary, false, true, false, null));
        content.addView(toggleTile(KEY_AVATAR_CHROMA_KEY, false, R.drawable.ic_auto_awesome,
            R.string.avatar_chroma_key_title, R.string.avatar_chroma_key_summary, false, false, false, null));
        content.addView(sliderTile(KEY_CHAT_TEXT_SIZE, 100, 80, 150, 5, R.drawable.ic_format_size,
            R.string.chat_text_title, R.string.chat_text_summary, false, value -> value + "%"));
        content.addView(toggleTile(KEY_HIDE_NAME, false, R.drawable.ic_label_off,
            R.string.hide_name_title, R.string.hide_name_summary, false, false, false, null));
        content.addView(toggleTile(KEY_HIDE_ACTIVITY, false, R.drawable.ic_speaker_notes_off,
            R.string.hide_activity_title, R.string.hide_activity_summary, false, false, false, null));
        content.addView(toggleTile(KEY_HIDE_UPSELL, false, R.drawable.ic_visibility_off,
            R.string.hide_upsell_title, R.string.hide_upsell_summary, false, false, false, null));
        content.addView(toggleTile(KEY_HIDE_CALL, false, R.drawable.ic_phone_disabled,
            R.string.hide_call_title, R.string.hide_call_summary, false, false, false, null));
        content.addView(toggleTile(KEY_HIDE_TABS, false, R.drawable.ic_bottom_navigation,
            R.string.hide_tabs_title, R.string.hide_tabs_summary, false, false, true, null));

        content.addView(sectionTitle(R.string.section_usage));
        LinearLayout options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        options.setVisibility(View.GONE);
        options.addView(toggleTile(KEY_USAGE_REMAINING, false, 0,
            R.string.usage_remaining_title, R.string.usage_remaining_summary, true, false, false, null));
        options.addView(toggleTile(KEY_USAGE_TOKENS, false, 0,
            R.string.usage_tokens_title, R.string.usage_tokens_summary, true, false, false, null));
        options.addView(toggleTile(KEY_USAGE_RESET, false, 0,
            R.string.usage_reset_title, R.string.usage_reset_summary, true, false, false, null));
        options.addView(sliderTile(KEY_USAGE_SIZE, 100, 80, 130, 5, 0, R.string.usage_size_title, 0, false,
            value -> value + "%"));
        options.addView(sliderTile(KEY_USAGE_OFFSET, 0, -30, 30, 1, 0, R.string.usage_offset_title, 0, true,
            value -> value == 0 ? getString(R.string.usage_offset_default)
                : getString(value < 0 ? R.string.usage_offset_up : R.string.usage_offset_down, Math.abs(value))));
        LinearLayout usageGroup = new LinearLayout(this);
        usageGroup.setOrientation(LinearLayout.VERTICAL);
        usageGroup.addView(toggleTile(KEY_USAGE_INDICATOR, false, R.drawable.ic_data_usage,
            R.string.usage_indicator_title, R.string.usage_indicator_summary, false, true, true, options));
        usageGroup.addView(options);
        LayoutTransition transition = new LayoutTransition();
        transition.setDuration(150);
        transition.setStartDelay(LayoutTransition.APPEARING, 0);
        transition.setAnimateParentHierarchy(false);
        usageGroup.setLayoutTransition(transition);
        content.addView(usageGroup);

        content.addView(sectionTitle(R.string.section_calls));
        content.addView(toggleTile(KEY_RECORDABLE_CALLS, false, R.drawable.ic_call,
            R.string.recordable_calls_title, R.string.recordable_calls_summary, false, true, false, null));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            content.addView(toggleTile(KEY_HIDE_CALL_WINDOW, false, R.drawable.ic_picture_in_picture,
                R.string.hide_call_window_title, R.string.hide_call_window_summary, false, false, true, null));
        }

        content.addView(sectionTitle(R.string.section_updates));
        content.addView(toggleTile(KEY_UPDATE_IN_MUSE, true, R.drawable.ic_system_update,
            R.string.update_in_muse_title, R.string.update_in_muse_summary, false, true, true, null));

        TextView note = text(getString(R.string.settings_note), 13, android.R.attr.textColorSecondary);
        note.setPadding(dp(20), dp(20), dp(20), 0);
        content.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(scroll);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !isDark()) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(light, light);
        }
    }

    private TextView sectionTitle(int titleRes) {
        TextView view = new TextView(this);
        view.setText(titleRes);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setTextColor(accentColor());
        view.setPadding(dp(20), dp(24), dp(20), dp(8));
        return view;
    }

    // Toggles stay disabled until the framework service hands over the
    // remote preferences the hooks read.
    private LinearLayout toggleTile(String key, boolean def, int iconRes, int title, int summary,
                                    boolean sub, boolean first, boolean last, View options) {
        LinearLayout row = row(iconRes, title, summary, sub);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (!first) lp.topMargin = dp(2);
        row.setLayoutParams(lp);
        setTileBackground(row, first, last);
        Switch toggle = new Switch(this);
        if (sub) {
            toggle.setScaleX(0.85f);
            toggle.setScaleY(0.85f);
        }
        toggle.setChecked(def);
        toggle.setEnabled(false);
        binders.add(() -> {
            boolean checked = prefs.getBoolean(key, def);
            toggle.setChecked(checked);
            toggle.setEnabled(true);
            if (options != null) {
                options.setVisibility(checked ? View.VISIBLE : View.GONE);
                setTileBackground(row, true, !checked);
            }
            toggle.setOnCheckedChangeListener((v, isChecked) -> {
                SharedPreferences.Editor editor = prefs.edit().putBoolean(key, isChecked);
                if (key.equals(KEY_USAGE_REMAINING)) editor.putLong(KEY_REMAINING_SET, System.currentTimeMillis());
                editor.apply();
                if (key.equals(KEY_AVATAR_CHROMA_KEY)) checkRestart(isChecked);
                if (options != null) {
                    options.setVisibility(isChecked ? View.VISIBLE : View.GONE);
                    setTileBackground(row, true, !isChecked);
                }
            });
            row.setOnClickListener(v -> toggle.toggle());
        });
        row.addView(toggle);
        return row;
    }

    // Tapping the value goes back to the default.
    private LinearLayout sliderTile(String key, int def, int min, int max, int step, int iconRes, int title,
                                    int summary, boolean last, IntFunction<String> format) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        boolean sub = iconRes == 0;
        tile.setPadding(sub ? dp(76) : 0, sub ? dp(6) : 0, sub ? dp(20) : 0, dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        tile.setLayoutParams(lp);
        setTileBackground(tile, false, last);

        LinearLayout labels;
        if (sub) {
            labels = new LinearLayout(this);
            labels.setGravity(Gravity.CENTER_VERTICAL);
            labels.addView(text(getString(title), 15, android.R.attr.textColorPrimary),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        } else {
            labels = row(iconRes, title, summary, false);
            labels.setPadding(dp(20), dp(16), dp(20), 0);
        }
        TextView value = text(format.apply(def), 13, android.R.attr.textColorSecondary);
        value.setPadding(dp(sub ? 24 : 12), dp(10), 0, dp(10));
        labels.addView(value);
        tile.addView(labels);

        SeekBar bar = new SeekBar(this);
        bar.setMax((max - min) / step);
        bar.setProgress((def - min) / step);
        bar.setPadding(dp(8), dp(4), dp(8), dp(10));
        bar.setContentDescription(getString(title));
        bar.setEnabled(false);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        barLp.leftMargin = sub ? -dp(8) : dp(68);
        barLp.rightMargin = sub ? 0 : dp(12);
        tile.addView(bar, barLp);
        binders.add(() -> {
            int current = prefs.getInt(key, def);
            bar.setProgress((current - min) / step);
            value.setText(format.apply(current));
            bar.setEnabled(true);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int now = min + progress * step;
                    value.setText(format.apply(now));
                    prefs.edit().putInt(key, now).apply();
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
            value.setOnClickListener(v -> bar.setProgress((def - min) / step));
        });
        return tile;
    }

    private LinearLayout header() {
        int accent = accentColor();
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(20), dp(20), dp(18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {alpha(accent, 0x4D), alpha(accent, 0x14)});
        bg.setCornerRadius(dp(28));
        header.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        header.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getDrawable(R.mipmap.ic_launcher));
        top.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(16), 0, dp(8), 0);
        TextView title = text(getString(R.string.app_name), 26, android.R.attr.textColorPrimary);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titles.addView(title);
        titles.addView(text(getString(R.string.tagline), 14, android.R.attr.textColorSecondary));
        top.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        top.addView(languageButton());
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
        status.setMaxLines(2);
        stop = chip(getString(R.string.force_stop));
        stop.setOnClickListener(v -> forceStopMuse());
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(dp(4), dp(12), 0, 0);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        statusLp.rightMargin = dp(8);
        bottom.addView(status, statusLp);
        ((LinearLayout.LayoutParams) stop.getLayoutParams()).rightMargin = 0;
        bottom.addView(stop);
        header.addView(bottom);
        setStatus(getString(R.string.status_inactive), attrColor(android.R.attr.textColorSecondary));
        return header;
    }

    private View languageButton() {
        int primary = attrColor(android.R.attr.textColorPrimary);
        FrameLayout button = new FrameLayout(this);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(attrColor(android.R.attr.colorControlHighlight)),
            round(alpha(primary, 0x1A), dp(18)), null));
        button.setContentDescription(getString(R.string.language));
        button.setOnClickListener(this::showLanguageMenu);
        ImageView globe = new ImageView(this);
        Drawable drawable = getDrawable(R.drawable.ic_language);
        if (drawable != null) {
            drawable = drawable.mutate();
            drawable.setTint(primary);
            globe.setImageDrawable(drawable);
        }
        button.addView(globe, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
        lp.gravity = Gravity.TOP;
        button.setLayoutParams(lp);
        return button;
    }

    private void showLanguageMenu(View anchor) {
        String[] names = getResources().getStringArray(R.array.language_names);
        String[] tags = getResources().getStringArray(R.array.language_tags);
        int selected = currentLanguageIndex(tags);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(8), dp(8), dp(8), dp(8));
        ScrollView panel = new ScrollView(this);
        panel.setBackground(round(menuColor(), dp(24)));
        panel.setClipToOutline(true);
        panel.setVerticalScrollBarEnabled(false);
        panel.addView(list);
        PopupWindow menu = new PopupWindow(panel, dp(232), LinearLayout.LayoutParams.WRAP_CONTENT, true);
        for (int i = 0; i < names.length; i++) {
            int index = i;
            boolean current = i == selected;
            TextView item = text(names[i], 15, android.R.attr.textColorPrimary);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(16), 0, dp(14), 0);
            item.setSelected(current);
            if (current) {
                item.setTextColor(accentColor());
                item.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                Drawable check = getDrawable(R.drawable.ic_check).mutate();
                check.setTint(accentColor());
                check.setBounds(0, 0, dp(20), dp(20));
                item.setCompoundDrawablesRelative(null, null, check, null);
            }
            item.setBackground(new RippleDrawable(ColorStateList.valueOf(attrColor(android.R.attr.colorControlHighlight)),
                current ? round(alpha(accentColor(), 0x24), dp(16)) : null, round(0xFFFFFFFF, dp(16))));
            item.setOnClickListener(v -> {
                menu.dismiss();
                if (!current) applyLanguage(tags[index]);
            });
            list.addView(item, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));
        }
        menu.setElevation(dp(8));
        menu.showAsDropDown(anchor, anchor.getWidth() - menu.getWidth(), dp(8));
        panel.setPivotX(menu.getWidth());
        panel.setPivotY(0);
        panel.setAlpha(0);
        panel.setScaleX(0.9f);
        panel.setScaleY(0.9f);
        panel.animate().alpha(1).scaleX(1).scaleY(1).setDuration(160).setInterpolator(new DecelerateInterpolator());
    }

    private int menuColor() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return getColor(isDark() ? android.R.color.system_neutral1_800 : android.R.color.system_neutral1_10);
        }
        return attrColor(android.R.attr.colorBackgroundFloating);
    }

    private int currentLanguageIndex(String[] tags) {
        String currentTag;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LocaleList locales = getSystemService(LocaleManager.class).getApplicationLocales();
            if (locales.isEmpty()) return 0;
            Locale locale = locales.get(0);
            int exact = findTag(tags, locale.toLanguageTag());
            if (exact >= 0) return exact;
            currentTag = fallbackTag(locale);
        } else {
            currentTag = getSharedPreferences(UI_PREFS, MODE_PRIVATE).getString(KEY_LANGUAGE, "");
            if (currentTag.isEmpty()) return 0;
        }
        int match = findTag(tags, currentTag);
        return match >= 0 ? match : 0;
    }

    private static int findTag(String[] tags, String target) {
        for (int i = 1; i < tags.length; i++) {
            if (tags[i].equalsIgnoreCase(target)) return i;
        }
        return -1;
    }

    private static String fallbackTag(Locale locale) {
        String lang = locale.getLanguage();
        if ("zh".equals(lang)) {
            String script = locale.getScript();
            String country = locale.getCountry();
            if ("Hans".equalsIgnoreCase(script)) return "zh-CN";
            if ("Hant".equalsIgnoreCase(script)) {
                return "HK".equalsIgnoreCase(country) || "MO".equalsIgnoreCase(country) ? "zh-HK" : "zh-TW";
            }
            if ("HK".equalsIgnoreCase(country) || "MO".equalsIgnoreCase(country)) return "zh-HK";
            if ("TW".equalsIgnoreCase(country)) return "zh-TW";
            return "zh-CN";
        }
        return lang;
    }

    private void applyLanguage(String tag) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LocaleList list = tag.isEmpty() ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(tag);
            getSystemService(LocaleManager.class).setApplicationLocales(list);
        } else {
            getSharedPreferences(UI_PREFS, MODE_PRIVATE).edit().putString(KEY_LANGUAGE, tag).commit();
            recreate();
        }
    }

    private TextView chip(CharSequence value) {
        TextView view = text(value, 13, android.R.attr.textColorPrimary);
        view.setPadding(dp(12), dp(6), dp(12), dp(6));
        highlight(view, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        view.setLayoutParams(lp);
        return view;
    }

    private void highlight(TextView chip, boolean on) {
        int primary = attrColor(android.R.attr.textColorPrimary);
        chip.setTextColor(on ? onAccentColor() : primary);
        chip.setBackground(round(on ? accentColor() : alpha(primary, 0x1A), dp(16)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (framework != null) checkRestart(null);
    }

    // Muse needs a restart when it still runs an older module, or when the
    // avatar option was turned on after its process started.
    private void connect(XposedService bound) {
        new Thread(() -> {
            try {
                framework = getString(R.string.status_active, bound.getFrameworkName(), bound.getFrameworkVersion(), bound.getApiVersion());
                checkRestart(null);
                load(bound.getRemotePreferences(PREFS));
            } catch (XposedService.ServiceException ignored) {
            }
        }).start();
    }

    private void checkRestart(Boolean avatar) {
        new Thread(() -> {
            boolean stale = false;
            int pid = 0;
            try {
                for (HookedTarget target : service.getRunningTargets()) {
                    if (target.getProcessName().equals(MainHook.TARGET_PKG)) pid = target.getPid();
                    stale |= target.getState() == HookedTarget.State.STALE;
                }
            } catch (Throwable ignored) {
            }
            int muse = pid;
            boolean old = stale;
            runOnUiThread(() -> {
                SharedPreferences state = getPreferences(MODE_PRIVATE);
                int changed = state.getInt("avatar_pid", 0);
                if (avatar != null && muse != 0) {
                    int now = avatar ? muse : -muse;
                    changed = changed == -now ? 0 : now;
                    state.edit().putInt("avatar_pid", changed).apply();
                }
                boolean restart = old || muse != 0 && changed == muse;
                highlight(stop, restart);
                setStatus(restart ? getString(R.string.status_restart) : framework, restart ? 0xFFF9AB00 : 0xFF34A853);
            });
        }).start();
    }

    private void setStatus(String value, int dot) {
        SpannableString text = new SpannableString("\u25CF  " + value);
        text.setSpan(new ForegroundColorSpan(dot), 0, 1, 0);
        status.setText(text);
    }

    private void setTileBackground(View tile, boolean first, boolean last) {
        float top = dp(first ? 24 : 6);
        float bottom = dp(last ? 24 : 6);
        float[] radii = {top, top, top, top, bottom, bottom, bottom, bottom};
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(attrColor(android.R.attr.colorBackgroundFloating));
        bg.setCornerRadii(radii);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadii(radii);
        tile.setBackground(new RippleDrawable(
            ColorStateList.valueOf(attrColor(android.R.attr.colorControlHighlight)), bg, mask));
    }

    private LinearLayout row(int iconRes, int title, int summary, boolean sub) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(sub ? dp(76) : dp(20), dp(sub ? 14 : 16), dp(20), dp(sub ? 14 : 16));
        if (!sub && iconRes != 0) {
            int accent = accentColor();
            FrameLayout badge = new FrameLayout(this);
            badge.setBackground(round(alpha(accent, 0x29), dp(20)));
            ImageView icon = new ImageView(this);
            Drawable drawable = getDrawable(iconRes);
            if (drawable != null) {
                drawable = drawable.mutate();
                drawable.setTint(accent);
                icon.setImageDrawable(drawable);
            }
            badge.addView(icon, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(dp(40), dp(40));
            badgeLp.rightMargin = dp(16);
            row.addView(badge, badgeLp);
        }
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(getString(title), sub ? 15 : 16, android.R.attr.textColorPrimary));
        TextView desc = text(getString(summary), sub ? 13 : 14, android.R.attr.textColorSecondary);
        desc.setPadding(0, dp(2), 0, 0);
        desc.setLineSpacing(dp(2), 1f);
        labels.addView(desc);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        labelLp.rightMargin = dp(12);
        row.addView(labels, labelLp);
        return row;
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
            // LSPosed drops the old process a moment later.
            stop.postDelayed(() -> {
                if (framework != null) checkRestart(null);
            }, 1000);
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

    private boolean isDark() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private int accentColor() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return getColor(isDark() ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
        }
        return attrColor(android.R.attr.colorAccent);
    }

    private int onAccentColor() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return getColor(isDark() ? android.R.color.system_accent1_800 : android.R.color.system_neutral1_0);
        }
        return attrColor(android.R.attr.colorBackground);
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
                JSONObject release = Updates.latest();
                String tag = release.getString("tag_name");
                String url = release.getString("html_url");
                boolean newer = Updates.newer(tag.replaceFirst("^v", ""), versionName());
                runOnUiThread(() -> {
                    if (!newer) {
                        chip.setText(R.string.update_latest);
                        return;
                    }
                    chip.setText(getString(R.string.update_available, tag));
                    highlight(chip, true);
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
