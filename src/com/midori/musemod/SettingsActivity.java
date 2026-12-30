package com.midori.musemod;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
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
import android.os.ParcelFileDescriptor;
import android.os.LocaleList;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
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
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.libxposed.service.HookedTarget;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

public class SettingsActivity extends Activity {
    static final String PREFS = "settings";
    static final String KEY_TRANSPARENT_WIDGETS = "transparent_widgets";
    static final String KEY_WIDGET_TRANSPARENCY = "widget_transparency";
    static final String KEY_USAGE_INDICATOR = "usage_indicator";
    static final String KEY_USAGE_REMAINING = "usage_remaining";
    static final String KEY_REMAINING_SET = "usage_remaining_set";
    static final String KEY_USAGE_SIZE = "usage_size";
    static final String KEY_USAGE_OFFSET = "usage_offset";
    static final String KEY_USAGE_TRANSPARENCY = "usage_transparency";
    static final String KEY_USAGE_RESET = "usage_reset";
    static final String KEY_UPDATE_IN_MUSE = "update_in_muse";
    static final String KEY_USAGE_TOKENS = "usage_tokens";
    static final String KEY_ROUNDED_AVATAR = "rounded_avatar";
    static final String KEY_AVATAR_CORNER = "avatar_corner";
    static final String KEY_AVATAR_CHROMA_KEY = "avatar_chroma_key";
    static final String KEY_RECORDABLE_CALLS = "recordable_calls";
    static final String KEY_HIDE_UPSELL = "hide_upsell";
    static final String KEY_HIDE_PROMPTS = "hide_prompts";
    static final String KEY_APP_ICON = "app_icon";
    static final String KEY_APP_ICON_HASH = "app_icon_hash";
    private static final String THEME_ICON = "/data/system/theme_magic/customized_icons/" + MainHook.TARGET_PKG + ".png";
    static final String KEY_HIDE_CALL = "hide_call_button";
    static final String KEY_CHAT_TEXT_SIZE = "chat_text_size";
    static final String KEY_MATERIAL_COLORS = "material_colors";
    static final String KEY_MATERIAL_SET = "material_colors_set";
    static final String KEY_HIDE_TABS = "hide_tabs";
    static final String KEY_HIDDEN_TABS = "hidden_tabs";
    static final String KEY_HIDE_MENU = "hide_menu_button";
    static final String KEY_AGENT_FILES = "agent_files";
    static final String KEY_NETWORK_CHATS = "network_chats";
    static final String KEY_HIDE_CALL_WINDOW = "hide_call_window";
    static final String KEY_HIDE_NAME = "hide_name";
    static final String KEY_HIDE_ACTIVITY = "hide_activity";
    static final String KEY_NAME_IN_FRONT = "name_in_front";
    static final String KEY_NAME_TRANSPARENCY = "name_transparency";

    private static final String KEY_MIGRATED = "migrated";
    private static final String UI_PREFS = "ui";
    private static final String KEY_LANGUAGE = "language";
    private static final String REPO = "https://github.com/midori01/MuseMod";

    private static final String KEY_PAGE = "page";
    private static final int PAGE_NONE = 0;
    private static final int PAGE_USAGE = 1;
    private static final int PAGE_TABS = 2;
    private static final int PAGE_NAME = 3;
    private static final int PAGE_AVATAR = 4;
    private static final String[] TAB_IDS = {
        "chat", "feed", "explore", "goals", "connections", "connectors", "library"
    };
    private static final int[] TAB_TITLES = {
        R.string.tab_chat, R.string.tab_feed, R.string.tab_explore, R.string.tab_goals,
        R.string.tab_connections, R.string.tab_connectors, R.string.tab_library
    };
    private static final int[] TAB_ICONS = {
        R.drawable.ic_chat, R.drawable.ic_article, R.drawable.ic_lightbulb, R.drawable.ic_flag,
        R.drawable.ic_people, R.drawable.ic_extension, R.drawable.ic_library
    };

    private Switch iconSwitch;
    private Runnable materialBinder;
    private final List<Runnable> binders = new ArrayList<>();
    private SharedPreferences prefs;
    private TextView status, hooks, stop, usageState, tabsState;
    private final Runnable restartCheck = this::checkRestart;
    private String checkedOptions;
    private int restartChecks;
    private FrameLayout root;
    private View detail;
    private final Map<Integer, View> navTiles = new LinkedHashMap<>();
    private LinearLayout usageOptions;
    private ScrollView mainScroll;
    private boolean wide;
    private int page = PAGE_NONE;
    // Delivered once per process, so it has to outlive the activity.
    private static volatile XposedService service;
    private static volatile WeakReference<SettingsActivity> active = new WeakReference<>(null);
    // The library keeps its listener forever, so it must not hold an activity.
    private static final XposedServiceHelper.OnServiceListener LISTENER = new XposedServiceHelper.OnServiceListener() {
        @Override
        public void onServiceBind(XposedService bound) {
            service = bound;
            SettingsActivity activity = active.get();
            if (activity != null) activity.connect(bound);
        }

        @Override
        public void onServiceDied(XposedService died) {
            if (service != died) return;
            service = null;
            SettingsActivity activity = active.get();
            if (activity != null) activity.runOnUiThread(activity::recreate);
        }
    };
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
        active = new WeakReference<>(this);
        XposedServiceHelper.registerListener(LISTENER);

        if (savedInstanceState != null) page = savedInstanceState.getInt(KEY_PAGE, PAGE_NONE);
        wide = getResources().getConfiguration().screenWidthDp >= 840;

