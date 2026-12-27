package com.midori.musemod;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Objects;

final class DrawerEntry {
    private static final int WIDTH = 104;
    private static Bitmap icon;
    private static WeakReference<FrameLayout> shown = new WeakReference<>(null);
    private static String shownUpdate;

    static void install(ClassLoader loader, ApplicationInfo module) {
        Hooks.install("drawer_entry", "drawerEntry", () -> {
            Hooks.require("drawerEntry");
            Method slot = Hooks.method("drawerSlot");
            Method action = Hooks.method("drawerAction");
            Method view = Hooks.method("androidView");
            Class<?> modifier = action.getParameterTypes()[1];
            Object empty = Hooks.getStaticObjectField(modifier, Hooks.targets.getProperty("emptyModifier"));
            Object padded = Hooks.method("drawerPadding").invoke(null, empty, WIDTH + 6f);
            Object factory = Proxy.newProxyInstance(loader, new Class<?>[]{view.getParameterTypes()[2]},
                (proxy, m, args) -> {
                    switch (m.getName()) {
                        case "invoke": return button((Context) args[0], module);
                        case "equals": return proxy == args[0];
                        case "hashCode": return System.identityHashCode(proxy);
                        default: return "MuseMod";
                    }
                });

            // The trailing slot is a Box. Only a visible native action needs the start padding.
            Hooks.hook(action, new Hooks.Callback() {
                protected void before(Hooks.Param param) {
                    param.args[1] = padded;
                }
            });
            Hooks.hook(slot, new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    param.args[1] = (int) param.args[1] | 1;
                    view.invoke(null, param.args[0], null, factory, null, 0, 6);
                }
            });
        });
    }

    private static View button(Context context, ApplicationInfo module) {
        float dp = context.getResources().getDisplayMetrics().density;
        int size = Math.round(20 * dp);
        if (icon == null) {
            icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            try {
                Drawable launcher = context.getPackageManager().getResourcesForApplication(module)
                    .getDrawable(R.mipmap.ic_launcher, null);
                Canvas canvas = new Canvas(icon);
                Path circle = new Path();
                circle.addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW);
                canvas.clipPath(circle);
                launcher.setBounds(0, 0, size, size);
                launcher.draw(canvas);
            } catch (PackageManager.NameNotFoundException | Resources.NotFoundException e) {
                Hooks.log(MainHook.TAG + ": drawer icon unavailable: " + e);
            }
        }
        TextView version = new TextView(context);
        version.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
        version.setIncludeFontPadding(false);
        version.setSingleLine();
        version.setGravity(Gravity.CENTER);
        TextView label = new TextView(context);
        label.setText("MuseMod");
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setSingleLine();
        label.setGravity(Gravity.CENTER);
        label.setCompoundDrawablePadding(Math.round(6 * dp));
        int inset = Math.round(9 * dp);
        label.setPadding(inset, 0, inset, 0);
        label.setOnClickListener(v -> open(context, module));
        // A newer version hangs below the button, which stays level with the agent's name.
        FrameLayout entry = new FrameLayout(context);
        entry.setClipChildren(false);
        entry.setMinimumHeight(Math.round(48 * dp));
        entry.addView(version, new FrameLayout.LayoutParams(Math.round(WIDTH * dp), Math.round(14 * dp), Gravity.BOTTOM));
        version.setTranslationY(8 * dp);
        entry.addView(label, new FrameLayout.LayoutParams(Math.round(WIDTH * dp), Math.round(32 * dp), Gravity.CENTER));
        shown = new WeakReference<>(entry);
        show(entry, Updates.available());
        return entry;
    }

    static void refresh() {
        FrameLayout entry = shown.get();
        String update = Updates.available();
        if (entry == null) return;
        boolean changed = !Objects.equals(update, shownUpdate);
        // The colors option or the wallpaper may have changed while Muse was in the background.
        show(entry, update);
        if (!changed) return;
        entry.setAlpha(0f);
        entry.animate().alpha(1f).setDuration(250).start();
    }

    private static void show(FrameLayout entry, String update) {
        shownUpdate = update;
        Context context = entry.getContext();
        float dp = context.getResources().getDisplayMetrics().density;
        boolean dark = (context.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int accent = dark ? 0xff8ab4f8 : 0xff1a73e8, idle = dark ? 0x40ffffff : 0x12000000;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MainHook.pref(SettingsActivity.KEY_MATERIAL_COLORS, false)) {
            accent = context.getColor(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
            idle = context.getColor(dark ? android.R.color.system_accent2_700 : android.R.color.system_accent2_100);
        }
        TextView version = (TextView) entry.getChildAt(0), label = (TextView) entry.getChildAt(1);
        version.setText(update == null ? "" : "\u2191 " + update);
        version.setTextColor(accent);
        label.setTextColor(dark ? 0xffeeeeee : 0xff222222);
        Drawable image = new BitmapDrawable(context.getResources(), update == null ? icon : marked(dp, accent));
        image.setBounds(0, 0, icon.getWidth(), icon.getHeight());
        label.setCompoundDrawablesRelative(image, null, null, null);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(update != null ? accent & 0xffffff | (dark ? 0x38000000 : 0x1f000000) : idle);
        surface.setCornerRadius(16 * dp);
        label.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x33ffffff : 0x22000000), surface, null));
    }

    // A dot on the icon's edge, separated by a gap.
    private static Bitmap marked(float dp, int accent) {
        Bitmap marked = icon.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(marked);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float x = marked.getWidth() - 3 * dp, y = 3 * dp;
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        canvas.drawCircle(x, y, 4.5f * dp, paint);
        paint.setXfermode(null);
        paint.setColor(accent);
        canvas.drawCircle(x, y, 3 * dp, paint);
        return marked;
    }

    private static void open(Context context, ApplicationInfo module) {
        try {
            context.startActivity(new Intent().setClassName(module.packageName, SettingsActivity.class.getName())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException hidden) {
            // App hiding tools can block the launch, but not the system's app info page.
            try {
                context.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", module.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                Toast.makeText(context, context.getPackageManager().getResourcesForApplication(module)
                    .getString(R.string.drawer_hidden), Toast.LENGTH_LONG).show();
            } catch (ActivityNotFoundException | PackageManager.NameNotFoundException e) {
                Hooks.log(MainHook.TAG + ": cannot open MuseMod settings: " + e);
            }
        }
    }
}
