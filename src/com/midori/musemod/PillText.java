package com.midori.musemod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

final class PillText {
    private static Field status, resource, text;
    private static ComposePref hideName, hideActivity;

    static void install(ClassLoader loader) {
        Hooks.install(SettingsActivity.KEY_HIDE_NAME, "pillText", () -> {
            Hooks.require("pillText");
            hideName = new ComposePref("pillText", loader, () -> MainHook.pref(SettingsActivity.KEY_HIDE_NAME, false));
            hideActivity = new ComposePref("pillText", loader, () -> MainHook.pref(SettingsActivity.KEY_HIDE_ACTIVITY, false));
            Constructor<?> host = Hooks.constructor("pillText");
            Constructor<?> title = Hooks.constructor("pillTitle");
            Method rows = Hooks.method("pillRows");
            Class<?> model = title.getParameterTypes()[6];
            status = Hooks.findField(model, Hooks.targets.getProperty("pillStatus"));
            resource = Hooks.findField(model, Hooks.targets.getProperty("subtitleRes"));
            text = Hooks.findField(model, Hooks.targets.getProperty("subtitleText"));
            Field state = Hooks.findField(rows.getDeclaringClass(), Hooks.targets.getProperty("rowState"));
            Class<?> delegate = host.getParameterTypes()[8];
            Method value = delegate.getMethod("getValue");

            // Only the text host reads this wrapper. Avatar layout keeps Muse's original state.
            Hooks.hook(host, new Hooks.Callback() {
                protected void before(Hooks.Param param) {
                    Object hidden = param.args[8], header = param.args[15];
                    param.args[8] = Proxy.newProxyInstance(loader, new Class<?>[]{delegate}, (proxy, m, args) -> {
                        if (m.getName().equals("equals")) return proxy == args[0];
                        Object original = m.invoke(hidden, args);
                        if (!m.equals(value) || Boolean.TRUE.equals(original)
                            || !(boolean) hideName.value()) return original;
                        Object current = value.invoke(header);
                        return (resource.get(current) == null && text.get(current) == null) || hideActivity(current);
                    });
                }
            });
            Hooks.hook(title, new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    if ((boolean) hideName.value()) param.args[4] = "";
                }
            });
            Hooks.hook(rows, new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    if (param.args[1] != null && hideActivity(state.get(param.thisObject))) param.args[1] = null;
                }
            });
        });
        // Muse draws the pill behind the avatar unless its panel is open, when it raises the pill's zIndex to 1.
        Hooks.install(SettingsActivity.KEY_NAME_IN_FRONT, "pillLayer", () -> {
            Hooks.require("pillLayer");
            ComposePref front = new ComposePref("pillLayer", loader, () -> MainHook.pref(SettingsActivity.KEY_NAME_IN_FRONT, false));
            Hooks.hookFirst(Hooks.method("pillHost"), Hooks.method("zIndex"), new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    if ((boolean) front.value()) param.args[1] = Math.max((float) param.args[1], 1f);
                }
            });
        });
        Hooks.install(SettingsActivity.KEY_NAME_TRANSPARENCY, "pillSurface", () -> {
            Hooks.require("pillSurface");
            ComposePref transparency = new ComposePref("pillSurface", loader, () -> MainHook.pref(SettingsActivity.KEY_NAME_TRANSPARENCY, 0));
            Method surface = Hooks.method("pillSurface");
            Hooks.hookFirst(surface, Hooks.method("pillBackground"), new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    param.args[2] = fade((long) param.args[2], (int) transparency.value());
                }
            });
            // The shadow would show through a transparent background.
            Hooks.hookFirst(surface, Hooks.method("pillShadow"), new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    if ((int) transparency.value() > 0) param.args[2] = 0f;
                }
            });
        });
    }

    private static boolean hideActivity(Object model) throws ReflectiveOperationException {
        switch (((Enum<?>) status.get(model)).name()) {
            case "IDLE":
            case "CONNECTING":
            case "WAKING_UP":
            case "THINKING":
            case "USING_TOOL":
            case "WAITING_FOR_SUBAGENTS":
            case "MAKING_SOMETHING":
            case "TYPING":
            case "RESETTING":
                return (boolean) hideActivity.value();
            default:
                return false;
        }
    }

    // Compose keeps sRGB colors as ARGB in the upper half and the color space, 0 for sRGB, in the lowest six bits.
    private static long fade(long color, int transparency) {
        if ((color & 0x3f) != 0) return color;
        long alpha = (color >>> 56) * (100 - transparency) / 100;
        return color & 0xffffffffffffffL | alpha << 56;
    }
}
