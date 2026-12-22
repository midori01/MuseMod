package com.midori.musemod;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.ReplacementSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class UsageIndicator {
    private static final String ACTIVITY = "com.facebook.aura.main.AuraMainActivity";
    private static final String SUBSCRIPTION_PAGE = "com.facebook.aura.navigation.key.AuraSubscriptionPage";
    private static final Pattern RECT = Pattern.compile("fromLTRB\\((-?[\\d.]+), (-?[\\d.]+), (-?[\\d.]+), (-?[\\d.]+)\\)");
    private static final Pattern TOKENS = Pattern.compile(
        "[(\uFF08][^)\uFF09\\d]*([0-9]+(?:[.,][0-9]+)*)[\\s\\p{Zs}]*([a-zA-Z]+\\.?|[\u4e07\u842c\u5104\u4ebf\u5146])?[^)\uFF09]*[)\uFF09]");
    private static final long REFRESH_INTERVAL_MS = 60_000;
    private static final long SLIDE_MS = 300;
    private static final Interpolator SLIDE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private static ClassLoader loader;
    private static Method current, navigate, instance, refresh, subscription, getValue;
    private static Field weekField, extraField, tokenField, balanceField;
    private static SharedPreferences local;
    private static volatile long resetsAt, topupTotal;
    private static long checkedReset;
    private static long nextResetCheck;
    private static String reset, shownReset;
    private static Object avatarBounds, pillBounds;
    private static Method userPrefs, getString;
    private static Object metrics, shownHeader;
    private static List<Map<?, ?>> chrome = new ArrayList<>();
    private static float[] anchor;
    private static boolean centered;
    private static float slideFrom;
    private static long slideStart;
    private static WeakReference<Object> navigator = new WeakReference<>(null);
    private static Object session;
    private static Object repository;
    private static Object repositorySession;
    private static long refreshedAt;
    private static TextView label;
    private static Integer shownWeek, shownExtra;
    private static String shownLabel;
    private static long shownBalance, shownTotal;
    private static int shownSize;
    private static boolean shownRemaining;
    private static Boolean shownDark;
    private static boolean failed;
    private static DisplayCutout cutout;
    private static RectF camera = new RectF();

    private static Field optionalField(String key) throws NoSuchFieldException {
        String name = Hooks.targets.getProperty(key);
        return name == null ? null : Hooks.findField(subscription.getReturnType(), name);
    }

    static void install(ClassLoader classLoader) {
        loader = classLoader;
        Hooks.install(SettingsActivity.KEY_USAGE_INDICATOR, "usage", () -> {
            Hooks.require("usage");
            current = Hooks.method("current");
            navigate = Hooks.method("navigate");
            instance = Hooks.method("instance");
            refresh = Hooks.method("refresh");
            subscription = Hooks.method("details");
            weekField = Hooks.findField(subscription.getReturnType(), Hooks.targets.getProperty("week"));
            extraField = Hooks.findField(subscription.getReturnType(), Hooks.targets.getProperty("extra"));
            tokenField = optionalField("tokenLabel");
            balanceField = optionalField("balance");
            int sessionIndex = Integer.parseInt(Hooks.targets.getProperty("sessionIndex"));
            int metricsIndex = Integer.parseInt(Hooks.targets.getProperty("statusPillMetricsIndex"));
            Field bounds = Hooks.findField(Hooks.findClass(Hooks.targets.getProperty("statusPillMetrics"), loader),
                Hooks.targets.getProperty("bounds"));
            Field pill = Hooks.findField(bounds.getDeclaringClass(), Hooks.targets.getProperty("pillBounds"));
            getValue = bounds.getType().getMethod("getValue");
            Hooks.hook(Hooks.constructor("root"), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) throws Throwable {
                    session = param.args[sessionIndex];
                    metrics = param.args[metricsIndex];
                    avatarBounds = bounds.get(metrics);
                    pillBounds = pill.get(metrics);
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
        });
        hookHeader();
        hookReset();
    }

    // Muse reports no avatar position while its avatar size is set to hidden.
    private static void hookHeader() {
        Hooks.install(SettingsActivity.KEY_USAGE_INDICATOR, "hiddenAvatar", () -> {
            Hooks.require("usage", "avatarSize");
            Method prefs = Hooks.method("userPrefs");
            getString = prefs.getReturnType().getMethod("getString", String.class, String.class);
            Method effect = Hooks.method("headerEffect");
            Field shown = Hooks.findField(effect.getDeclaringClass(), "$canProvideAvatar");
            Field owner = Hooks.findField(effect.getDeclaringClass(), "$pillMetrics");
            Hooks.hook(effect, new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) throws IllegalAccessException {
                    shownHeader = shown.getBoolean(param.thisObject) ? owner.get(param.thisObject) : null;
                }
            });
            Field geometry = Hooks.findField(Hooks.constructor("root").getDeclaringClass(), "$floatingChromeGeometry");
            List<Field> maps = new ArrayList<>();
            for (Field f : geometry.getType().getDeclaredFields()) {
                if (Map.class.isAssignableFrom(f.getType())) maps.add(Hooks.findField(geometry.getType(), f.getName()));
            }
            if (maps.isEmpty()) throw new IllegalStateException("header buttons");
            Hooks.hook(Hooks.constructor("root"), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) throws IllegalAccessException {
                    List<Map<?, ?>> found = new ArrayList<>();
                    for (Field f : maps) found.add((Map<?, ?>) f.get(geometry.get(param.thisObject)));
                    chrome = found;
                }
            });
            userPrefs = prefs;
        });
    }

    private static boolean avatarHidden() throws ReflectiveOperationException {
        return userPrefs != null && session != null
            && "hidden".equals(getString.invoke(userPrefs.invoke(null, session), "avatar_size", null));
    }

    private static void hookReset() {
        Hooks.install(SettingsActivity.KEY_USAGE_INDICATOR, "reset", () -> {
            Hooks.require("reset");
            Class<?> viewer = Hooks.findClass(Hooks.targets.getProperty("viewerSerializer"), loader);
            Class<?> change = Hooks.findClass(Hooks.targets.getProperty("changeSerializer"), loader);
            Hooks.hook(Hooks.method("decode"), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    Object strategy = param.args[1];
                    boolean nested = change.isInstance(strategy);
                    if (!nested && !viewer.isInstance(strategy)) return;
                    try {
                        JSONObject json = new JSONObject((String) param.args[0]);
                        if (nested) json = json.optJSONObject("subscription");
                        JSONObject usage = json == null ? null : json.optJSONObject("usage");
                        resetsAt = usage == null ? 0 : usage.optLong("resets_at");
                        topupTotal = json == null ? 0 : json.optLong("topup_total");
                    } catch (Throwable ignored) {
                        resetsAt = topupTotal = 0;
                    }
                }
            });
        });
    }

    private static void attach(Activity activity) {
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        if (label != null && label.getParent() == decor) return;
        TextView view = new TextView(activity);
        view.setLetterSpacing(0.02f);
        view.setIncludeFontPadding(false);
        view.setVisibility(View.GONE);
        local = activity.getSharedPreferences("musemod-usage", Context.MODE_PRIVATE);
        view.setOnClickListener(ignored -> openUsage());
        view.setOnLongClickListener(pressed -> {
            local.edit().putBoolean(SettingsActivity.KEY_USAGE_REMAINING, !shownRemaining)
                .putLong(SettingsActivity.KEY_REMAINING_SET, System.currentTimeMillis()).apply();
            pressed.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            update();
            return true;
        });
        decor.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.LEFT));
        decor.getViewTreeObserver().addOnPreDrawListener(() -> {
            if (label == view) update();
            return true;
        });
        label = view;
        shownDark = null;
    }

    private static void update() {
        TextView view = label;
        if (view == null) return;
        try {
            Object details = visible() && !((Activity) view.getContext()).isInPictureInPictureMode() ? details() : null;
            Integer week = details != null ? (Integer) weekField.get(details) : null;
            Integer extra = details != null ? (Integer) extraField.get(details) : null;
            if (week == null && extra == null) {
                hide(view);
                return;
            }
            String key = SettingsActivity.KEY_USAGE_REMAINING;
            boolean setting = MainHook.pref(key, false);
            if (local.contains(key) && (local.getBoolean(key, setting) == setting
                || local.getLong(SettingsActivity.KEY_REMAINING_SET, 0) < MainHook.prefTime(SettingsActivity.KEY_REMAINING_SET))) {
                local.edit().clear().apply();
            }
            boolean remaining = local.getBoolean(key, setting);
            long end = week != null && MainHook.pref(SettingsActivity.KEY_USAGE_RESET, false) ? resetsAt : 0;
            if (end != checkedReset || SystemClock.uptimeMillis() >= nextResetCheck) {
                long seconds = end - System.currentTimeMillis() / 1000;
                reset = countdown(seconds);
                checkedReset = end;
                long delay = reset == null ? REFRESH_INTERVAL_MS : Math.min(REFRESH_INTERVAL_MS, seconds * 1000);
                nextResetCheck = SystemClock.uptimeMillis() + delay;
                if (reset != null) view.postInvalidateDelayed(delay);
            }
            String value = extra != null && tokenField != null && MainHook.pref(SettingsActivity.KEY_USAGE_TOKENS, false)
                ? (String) tokenField.get(details) : null;
            long balance = value != null && balanceField != null ? balanceField.getLong(details) : 0;
            long total = topupTotal;
            boolean dark = (view.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            int size = MainHook.pref(SettingsActivity.KEY_USAGE_SIZE, 100);
            if (size != shownSize || !Objects.equals(week, shownWeek) || !Objects.equals(extra, shownExtra) || remaining != shownRemaining
                || balance != shownBalance || total != shownTotal || !Objects.equals(value, shownLabel)
                || !Objects.equals(reset, shownReset) || !Boolean.valueOf(dark).equals(shownDark)) {
                style(view, dark, size / 100f);
                render(view, week, extra, remaining, tokens(value, balance, total, remaining), dark);
                shownWeek = week;
                shownExtra = extra;
                shownRemaining = remaining;
                shownLabel = value;
                shownBalance = balance;
                shownTotal = total;
                shownReset = reset;
                shownDark = dark;
                shownSize = size;
            }
            position(view);
            if (view.getVisibility() != View.VISIBLE) {
                view.setAlpha(0f);
                view.setVisibility(View.VISIBLE);
                view.animate().alpha(1f).setDuration(150).start();
            }
        } catch (Throwable t) {
            hide(view);
            if (!failed) {
                failed = true;
                Hooks.fail("usage", t);
            }
        }
    }

    private static boolean visible() throws ReflectiveOperationException {
        if (avatarBounds == null || !MainHook.pref(SettingsActivity.KEY_USAGE_INDICATOR, false)) return false;
        Object nav = navigator.get();
        if (nav == null) return false;
        anchor = parseRect(getValue.invoke(avatarBounds));
        if (anchor == null) {
            if (shownHeader != metrics || !avatarHidden()) return false;
            anchor = parseRect(getValue.invoke(pillBounds));
        } else if (anchor[2] - anchor[0] > dp(label, 200)) {
            // The expanded call avatar is several times its usual size.
            return false;
        }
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

    private static String countdown(long seconds) {
        if (seconds <= 0) return null;
        long minutes = Math.max(1, seconds / 60), hours = minutes / 60;
        if (hours == 0) return minutes + "m";
        if (hours < 24) return hours + "h" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + "m");
        return hours / 24 + "d" + (hours % 24 == 0 ? "" : " " + hours % 24 + "h");
    }

    // The balance is in credits; the label tells how many tokens a credit is worth.
    private static String tokens(String label, long balance, long total, boolean remaining) {
        if (label == null) return null;
        Matcher match = TOKENS.matcher(label);
        if (!match.find()) return null;
        String number = match.group(1);
        String suffix = match.group(2);
        int power;
        switch (suffix == null ? "" : suffix.toUpperCase(Locale.ROOT)) {
            case "K": power = 3; break;
            case "M": power = 6; break;
            case "B": power = 9; break;
            case "T":
            case "\u5146": power = 12; break;
            case "\u4e07":
            case "\u842c": power = 4; break;
            case "\u5104":
            case "\u4ebf": power = 8; break;
            case "":
            case "TOKENS":
            case "TOKEN": power = 0; break;
            default: return null;
        }
        if (number.matches("[0-9]+,[0-9]{1,2}")) number = number.replace(',', '.');
        else number = number.replace(",", "");
        if (number.indexOf('.') != number.lastIndexOf('.')) number = number.replace(".", "");
        try {
            long count = new BigDecimal(number).movePointRight(power).longValueExact();
            if (balance > 0) {
                long multiplier = Math.round((double) count / balance);
                if (multiplier >= 1 && multiplier <= Long.MAX_VALUE / balance) {
                    long calibrated = balance * multiplier;
                    if (Math.abs(calibrated - count) <= count / 20) {
                        if (remaining) return formatTokens(calibrated);
                        if (total >= balance) return formatTokens(Math.multiplyExact(total - balance, multiplier));
                    }
                }
            }
            return remaining ? formatTokens(count) : null;
        } catch (ArithmeticException e) {
            return null;
        }
    }

    private static String formatTokens(long count) {
        if (count < 1000) return Long.toString(count);
        DecimalFormat format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        format.setRoundingMode(RoundingMode.HALF_UP);
        BigDecimal value = BigDecimal.valueOf(count, 3);
        String units = "KMBT";
        int unit = 0;
        while (unit < units.length() - 1 && value.compareTo(new BigDecimal("999.995")) >= 0) {
            value = value.movePointLeft(3);
            unit++;
        }
        return format.format(value) + units.charAt(unit);
    }

    private static int percent(int used, boolean remaining) {
        int value = Math.min(100, Math.max(0, used));
        return remaining ? 100 - value : value;
    }

    private static void render(TextView view, Integer week, Integer extra, boolean remaining, String count, boolean dark) {
        int primary = dark ? 0xD9FFFFFF : 0xCC000000;
        int secondary = dark ? 0x8CFFFFFF : 0x80000000;
        SpannableStringBuilder text = new SpannableStringBuilder();
        String mode = remaining ? "% left" : "% used";
        String description = "";
        int used = week != null ? week : extra;
        text.append('\uFFFC');
        text.setSpan(new Gauge(remaining, percent(used, remaining), secondary, level(used, primary, dark)),
            0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (week != null) {
            int value = percent(week, remaining);
            append(text, value + "%", level(week, primary, dark), true);
            description = "Weekly limit " + value + mode;
            if (reset != null) {
                append(text, "  ", secondary, false);
                icon(text, false, secondary);
                append(text, reset, secondary, false);
                description += ", resets in " + reset;
            }
        }
        if (extra != null) {
            if (week != null) append(text, "  \u00B7  ", secondary, false);
            icon(text, true, secondary);
            int value = percent(extra, remaining);
            append(text, count == null ? value + "%" : count, level(extra, primary, dark), true);
            description += (week == null ? "" : ", ") + (count == null ? "extra tokens " + value + mode : count + " extra tokens " + (remaining ? "left" : "used"));
        }
        view.setText(text);
        view.setContentDescription(description);
    }

    private static final class Gauge extends ReplacementSpan {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean battery;
        private final int percent, dim, color;

        Gauge(boolean battery, int percent, int dim, int color) {
            this.battery = battery;
            this.percent = percent;
            this.dim = dim;
            this.color = color;
        }

        @Override
        public int getSize(Paint textPaint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            return Math.round(textPaint.getTextSize() * (battery ? 16 : 10) / 11);
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint textPaint) {
            float u = textPaint.getTextSize() / 11;
            canvas.save();
            canvas.translate(x, y + (textPaint.ascent() + textPaint.descent()) / 2);
            canvas.scale(u, u);
            paint.setColor(dim);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1);
            if (battery) {
                canvas.drawRoundRect(0.5f, -2.5f, 11.5f, 2.5f, 2.5f, 2.5f, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(12, -1, 13, 1, 0.5f, 0.5f, paint);
                if (percent > 0) {
                    paint.setColor(color);
                    canvas.drawRoundRect(1.5f, -1.5f, 1.5f + 9f * percent / 100, 1.5f, 1.5f, 1.5f, paint);
                }
            } else {
                canvas.drawCircle(3.5f, 0, 3, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
                canvas.drawArc(1, -2.5f, 6, 2.5f, -90, percent * 3.6f, true, paint);
            }
            canvas.restore();
        }
    }

    private static void icon(SpannableStringBuilder text, boolean star, int color) {
        text.append('\uFFFC');
        text.setSpan(new Icon(star, color), text.length() - 1, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    // A reset arrow, or a star for extra tokens.
    private static final class Icon extends ReplacementSpan {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final boolean star;

        Icon(boolean star, int color) {
            this.star = star;
            paint.setColor(color);
            paint.setStrokeWidth(1);
            if (star) {
                path.moveTo(3.5f, -4);
                path.quadTo(4.1f, -0.6f, 7.5f, 0);
                path.quadTo(4.1f, 0.6f, 3.5f, 4);
                path.quadTo(2.9f, 0.6f, -0.5f, 0);
                path.quadTo(2.9f, -0.6f, 3.5f, -4);
            } else {
                path.moveTo(6.4f, -1.2f);
                path.lineTo(5.7f, -4.1f);
                path.lineTo(3.7f, -0.8f);
            }
            path.close();
        }

        @Override
        public int getSize(Paint textPaint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            return Math.round(textPaint.getTextSize() * 9 / 11);
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint textPaint) {
            float u = textPaint.getTextSize() / 11;
            canvas.save();
            canvas.translate(x, y + (textPaint.ascent() + textPaint.descent()) / 2);
            canvas.scale(u, u);
            if (!star) {
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawArc(0.5f, -3, 6.5f, 3, 10, 295, false, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(path, paint);
            canvas.restore();
        }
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

    private static void style(TextView view, boolean dark, float scale) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11 * scale);
        int h = Math.round(dp(view, 10) * scale), v = Math.round(dp(view, 3) * scale);
        view.setPadding(h, v, h, v);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(view, 12) * scale);
        bg.setColor(dark ? 0xF0141414 : 0xF0F2F2F2);
        view.setBackground(bg);
    }

    private static void position(TextView view) {
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int width = view.getMeasuredWidth(), height = view.getMeasuredHeight();
        WindowInsets insets = view.getRootView().getRootWindowInsets();
        int top = insets == null ? 0 : insets.getSystemWindowInsetTop();
        float x, y;
        if (anchor == null) {
            // Without the avatar and its name, take their place in the header, level with the buttons.
            int window = view.getRootView().getWidth();
            boolean rtl = view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float[] menu = menuButton(window, top + dp(view, 60), rtl);
            float shift = menu == null ? 0 : rtl ? menu[2] + dp(view, 16) - window : menu[0] - dp(view, 16);
            x = (window + shift - width) / 2f;
            y = (menu == null ? top + dp(view, 38) : (menu[1] + menu[3]) / 2f) - height / 2f;
        } else {
            x = (anchor[0] + anchor[2] - width) / 2f;
            y = Math.max(top - dp(view, 8), anchor[1] - height - dp(view, 4));
        }
        RectF camera = camera(insets);
        if (x < camera.right && x + width > camera.left) y = Math.max(y, camera.bottom + dp(view, 2));
        y = Math.max(0, y + dp(view, MainHook.pref(SettingsActivity.KEY_USAGE_OFFSET, 0)));
        // Slide between the header center and the space above the status text.
        long now = SystemClock.uptimeMillis();
        if (view.getVisibility() != View.VISIBLE || !ValueAnimator.areAnimatorsEnabled()) {
            slideStart = 0;
        } else if (centered != (anchor == null)) {
            slideFrom = view.getTranslationY();
            slideStart = now;
        }
        centered = anchor == null;
        if (now - slideStart < SLIDE_MS) {
            y = slideFrom + (y - slideFrom) * SLIDE.getInterpolation((now - slideStart) / (float) SLIDE_MS);
            view.postInvalidateOnAnimation();
        }
        if (view.getTranslationX() != x) view.setTranslationX(x);
        if (view.getTranslationY() != y) view.setTranslationY(y);
    }

    // The round button next to the chat, after any docked side panel.
    private static float[] menuButton(int window, int bottom, boolean rtl) {
        float[] menu = null;
        for (Map<?, ?> rects : chrome) {
            for (Object value : rects.values()) {
                float[] r = parseRect(value);
                if (r == null || Math.abs(r[2] - r[0] - r[3] + r[1]) > 2 || r[1] > bottom) continue;
                if (rtl ? r[0] < window / 2f : r[2] > window / 2f) continue;
                if (menu == null || (rtl ? r[0] < menu[0] : r[0] > menu[0])) menu = r;
            }
        }
        return menu;
    }

    // The top bounding rect reaches the screen edge; the path has the real hole.
    private static RectF camera(WindowInsets insets) {
        DisplayCutout current = insets == null ? null : insets.getDisplayCutout();
        if (Objects.equals(current, cutout)) return camera;
        RectF hole = new RectF();
        if (current != null) {
            hole.set(current.getBoundingRectTop());
            Path path = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? current.getCutoutPath() : null;
            if (path != null) {
                RectF exact = new RectF();
                path.computeBounds(exact, true);
                hole.intersect(exact);
            }
        }
        cutout = current;
        return camera = hole;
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
