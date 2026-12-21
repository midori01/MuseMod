package com.midori.musemod;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class UsageIndicator {
    private static final String ACTIVITY = "com.facebook.aura.main.AuraMainActivity";
    private static final String SUBSCRIPTION_PAGE = "com.facebook.aura.navigation.key.AuraSubscriptionPage";
    private static final Pattern RECT = Pattern.compile("fromLTRB\\((-?[\\d.]+), (-?[\\d.]+), (-?[\\d.]+), (-?[\\d.]+)\\)");
    private static final long REFRESH_INTERVAL_MS = 60_000;

    private static ClassLoader loader;
    private static Method current, navigate, instance, refresh, subscription, getValue;
    private static Field weekField, extraField;
    private static Object avatarBounds;
    private static float[] avatar;
    private static WeakReference<Object> navigator = new WeakReference<>(null);
    private static Object session;
    private static Object repository;
    private static Object repositorySession;
    private static long refreshedAt;
    private static TextView label;
    private static CharSequence shownText;
    private static Boolean shownDark;
    private static boolean failed;

    static void install(ClassLoader classLoader) {
        loader = classLoader;
        try {
            Hooks.require("usage");
            current = Hooks.method("current");
            navigate = Hooks.method("navigate");
            instance = Hooks.method("instance");
            refresh = Hooks.method("refresh");
            subscription = Hooks.method("details");
            weekField = Hooks.findField(subscription.getReturnType(), Hooks.targets.getProperty("week"));
            extraField = Hooks.findField(subscription.getReturnType(), Hooks.targets.getProperty("extra"));
            int sessionIndex = Integer.parseInt(Hooks.targets.getProperty("sessionIndex"));
            int metricsIndex = Integer.parseInt(Hooks.targets.getProperty("statusPillMetricsIndex"));
            Field bounds = Hooks.findField(Hooks.findClass(Hooks.targets.getProperty("statusPillMetrics"), loader),
                Hooks.targets.getProperty("bounds"));
            getValue = bounds.getType().getMethod("getValue");
            Hooks.hook(Hooks.constructor("root"), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) throws Throwable {
                    session = param.args[sessionIndex];
                    avatarBounds = bounds.get(param.args[metricsIndex]);
                }
            });
            Hooks.hook(Hooks.constructor("nav"), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    navigator = new WeakReference<>(param.thisObject);
                }
            });
            Hooks.hook(Hooks.method("apply"), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    TextView view = label;
                    if (view != null) view.post(UsageIndicator::update);
                }
            });
            Hooks.hook(Activity.class.getDeclaredMethod("onResume"), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    Activity activity = (Activity) param.thisObject;
                    if (ACTIVITY.equals(activity.getClass().getName())) attach(activity);
                }
            });
            Hooks.log(MainHook.TAG + ": usage indicator hooks installed");
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": usage indicator unavailable: " + t);
        }
    }

    private static void attach(Activity activity) {
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        if (label != null && label.getParent() == decor) return;
        TextView view = new TextView(activity);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        view.setLetterSpacing(0.02f);
        view.setIncludeFontPadding(false);
        int h = dp(view, 10), v = dp(view, 3);
        view.setPadding(h, v, h, v);
        view.setVisibility(View.GONE);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        view.setOnClickListener(ignored -> openUsage());
        decor.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        decor.getViewTreeObserver().addOnPreDrawListener(() -> {
            if (label == view) update();
            return true;
        });
        label = view;
        shownText = null;
        shownDark = null;
    }

    private static void update() {
        TextView view = label;
        if (view == null) return;
        try {
            Object details = visible() && !((Activity) view.getContext()).isInPictureInPictureMode() ? details() : null;
            Integer week = details != null ? (Integer) weekField.get(details) : null;
            if (week == null) {
                hide(view);
                return;
            }
            Integer extra = (Integer) extraField.get(details);
            boolean dark = (view.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            CharSequence text = format(week, extra, dark);
            if (!text.toString().equals(String.valueOf(shownText)) || !Boolean.valueOf(dark).equals(shownDark)) {
                style(view, dark);
                view.setText(text);
                shownText = text;
                shownDark = dark;
            }
            if (!position(view)) {
                hide(view);
                return;
            }
            if (view.getVisibility() != View.VISIBLE) {
                view.setAlpha(0f);
                view.setVisibility(View.VISIBLE);
                view.animate().alpha(1f).setDuration(150).start();
            }
        } catch (Throwable t) {
            hide(view);
            if (!failed) {
                failed = true;
                Hooks.log(MainHook.TAG + ": usage indicator failed: " + t);
            }
        }
    }

    private static boolean visible() throws ReflectiveOperationException {
        if (avatarBounds == null || !MainHook.pref(SettingsActivity.KEY_USAGE_INDICATOR, false)) return false;
        Object nav = navigator.get();
        if (nav == null) return false;
        avatar = parseRect(getValue.invoke(avatarBounds));
        if (avatar == null) return false;
        Object key = current.invoke(nav, true);
        String name = key == null ? "" : key.getClass().getName();
        return name.endsWith(".ConversationTabScreenKey") || name.endsWith(".ConversationScreenKey");
    }

    private static Object details() throws ReflectiveOperationException {
        if (session == null) return null;
        if (repository == null || repositorySession != session) {
            repository = instance.invoke(null, session);
            repositorySession = session;
            refreshedAt = 0;
        }
        long now = SystemClock.uptimeMillis();
        if (refreshedAt == 0 || now - refreshedAt > REFRESH_INTERVAL_MS) {
            refreshedAt = now;
            refresh.invoke(repository);
        }
        return subscription.invoke(repository);
    }

    private static CharSequence format(int week, Integer extra, boolean dark) {
        int primary = dark ? 0xD9FFFFFF : 0xCC000000;
        int secondary = dark ? 0x8CFFFFFF : 0x80000000;
        SpannableStringBuilder text = new SpannableStringBuilder();
        append(text, "Week ", secondary, false);
        append(text, week + "%", level(week, primary, dark), true);
        if (extra != null) {
            append(text, "  \u00B7  Extra ", secondary, false);
            append(text, extra + "%", level(extra, primary, dark), true);
        }
        return text;
    }

    private static int level(int percent, int normal, boolean dark) {
        if (percent >= 100) return dark ? 0xFFFF6B6B : 0xFFD93025;
        if (percent >= 90) return dark ? 0xFFFFB74D : 0xFFB06000;
        return normal;
    }

    // Opens Muse's own usage sheet.
    private static void openUsage() {
        try {
            Object nav = navigator.get();
            if (nav == null) return;
            Class<?> entryClass = Hooks.findClass(Targets.ENTRY, loader);
            Object page = Hooks.getStaticObjectField(Hooks.findClass(SUBSCRIPTION_PAGE + "$Usage", loader), "INSTANCE");
            Object key = Hooks.constructor("sheet")
                .newInstance(page, Hooks.getStaticObjectField(entryClass, Hooks.targets.getProperty("chatEntry")), null);
            navigate.invoke(nav, false, key);
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": failed to open usage: " + t);
        }
    }

    private static void append(SpannableStringBuilder text, String part, int color, boolean strong) {
        int start = text.length();
        text.append(part);
        text.setSpan(new ForegroundColorSpan(color), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (strong) text.setSpan(new TypefaceSpan(Typeface.create("sans-serif-medium", Typeface.NORMAL)), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static void style(TextView view, boolean dark) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(view, 12));
        bg.setColor(dark ? 0x14FFFFFF : 0x0D000000);
        view.setBackground(bg);
    }

    // False for the expanded call avatar, which is several times its usual size.
    private static boolean position(TextView view) {
        if (avatar[2] - avatar[0] > dp(view, 200)) return false;
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int width = view.getMeasuredWidth(), height = view.getMeasuredHeight();
        WindowInsets insets = view.getRootView().getRootWindowInsets();
        int minTop = insets == null ? 0 : insets.getInsets(WindowInsets.Type.statusBars()).top - dp(view, 8);
        float x = (avatar[0] + avatar[2]) / 2f - width / 2f;
        float y = Math.max(minTop, avatar[1] - height - dp(view, 4));
        if (view.getTranslationX() != x) view.setTranslationX(x);
        if (view.getTranslationY() != y) view.setTranslationY(y);
        return true;
    }

    private static void hide(TextView view) {
        if (view.getVisibility() == View.VISIBLE) {
            view.animate().cancel();
            view.setVisibility(View.GONE);
        }
    }

    private static float[] parseRect(Object rect) {
        if (rect == null) return null;
        Matcher m = RECT.matcher(rect.toString());
        if (!m.find()) return null;
        return new float[] {Float.parseFloat(m.group(1)), Float.parseFloat(m.group(2)), Float.parseFloat(m.group(3)), Float.parseFloat(m.group(4))};
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }
}