        LinearLayout first = pageContainer();
        LinearLayout second = wide ? pageContainer() : first;
        mainPage(first, second);
        if (wide) second.getChildAt(0).setPadding(dp(20), dp(4), dp(20), dp(8));
        // Detail pages cover the page in the root, which is the right half on wide screens.
        root = new FrameLayout(this);
        mainScroll = scroll(second);
        root.addView(mainScroll);
        View screen = root;
        if (wide) {
            LinearLayout halves = new LinearLayout(this);
            halves.addView(scroll(first), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));
            halves.addView(root, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));
            screen = halves;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            screen.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(screen);
        if (page != PAGE_NONE) showDetail(page, false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !isDark()) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(light, light);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_PAGE, page);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (page != PAGE_NONE) {
            closeDetail();
            return;
        }
        super.onBackPressed();
    }

    private void mainPage(LinearLayout first, LinearLayout second) {
        first.addView(header());

        first.addView(sectionTitle(R.string.section_avatar));
        View usage = navTile(PAGE_USAGE, R.drawable.ic_data_usage, R.string.usage_indicator_title, R.string.usage_state_off);
        usageState = summary(usage);
        group(first,
            navTile(PAGE_AVATAR, R.drawable.ic_auto_awesome, R.string.avatar_page_title, R.string.avatar_page_summary),
            navTile(PAGE_NAME, R.drawable.ic_label, R.string.name_page_title, R.string.name_page_summary),
            usage);

        first.addView(sectionTitle(R.string.section_interface));
        View tabs = navTile(PAGE_TABS, R.drawable.ic_bottom_navigation, R.string.tabs_title, R.string.tabs_all);
        tabsState = summary(tabs);
        group(first,
            tabs,
            toggleTile(KEY_HIDE_MENU, false, R.drawable.ic_menu_off,
                R.string.hide_menu_title, R.string.hide_menu_summary),
            toggleTile(KEY_HIDE_CALL, false, R.drawable.ic_phone_disabled,
                R.string.hide_call_title, R.string.hide_call_summary),
            toggleTile(KEY_NETWORK_CHATS, false, R.drawable.ic_forum,
                R.string.network_chats_title, R.string.network_chats_summary),
            sliderTile(KEY_CHAT_TEXT_SIZE, 100, 80, 150, 5, R.drawable.ic_format_size,
                R.string.chat_text_title, R.string.chat_text_summary, value -> value + "%"),
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? toggleTile(KEY_MATERIAL_COLORS, false, R.drawable.ic_palette,
                    R.string.material_colors_title, R.string.material_colors_summary)
                : null,
            toggleTile(KEY_AGENT_FILES, false, R.drawable.ic_folder,
                R.string.agent_files_title, R.string.agent_files_summary),
            sliderTile(KEY_WIDGET_TRANSPARENCY, 0, 0, 100, 5, R.drawable.ic_opacity,
                R.string.widget_transparency_title, R.string.widget_transparency_summary, value -> value + "%"));

        second.addView(sectionTitle(R.string.section_blocking));
        group(second,
            toggleTile(KEY_HIDE_UPSELL, false, R.drawable.ic_visibility_off,
                R.string.hide_upsell_title, R.string.hide_upsell_summary),
            toggleTile(KEY_HIDE_PROMPTS, false, R.drawable.ic_notifications_off,
                R.string.hide_prompts_title, R.string.hide_prompts_summary));

        second.addView(sectionTitle(R.string.section_calls));
        group(second,
            toggleTile(KEY_RECORDABLE_CALLS, false, R.drawable.ic_call,
                R.string.recordable_calls_title, R.string.recordable_calls_summary),
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? toggleTile(KEY_HIDE_CALL_WINDOW, false, R.drawable.ic_picture_in_picture,
                    R.string.hide_call_window_title, R.string.hide_call_window_summary)
                : null);

        second.addView(sectionTitle(R.string.section_updates));
        group(second,
            toggleTile(KEY_UPDATE_IN_MUSE, true, R.drawable.ic_system_update,
                R.string.update_in_muse_title, R.string.update_in_muse_summary));

        TextView note = text(getString(R.string.settings_note), 13, android.R.attr.textColorSecondary);
        note.setPadding(dp(20), dp(20), dp(20), 0);
        second.addView(note);
    }

    private LinearLayout pageContainer() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(20), dp(16), dp(28));
        return content;
    }

    private ScrollView scroll(View content) {
        ScrollView view = new ScrollView(this);
        view.addView(content);
        view.setVerticalScrollBarEnabled(false);
        return view;
    }

    private void showDetail(int target, boolean animate) {
        if (detail != null) root.removeView(detail);
        page = target;
        usageOptions = null;
        detail = scroll(target == PAGE_TABS ? tabsPage() : target == PAGE_NAME ? namePage()
            : target == PAGE_AVATAR ? avatarPage() : usagePage());
        root.addView(detail);
        mainScroll.setVisibility(View.GONE);
        updateSelection();
        if (animate) {
            detail.setAlpha(0f);
            detail.setTranslationX(dp(24));
            detail.animate().alpha(1f).translationX(0f).setDuration(180)
                .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private void closeDetail() {
        page = PAGE_NONE;
        root.removeView(detail);
        detail = null;
        usageOptions = null;
        mainScroll.setVisibility(View.VISIBLE);
        updateSelection();
    }

    private LinearLayout pageHeader(int titleRes) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, dp(8), dp(16));
        ImageView back = new ImageView(this);
        Drawable arrow = getDrawable(R.drawable.ic_arrow_back);
        if (arrow != null) {
            arrow = arrow.mutate();
            arrow.setTint(attrColor(android.R.attr.textColorPrimary));
            back.setImageDrawable(arrow);
        }
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setContentDescription(getString(R.string.back));
        back.setBackground(new RippleDrawable(
            ColorStateList.valueOf(attrColor(android.R.attr.colorControlHighlight)), null, round(0xFFFFFFFF, dp(24))));
        back.setOnClickListener(v -> closeDetail());
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        backLp.rightMargin = dp(4);
        bar.addView(back, backLp);
        TextView title = text(getString(titleRes), 24, android.R.attr.textColorPrimary);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bar.addView(title);
        return bar;
    }

    private LinearLayout usagePage() {
        LinearLayout content = pageContainer();
        content.addView(pageHeader(R.string.usage_indicator_title));

        LinearLayout options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams optLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        optLp.topMargin = dp(12);
        options.setLayoutParams(optLp);

        group(content, toggleTile(KEY_USAGE_INDICATOR, false, R.drawable.ic_data_usage,
            R.string.usage_indicator_title, R.string.usage_indicator_summary));

        group(options,
            toggleTile(KEY_USAGE_REMAINING, false, R.drawable.ic_hourglass,
                R.string.usage_remaining_title, R.string.usage_remaining_summary),
            toggleTile(KEY_USAGE_TOKENS, false, R.drawable.ic_tag,
                R.string.usage_tokens_title, R.string.usage_tokens_summary),
            toggleTile(KEY_USAGE_RESET, false, R.drawable.ic_schedule,
                R.string.usage_reset_title, R.string.usage_reset_summary),
            sliderTile(KEY_USAGE_SIZE, 100, 80, 130, 5, R.drawable.ic_format_size, R.string.usage_size_title, 0,
                value -> value + "%"),
            sliderTile(KEY_USAGE_TRANSPARENCY, 0, 0, 80, 5, R.drawable.ic_opacity, R.string.usage_transparency_title, 0,
                value -> value + "%"),
            sliderTile(KEY_USAGE_OFFSET, 0, -30, 30, 1, R.drawable.ic_swap_vert, R.string.usage_offset_title, 0,
                value -> value == 0 ? getString(R.string.usage_offset_default)
                    : getString(value < 0 ? R.string.usage_offset_up : R.string.usage_offset_down, Math.abs(value))));
        content.addView(options);

        usageOptions = options;
        bind(this::updateStates);
        return content;
    }

    private LinearLayout namePage() {
        LinearLayout content = pageContainer();
        content.addView(pageHeader(R.string.name_page_title));
        group(content,
            toggleTile(KEY_HIDE_NAME, false, R.drawable.ic_label_off, R.string.hide_name_title, R.string.hide_name_summary),
            toggleTile(KEY_HIDE_ACTIVITY, false, R.drawable.ic_speaker_notes_off, R.string.hide_activity_title, R.string.hide_activity_summary),
            toggleTile(KEY_NAME_IN_FRONT, false, R.drawable.ic_flip_to_front, R.string.name_in_front_title, R.string.name_in_front_summary),
            sliderTile(KEY_NAME_TRANSPARENCY, 0, 0, 100, 5, R.drawable.ic_opacity, R.string.name_transparency_title,
                R.string.name_transparency_summary, value -> value + "%"));
        return content;
    }

    private LinearLayout avatarPage() {
        LinearLayout content = pageContainer();
        content.addView(pageHeader(R.string.avatar_page_title));
        group(content,
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? toggleTile(KEY_AVATAR_CHROMA_KEY, false, R.drawable.ic_auto_awesome, R.string.avatar_chroma_key_title, R.string.avatar_chroma_key_summary)
                : null,
            sliderTile(KEY_AVATAR_CORNER, AvatarShape.CIRCLE, 10, AvatarShape.CIRCLE, 2, R.drawable.ic_rounded_corner, R.string.avatar_corner_title,
                R.string.avatar_corner_summary, value -> value == AvatarShape.CIRCLE ? getString(R.string.avatar_corner_circle) : value + "%"),
            toggleTile(KEY_TRANSPARENT_WIDGETS, true, R.drawable.ic_widgets, R.string.transparent_widgets_title, R.string.transparent_widgets_summary),
            toggleTile(KEY_APP_ICON, false, R.drawable.ic_face, R.string.app_icon_title, R.string.app_icon_summary));
        return content;
    }

    private LinearLayout tabsPage() {
        LinearLayout content = pageContainer();
        content.addView(pageHeader(R.string.tabs_title));

        LinearLayout showRow = row(R.drawable.ic_bottom_navigation, R.string.tabs_show, 0);
        Switch showSwitch = new Switch(this);
        showSwitch.setChecked(true);
        showSwitch.setEnabled(false);
        showRow.addView(showSwitch);
        group(content, showRow);

        LinearLayout tabGroup = new LinearLayout(this);
        tabGroup.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams groupLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        groupLp.topMargin = dp(12);
        tabGroup.setLayoutParams(groupLp);

        List<String> listed = listedTabs();
        // Muse can also show tabs that have no switch here, such as spaces.
        Set<String> offered = new LinkedHashSet<>(listed);
        for (String id : getPreferences(MODE_PRIVATE).getString("tabs", "").split(",")) {
            if (!id.isEmpty()) offered.add(id);
        }
        List<Switch> switches = new ArrayList<>();
        List<View> rows = new ArrayList<>();
        for (String id : listed) {
            int tab = Arrays.asList(TAB_IDS).indexOf(id);
            LinearLayout item = row(TAB_ICONS[tab], TAB_TITLES[tab], 0);
            Switch toggle = new Switch(this);
            toggle.setChecked(true);
            toggle.setEnabled(false);
            item.addView(toggle);
            switches.add(toggle);
            rows.add(item);
        }
        group(tabGroup, rows.toArray(new View[0]));
        content.addView(tabGroup);

        TextView note = text(getString(R.string.tabs_note), 13, android.R.attr.textColorSecondary);
        note.setPadding(dp(20), dp(16), dp(20), 0);
        content.addView(note);

        bind(() -> {
            boolean barHidden = prefs.getBoolean(KEY_HIDE_TABS, false);
            Set<String> hidden = readHiddenTabs();
            showSwitch.setOnCheckedChangeListener(null);
            showSwitch.setChecked(!barHidden);
            showSwitch.setEnabled(true);
            setGroupEnabled(tabGroup, !barHidden);
            showRow.setOnClickListener(v -> showSwitch.toggle());

            for (int i = 0; i < listed.size(); i++) {
                String id = listed.get(i);
                Switch toggle = switches.get(i);
                View item = rows.get(i);
                toggle.setOnCheckedChangeListener(null);
                toggle.setChecked(!hidden.contains(id));
                toggle.setOnCheckedChangeListener((v, shown) -> {
                    Set<String> current = readHiddenTabs();
                    if (shown) {
                        if (current.remove(id)) writeHiddenTabs(current);
                    } else {
                        current.add(id);
                        writeHiddenTabs(current);
                        if (current.containsAll(offered)) showSwitch.setChecked(false);
                    }
                    updateStates();
                });
                item.setOnClickListener(v -> {
                    if (toggle.isEnabled()) toggle.toggle();
                });
            }

            showSwitch.setOnCheckedChangeListener((v, shown) -> {
                prefs.edit().putBoolean(KEY_HIDE_TABS, !shown).apply();
                setGroupEnabled(tabGroup, shown);
                if (shown && switches.stream().noneMatch(Switch::isChecked)) {
                    Set<String> current = readHiddenTabs();
                    current.removeAll(listed);
                    writeHiddenTabs(current);
                    switches.forEach(toggle -> toggle.setChecked(true));
                }
                updateStates();
            });
        });
        return content;
    }

    private List<String> listedTabs() {
        List<String> listed = new ArrayList<>(Arrays.asList(TAB_IDS));
        listed.retainAll(Arrays.asList(getPreferences(MODE_PRIVATE).getString("tabs", "").split(",")));
        return listed.isEmpty() ? Arrays.asList(TAB_IDS) : listed;
    }

    private Set<String> readHiddenTabs() {
        Set<String> result = new LinkedHashSet<>();
        String raw = prefs.getString(KEY_HIDDEN_TABS, "");
        if (raw == null || raw.isEmpty()) return result;
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) result.add(trimmed);
        }
        return result;
    }

    private void writeHiddenTabs(Set<String> hidden) {
        prefs.edit().putString(KEY_HIDDEN_TABS, String.join(",", hidden)).apply();
    }

    private void setGroupEnabled(LinearLayout group, boolean enabled) {
        group.setAlpha(enabled ? 1f : 0.4f);
        setTreeEnabled(group, enabled);
    }

    private void setTreeEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (view instanceof LinearLayout) {
            LinearLayout group = (LinearLayout) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                setTreeEnabled(group.getChildAt(i), enabled);
            }
        }
    }

    private void group(LinearLayout parent, View... tiles) {
        List<View> present = new ArrayList<>();
        for (View tile : tiles) {
            if (tile != null) present.add(tile);
        }
        for (int i = 0; i < present.size(); i++) {
            View tile = present.get(i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = dp(2);
            tile.setLayoutParams(lp);
            tile.setTag(new boolean[]{i == 0, i == present.size() - 1});
            setTileBackground(tile, false);
            parent.addView(tile);
        }
    }

    private View navTile(int target, int iconRes, int title, int summary) {
        LinearLayout row = row(iconRes, title, summary);
        summary(row).setSingleLine(true);
        navTiles.put(target, row);
        ImageView chevron = new ImageView(this);
        Drawable drawable = getDrawable(R.drawable.ic_chevron_right);
        if (drawable != null) {
            drawable = drawable.mutate();
            drawable.setTint(attrColor(android.R.attr.textColorSecondary));
            chevron.setImageDrawable(drawable);
        }
        row.addView(chevron, new LinearLayout.LayoutParams(dp(24), dp(24)));
        row.setOnClickListener(v -> {
            if (page == target) closeDetail();
            else showDetail(target, true);
        });
        bind(this::updateStates);
        return row;
    }

    private static TextView summary(View row) {
        return (TextView) ((LinearLayout) ((LinearLayout) row).getChildAt(1)).getChildAt(1);
    }

    private void updateSelection() {
        if (wide) navTiles.forEach((target, tile) -> setTileBackground(tile, page == target));
    }

    private void updateStates() {
        if (prefs == null) return;
        boolean usage = prefs.getBoolean(KEY_USAGE_INDICATOR, false);
        if (usageState != null) usageState.setText(usage ? R.string.usage_state_on : R.string.usage_state_off);
        if (usageOptions != null) setGroupEnabled(usageOptions, usage);
        if (tabsState != null) {
            if (prefs.getBoolean(KEY_HIDE_TABS, false)) {
                tabsState.setText(R.string.tabs_none);
            } else {
                Set<String> hidden = readHiddenTabs();
                int count = 0;
                for (String id : listedTabs()) {
                    if (hidden.contains(id)) count++;
                }
                tabsState.setText(count == 0 ? getString(R.string.tabs_all)
                    : getString(R.string.tabs_hidden, count));
            }
        }
    }

    private void bind(Runnable task) {
        if (prefs != null) task.run();
        else binders.add(task);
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
    private LinearLayout toggleTile(String key, boolean def, int iconRes, int title, int summary) {
        LinearLayout row = row(iconRes, title, summary);
        Switch toggle = new Switch(this);
        toggle.setChecked(def);
        toggle.setEnabled(false);
        if (key.equals(KEY_APP_ICON)) iconSwitch = toggle;
        Runnable binder = () -> {
            boolean checked = prefs.getBoolean(key, def);
            toggle.setOnCheckedChangeListener(null);
            toggle.setChecked(checked);
            toggle.setEnabled(true);
            toggle.setOnCheckedChangeListener((v, isChecked) -> {
                SharedPreferences.Editor editor = prefs.edit().putBoolean(key, isChecked);
                if (key.equals(KEY_USAGE_REMAINING)) editor.putLong(KEY_REMAINING_SET, System.currentTimeMillis());
                if (key.equals(KEY_MATERIAL_COLORS)) {
                    editor.putLong(KEY_MATERIAL_SET, Math.max(System.currentTimeMillis(), prefs.getLong(KEY_MATERIAL_SET, 0) + 1));
                }
                editor.apply();
                if (key.equals(KEY_AVATAR_CHROMA_KEY) || key.equals(KEY_MATERIAL_COLORS)) checkRestart();
                if (key.equals(KEY_APP_ICON)) {
                    if (isChecked) requestAvatar(true);
                    else if (isNative(launcher())) saveThemeIcon(null, true);
                    requestLauncher();
                }
                updateStates();
            });
            row.setOnClickListener(v -> {
                if (toggle.isEnabled()) toggle.toggle();
            });
        };
        if (key.equals(KEY_MATERIAL_COLORS)) materialBinder = binder;
        bind(binder);
        row.addView(toggle);
        return row;
    }

    // Tapping the value goes back to the default.
    private LinearLayout sliderTile(String key, int def, int min, int max, int step, int iconRes, int title,
                                    int summary, IntFunction<String> format) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(0, 0, 0, dp(10));

        LinearLayout labels = row(iconRes, title, summary);
        labels.setPadding(dp(20), dp(16), dp(20), 0);
        TextView value = text(format.apply(def), 13, android.R.attr.textColorSecondary);
        value.setPadding(dp(12), dp(10), 0, dp(10));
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
        barLp.leftMargin = dp(68);
        barLp.rightMargin = dp(12);
        tile.addView(bar, barLp);
        bind(() -> {
            int current = prefs.getInt(key, def);
            bar.setProgress((current - min) / step);
            value.setText(format.apply(current));
            describe(bar, value.getText());
            bar.setEnabled(true);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int now = min + progress * step;
                    value.setText(format.apply(now));
                    describe(bar, value.getText());
                    prefs.edit().putInt(key, now).apply();
                    if (key.equals(KEY_WIDGET_TRANSPARENCY)) {
                        stop.removeCallbacks(restartCheck);
                        stop.postDelayed(restartCheck, 300);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
            value.setOnClickListener(v -> {
                if (bar.isEnabled()) bar.setProgress((def - min) / step);
            });
        });
        return tile;
    }

    // Screen readers would announce the position on the bar instead of the value.
    private static void describe(SeekBar bar, CharSequence value) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) bar.setStateDescription(value);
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
        status.setPadding(dp(12), 0, dp(12), 0);
        stop = chip(getString(R.string.force_stop));
        stop.setOnClickListener(v -> forceStopMuse());
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(0, dp(12), 0, 0);
        hooks = text("", 13, android.R.attr.textColorSecondary);
        hooks.setPadding(dp(12), dp(8), dp(12), dp(8));
        hooks.setBackground(new RippleDrawable(ColorStateList.valueOf(attrColor(android.R.attr.colorControlHighlight)),
            null, round(0xFFFFFFFF, dp(18))));
        hooks.setVisibility(View.GONE);
        LinearLayout states = new LinearLayout(this);
        states.setOrientation(LinearLayout.VERTICAL);
        states.addView(status);
        states.addView(hooks, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        statusLp.rightMargin = dp(8);
        bottom.addView(states, statusLp);
        ((LinearLayout.LayoutParams) stop.getLayoutParams()).rightMargin = 0;
        bottom.addView(stop);
        header.addView(bottom);
        setStatus(status, getString(R.string.status_inactive), attrColor(android.R.attr.textColorSecondary));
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
        PopupWindow menu = popup(list, dp(232));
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
        show(menu, anchor, anchor.getWidth() - menu.getWidth(), menu.getWidth());
    }

    private PopupWindow popup(View content, int width) {
        ScrollView panel = new ScrollView(this);
        panel.setBackground(round(menuColor(), dp(24)));
        panel.setClipToOutline(true);
        panel.setVerticalScrollBarEnabled(false);
        panel.addView(content);
        PopupWindow popup = new PopupWindow(panel, width, LinearLayout.LayoutParams.WRAP_CONTENT, true);
        popup.setElevation(dp(8));
        return popup;
    }

    private static void show(PopupWindow popup, View anchor, int x, int pivotX) {
        View panel = popup.getContentView();
        popup.showAsDropDown(anchor, x, Math.round(8 * anchor.getResources().getDisplayMetrics().density));
        panel.setPivotX(pivotX);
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
        if (framework != null) checkRestart();
        checkHooks();
    }

    // Muse answers while it runs. Otherwise the last answer stands until either app is updated.
    private void checkHooks() {
        if (prefs != null && prefs.getBoolean(KEY_APP_ICON, false)) requestAvatar(false);
        sendOrderedBroadcast(new Intent(HookStatus.ACTION).setPackage(MainHook.TARGET_PKG).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            null, new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (!isFinishing() && !isDestroyed()) showHooks(getResultData());
                }
            }, null, RESULT_OK, null, null);
    }

    private void showHooks(String answer) {
        SharedPreferences state = getPreferences(MODE_PRIVATE);
        if (answer != null) {
            List<String> listed = listedTabs();
            state.edit().putString("hooks", answer).apply();
            try {
                JSONObject reply = new JSONObject(answer);
                // Missing while the tab bar is hidden, so keep the last known list.
                JSONArray tabs = reply.optJSONArray("tabs");
                if (tabs != null) state.edit().putString("tabs", tabs.join(",").replace("\"", "")).apply();
                JSONObject material = reply.optJSONObject("material");
                if (material != null) {
                    boolean on = material.getBoolean("on");
                    long time = material.getLong("time");
                    bind(() -> {
                        if (!isDestroyed() && time > prefs.getLong(KEY_MATERIAL_SET, 0)) {
                            prefs.edit().putBoolean(KEY_MATERIAL_COLORS, on).putLong(KEY_MATERIAL_SET, time).apply();
                            if (materialBinder != null) materialBinder.run();
                            checkRestart();
                        }
                    });
                }
            } catch (JSONException ignored) {
            }
            updateStates();
            if (page == PAGE_TABS && !listed.equals(listedTabs())) showDetail(page, false);
        }
        PackageInfo muse;
        try {
            muse = HookStatus.muse(this);
        } catch (PackageManager.NameNotFoundException e) {
            muse = null;
        }
        if (muse == null || answer == null && framework == null) {
            hooks.setVisibility(View.GONE);
            return;
        }
        hooks.setVisibility(View.VISIBLE);
        try {
            JSONObject report = new JSONObject(answer != null ? answer : state.getString("hooks", ""));
            if (report.getLong("module") == getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode()
                && report.getLong("muse") == muse.getLongVersionCode()) {
                JSONArray list = report.getJSONArray("hooks");
                int working = 0;
                for (int i = 0; i < list.length(); i++) {
                    if (!list.getJSONObject(i).has("error")) working++;
                }
                setStatus(hooks, getString(R.string.hooks_status, working, list.length(), muse.versionName) + "  \u203A",
                    working == list.length() ? 0xFF34A853 : 0xFFEA4335);
                hooks.setOnClickListener(v -> showHookList(v, list));
                return;
            }
        } catch (JSONException | PackageManager.NameNotFoundException ignored) {
        }
        setStatus(hooks, getString(R.string.hooks_unknown), attrColor(android.R.attr.textColorSecondary));
        hooks.setOnClickListener(null);
        hooks.setClickable(false);
    }

    private void showHookList(View anchor, JSONArray hooks) {
        Map<String, List<JSONObject>> features = new HashMap<>();
        for (int i = 0; i < hooks.length(); i++) {
            JSONObject hook = hooks.optJSONObject(i);
            features.computeIfAbsent(hook.optString("feature"), k -> new ArrayList<>()).add(hook);
        }
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(20), dp(12), dp(20), dp(12));
        featureTitles().forEach((feature, name) -> {
            List<JSONObject> members = features.get(feature);
            if (members == null) return;
            StringBuilder errors = new StringBuilder();
            int working = 0;
            for (JSONObject hook : members) {
                if (!hook.has("error")) {
                    working++;
                    continue;
                }
                if (errors.length() > 0) errors.append('\n');
                errors.append(hook.optString("name")).append(": ").append(hook.optString("error"));
            }
            LinearLayout row = new LinearLayout(this);
            row.setPadding(0, dp(7), 0, 0);
            TextView title = text("", 14, android.R.attr.textColorPrimary);
            setStatus(title, name, errors.length() == 0 ? 0xFF34A853 : 0xFFEA4335);
            row.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            TextView count = text(working + "/" + members.size(), 13, android.R.attr.textColorSecondary);
            count.setPadding(dp(12), 0, 0, 0);
            row.addView(count);
            list.addView(row);
            TextView detail = text(errors, 12, android.R.attr.textColorSecondary);
            detail.setPadding(dp(16), dp(2), 0, dp(7));
            detail.setTextIsSelectable(true);
            if (errors.length() > 0) list.addView(detail);
            else row.setPadding(0, dp(7), 0, dp(7));
        });
        show(popup(list, Math.min(dp(312), getResources().getDisplayMetrics().widthPixels - dp(32))), anchor, 0, 0);
    }

    private Map<String, String> featureTitles() {
        Map<String, String> titles = new LinkedHashMap<>();
        titles.put(KEY_TRANSPARENT_WIDGETS, getString(R.string.transparent_widgets_title));
        titles.put(KEY_WIDGET_TRANSPARENCY, (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            ? getString(R.string.material_colors_title) + " / " : "") + getString(R.string.widget_transparency_title));
        titles.put(KEY_AVATAR_CHROMA_KEY, getString(R.string.avatar_chroma_key_title));
        titles.put(KEY_AVATAR_CORNER, getString(R.string.avatar_corner_title));
        titles.put(KEY_CHAT_TEXT_SIZE, getString(R.string.chat_text_title));
        titles.put(KEY_MATERIAL_COLORS, getString(R.string.material_colors_title));
        titles.put(KEY_HIDE_NAME, getString(R.string.hide_name_title) + " / " + getString(R.string.hide_activity_title));
        titles.put(KEY_NAME_IN_FRONT, getString(R.string.name_in_front_title));
        titles.put(KEY_NAME_TRANSPARENCY, getString(R.string.name_transparency_title));
        titles.put(KEY_HIDE_UPSELL, getString(R.string.hide_upsell_title));
        titles.put(KEY_HIDE_PROMPTS, getString(R.string.hide_prompts_title));
        titles.put(KEY_HIDE_CALL, getString(R.string.hide_call_title));
        titles.put(KEY_HIDE_TABS, getString(R.string.tabs_title));
        titles.put(KEY_HIDE_MENU, getString(R.string.hide_menu_title));
        titles.put(KEY_AGENT_FILES, getString(R.string.agent_files_title));
        titles.put(KEY_NETWORK_CHATS, getString(R.string.network_chats_title));
        titles.put(KEY_USAGE_INDICATOR, getString(R.string.usage_indicator_title));
        titles.put(KEY_RECORDABLE_CALLS, getString(R.string.recordable_calls_title));
        titles.put(KEY_HIDE_CALL_WINDOW, getString(R.string.hide_call_window_title));
        titles.put(KEY_UPDATE_IN_MUSE, getString(R.string.update_in_muse_title));
        titles.put("drawer_entry", getString(R.string.hooks_drawer));
        titles.put("peer_images", getString(R.string.hooks_peer_images));
        return titles;
    }

    // Muse needs a restart when it still runs an older module, or when one of
    // the options in restartOptions() differs from when its process started.
    private void connect(XposedService bound) {
        new Thread(() -> {
            try {
                framework = getString(R.string.status_active, bound.getFrameworkName(), bound.getFrameworkVersion(), bound.getApiVersion());
                load(bound.getRemotePreferences(PREFS));
                runOnUiThread(this::checkRestart);
                runOnUiThread(this::checkHooks);
            } catch (XposedService.ServiceException ignored) {
            }
        }).start();
    }

    private String restartOptions() {
        return prefs.getBoolean(KEY_AVATAR_CHROMA_KEY, false) + "," + prefs.getBoolean(KEY_MATERIAL_COLORS, false)
            + "," + prefs.getInt(KEY_WIDGET_TRANSPARENCY, 0);
    }

    private void checkRestart() {
        int check = ++restartChecks;
        new Thread(() -> {
            boolean stale = false;
            int pid = 0;
            try {
                for (HookedTarget target : service.getRunningTargets()) {
                    if (target.getProcessName().equals(MainHook.TARGET_PKG)) pid = target.getPid();
                    if (target.getProcessName().startsWith(MainHook.TARGET_PKG)) stale |= target.getState() == HookedTarget.State.STALE;
                }
            } catch (Throwable e) {
                return;
            }
            int muse = pid;
            boolean old = stale;
            runOnUiThread(() -> {
                if (prefs == null || check != restartChecks) return;
                SharedPreferences state = getPreferences(MODE_PRIVATE);
                String options = restartOptions();
                if (muse != 0 && muse != state.getInt("restart_pid", 0)) {
                    state.edit().putInt("restart_pid", muse).putString("restart_options", checkedOptions).apply();
                }
                checkedOptions = options;
                boolean restart = old || muse != 0 && !options.equals(state.getString("restart_options", options));
                highlight(stop, restart);
                setStatus(status, restart ? getString(R.string.status_restart) : framework, restart ? 0xFFF9AB00 : 0xFF34A853);
            });
        }).start();
    }

    private static void setStatus(TextView view, String value, int dot) {
        SpannableString text = new SpannableString("\u25CF  " + value);
        text.setSpan(new ForegroundColorSpan(dot), 0, 1, 0);
        text.setSpan(new LeadingMarginSpan.Standard(0, Math.round(view.getPaint().measureText(text, 0, 3))), 0, text.length(), 0);
        view.setText(text);
    }

    private void setTileBackground(View tile, boolean selected) {
        boolean[] ends = (boolean[]) tile.getTag();
        float top = dp(ends[0] ? 24 : 6);
        float bottom = dp(ends[1] ? 24 : 6);
        float[] radii = {top, top, top, top, bottom, bottom, bottom, bottom};
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? alpha(accentColor(), 0x29) : attrColor(android.R.attr.colorBackgroundFloating));
        bg.setCornerRadii(radii);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadii(radii);
        tile.setBackground(new RippleDrawable(
            ColorStateList.valueOf(attrColor(android.R.attr.colorControlHighlight)), bg, mask));
    }

    private LinearLayout row(int iconRes, int title, int summary) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(16), dp(20), dp(16));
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
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(getString(title), 16, android.R.attr.textColorPrimary));
        if (summary != 0) {
            TextView desc = text(getString(summary), 14, android.R.attr.textColorSecondary);
            desc.setPadding(0, dp(2), 0, 0);
            desc.setLineSpacing(dp(2), 1f);
            labels.addView(desc);
        }
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        labelLp.rightMargin = dp(12);
        row.addView(labels, labelLp);
        return row;
    }

    private void requestAvatar(boolean chosen) {
        sendOrderedBroadcast(new Intent(HookStatus.ACTION).setPackage(MainHook.TARGET_PKG).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(AppIcon.AVATAR, true),
            null, new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    Bundle extras = getResultExtras(true);
                    byte[] image = extras.getByteArray(AppIcon.AVATAR);
                    boolean answered = extras.containsKey(AppIcon.AVATAR);
                    boolean themed = isNative(launcher());
                    if (answered && themed) saveThemeIcon(image, chosen);
                    else if (answered) saveAvatar(image, chosen);
                    if (chosen && image == null && (answered || themed || !prefs.contains(KEY_APP_ICON_HASH))) {
                        toast(answered ? R.string.app_icon_missing : R.string.app_icon_closed);
                    }
                }
            }, null, RESULT_OK, null, null);
    }

    private void saveAvatar(byte[] image, boolean chosen) {
        XposedService bound = service;
        SharedPreferences remote = prefs;
        if (bound == null) return;
        new Thread(() -> {
            synchronized (AppIcon.class) {
                int old = remote.getInt(KEY_APP_ICON_HASH, 0), hash = image == null ? 0 : Arrays.hashCode(image);
                try {
                    if (old == hash && (hash == 0 || Arrays.asList(bound.listRemoteFiles()).contains(AppIcon.file(hash)))) return;
                    if (hash != 0) {
                        try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(bound.openRemoteFile(AppIcon.file(hash)))) {
                            out.write(image);
                        }
                    }
                    if (!remote.edit().putInt(KEY_APP_ICON_HASH, hash).commit() || old == hash) return;
                    if (!chosen) runOnUiThread(this::requestLauncher);
                    if (old != 0) bound.deleteRemoteFile(AppIcon.file(old));
                } catch (IOException | RuntimeException ignored) {
                }
            }
        }).start();
    }

    // Null while no default launcher is set, Android itself answers then.
    private String launcher() {
        ResolveInfo home = getPackageManager().resolveActivity(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return home == null || home.activityInfo.packageName.equals("android") ? null : home.activityInfo.packageName;
    }

    // The HyperOS 4 launcher has no Java code to hook, but it uses the icons in the theme folder.
    private boolean isNative(String launcher) {
        if (launcher == null) return false;
        try {
            Bundle data = getPackageManager().getApplicationInfo(launcher, PackageManager.GET_META_DATA).metaData;
            return data != null && data.containsKey("hyperos_app_lib_name");
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    // Null restores Muse's own icon.
    private void saveThemeIcon(byte[] image, boolean chosen) {
        SharedPreferences remote = prefs;
        String stop = "am force-stop --user " + android.os.Process.myUid() / 100000 + " " + launcher();
        new Thread(() -> {
            synchronized (AppIcon.class) {
                boolean saved = false, show = image != null && remote.getBoolean(KEY_APP_ICON, false);
                try {
                    byte[] icon = show ? AppIcon.square(image) : new byte[0];
                    Process process = new ProcessBuilder("su", "-c", "f=" + THEME_ICON + "; " + (show
                        ? "cat > $f.new && if cmp -s $f.new $f; then rm $f.new; else chown $(stat -c %u:%g ${f%/*}) $f.new"
                            + " && chmod 644 $f.new && mv $f.new $f && " + stop + "; fi"
                        : "[ ! -f $f ] || { rm $f && " + stop + "; }")).start();
                    try (OutputStream out = process.getOutputStream()) {
                        out.write(icon);
                    }
                    saved = process.waitFor() == 0;
                } catch (IOException | InterruptedException | RuntimeException ignored) {
                }
                if (!saved && chosen) runOnUiThread(() -> toast(R.string.app_icon_root));
            }
        }).start();
    }

    // The launcher draws the icon, so the module has to run there too.
    private void requestLauncher() {
        String launcher = launcher();
        if (isNative(launcher)) return;
        XposedService bound = service;
        SharedPreferences remote = prefs;
        if (bound == null || launcher == null) {
            toast(R.string.app_icon_restart);
            return;
        }
        new Thread(() -> {
            try {
                if (bound.getScope().contains(launcher)) {
                    // A launcher from before a module update does not see changes.
                    for (HookedTarget target : bound.getRunningTargets()) {
                        if (target.getProcessName().equals(launcher) && target.getState() == HookedTarget.State.UP_TO_DATE) return;
                    }
                    restart(launcher);
                    return;
                }
                if (!remote.getBoolean(KEY_APP_ICON, false)) return;
                bound.requestScope(Collections.singletonList(launcher), new XposedService.OnScopeEventListener() {
                    @Override
                    public void onScopeRequestApproved(List<String> approved) {
                        if (approved.contains(launcher) && remote.getBoolean(KEY_APP_ICON, false)) restart(launcher);
                    }

                    @Override
                    public void onScopeRequestFailed(String message) {
                        if (!bound.getScope().contains(launcher)) iconDenied(remote);
                    }
                });
            } catch (RuntimeException e) {
                iconDenied(remote);
            }
        }).start();
    }

    private void restart(String launcher) {
        boolean restarted = false;
        try {
            restarted = new ProcessBuilder("su", "-c", "am force-stop --user " + android.os.Process.myUid() / 100000 + " " + launcher)
                .start().waitFor() == 0;
        } catch (IOException | InterruptedException ignored) {
        }
        if (!restarted) runOnUiThread(() -> toast(R.string.app_icon_restart));
    }

    private static void iconDenied(SharedPreferences remote) {
        remote.edit().putBoolean(KEY_APP_ICON, false).apply();
        // The activity may be a new one since the request.
        SettingsActivity activity = active.get();
        if (activity != null) activity.runOnUiThread(() -> {
            if (activity.iconSwitch != null) activity.iconSwitch.setChecked(false);
        });
    }

    private void toast(int message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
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
                if (framework != null) checkRestart();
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
        if (remote.contains(KEY_ROUNDED_AVATAR)) {
            SharedPreferences.Editor editor = remote.edit().remove(KEY_ROUNDED_AVATAR);
            if (remote.getBoolean(KEY_ROUNDED_AVATAR, false)) editor.putInt(KEY_AVATAR_CORNER, AvatarShape.ROUNDED);
            editor.commit();
        }
        runOnUiThread(() -> {
            prefs = remote;
            checkedOptions = restartOptions();
            binders.forEach(Runnable::run);
            binders.clear();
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
