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
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

final class DrawerEntry {
    private static final int WIDTH = 104;
    private static Bitmap icon;

    static void install(ClassLoader loader, ApplicationInfo module) {
        try {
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
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": drawer entry unavailable: " + t);
        }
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
        boolean dark = (context.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        TextView label = new TextView(context);
        label.setText("MuseMod");
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(dark ? 0xffeeeeee : 0xff222222);
        label.setSingleLine();
        label.setGravity(Gravity.CENTER);
        Drawable image = new BitmapDrawable(context.getResources(), icon);
        image.setBounds(0, 0, size, size);
        label.setCompoundDrawablesRelative(image, null, null, null);
        label.setCompoundDrawablePadding(Math.round(6 * dp));
        int inset = Math.round(9 * dp);
        label.setPadding(inset, 0, inset, 0);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(dark ? 0x40ffffff : 0x12000000);
        surface.setCornerRadius(16 * dp);
        label.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x33ffffff : 0x22000000), surface, null));
        label.setOnClickListener(v -> open(context, module));
        FrameLayout frame = new FrameLayout(context);
        frame.setMinimumHeight(Math.round(48 * dp));
        frame.addView(label, new FrameLayout.LayoutParams(Math.round(WIDTH * dp), Math.round(32 * dp), Gravity.CENTER));
        return frame;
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
