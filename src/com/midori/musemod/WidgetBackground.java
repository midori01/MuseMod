package com.midori.musemod;

import android.content.Context;
import android.os.Build;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

final class WidgetBackground {
    private WidgetBackground() {}

    static void install(ClassLoader loader) {
        Hooks.install(SettingsActivity.KEY_WIDGET_TRANSPARENCY, "widgetBackground", () -> {
            Hooks.require("widgetBackground");
            Object container = Hooks.getStaticObjectField(Hooks.findClass(Hooks.targets.getProperty("widgetBgClass"), loader),
                Hooks.targets.getProperty("widgetBgField"));
            Constructor<?> dayNight = Hooks.constructor("widgetDayNightCtor");
            Field dayField = Hooks.findField(dayNight.getDeclaringClass(), Hooks.targets.getProperty("widgetBgDay"));
            Field nightField = Hooks.findField(dayNight.getDeclaringClass(), Hooks.targets.getProperty("widgetBgNight"));
            // Short enough for ART to inline, which would skip the hook.
            Hooks.deoptimize("widgetBackground", "widgetBgCaller");
            Hooks.hook(Hooks.method("widgetBgApply"), new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    Object color = param.args[1];
                    boolean outer = color == container;
                    int transparency = outer ? MainHook.pref(SettingsActivity.KEY_WIDGET_TRANSPARENCY, 0) : 0;
                    boolean dynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        && MainHook.pref(SettingsActivity.KEY_MATERIAL_COLORS, false);
                    if (transparency == 0 && !dynamic || !dayNight.getDeclaringClass().isInstance(color)) return;
                    try {
                        long day = dayField.getLong(color), night = nightField.getLong(color);
                        // The scrim and the cleared avatar circle are see-through and stay as they are.
                        if (dynamic && day >>> 56 == 0xff && night >>> 56 == 0xff) {
                            Context context = Hooks.app();
                            day = packed(context, outer ? android.R.color.system_accent2_50 : android.R.color.system_accent2_100);
                            night = packed(context, outer ? android.R.color.system_accent2_800 : android.R.color.system_accent2_700);
                        }
                        param.args[1] = dayNight.newInstance(fade(day, transparency), fade(night, transparency));
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        Hooks.fail("widgetBackground", e);
                    }
                }
            });
        });
    }

    private static long packed(Context context, int id) {
        return (long) context.getColor(id) << 32;
    }

    // Compose keeps sRGB colors as ARGB in the upper half and the color space, 0 for sRGB, in the lowest six bits.
    private static long fade(long color, int transparency) {
        if ((color & 0x3f) != 0) return color;
        long alpha = (color >>> 56) * (100 - transparency) / 100;
        return color & 0xffffffffffffffL | alpha << 56;
    }
}
